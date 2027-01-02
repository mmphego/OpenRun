package app.rwun;

import android.content.Context;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;

/** Synthetic host regressions for the data and training review. Run all cases or select A–I. */
final class OpenRunRegressionTest {
  private static final LocalDate TODAY = LocalDate.now();
  private static final long FIRST_POINT = Instant.parse("2025-01-01T12:00:00Z").toEpochMilli();
  private static final int BACKUP_LIMIT = 50 * 1024 * 1024;
  private static final String ROUTE = "route-synthetic.jsonl";

  @FunctionalInterface
  private interface Scenario {
    void run(Path directory) throws Exception;
  }

  private record Test(String id, String name, Scenario scenario) {}

  public static void main(String[] args) throws Exception {
    List<Test> tests = List.of(
        new Test("A", "discard preserves saved run route", dir -> discardSaved(dir, false)),
        new Test("A", "discard preserves saved walk route", dir -> discardSaved(dir, true)),
        new Test("A", "discard clears corrupt and unrelated drafts", OpenRunRegressionTest::discardDrafts),
        new Test("A", "failed commit leaves a recoverable draft", OpenRunRegressionTest::failedCommit),
        new Test("A", "undo cleanup keeps shared routes", OpenRunRegressionTest::sharedRoute),
        new Test("B", "imported HR survives backup and restore", OpenRunRegressionTest::importedHeartRate),
        new Test("C", "reviewed race-eve move persists", dir -> reviewedMove(dir, 1)),
        new Test("C", "reviewed seven-day taper boundary persists", dir -> reviewedMove(dir, 7)),
        new Test("C", "stale move review rejects new activity", OpenRunRegressionTest::staleMove),
        new Test("D", "walk export stays outside run import", OpenRunRegressionTest::walkingGpx),
        new Test("E", "unskip honors occupied date", OpenRunRegressionTest::unskip),
        new Test("F", "backup capacity includes manifest and all routes", OpenRunRegressionTest::backupCapacity),
        new Test("G", "measured treadmill completes planned workout", OpenRunRegressionTest::treadmill),
        new Test("H", "running indoor reboot leaves export end unknown", dir -> indoorReboot(dir, false)),
        new Test("H", "paused indoor reboot retains recorded end", dir -> indoorReboot(dir, true)),
        new Test("I", "recovered and corrected outdoor recordings preserve GPS provenance", OpenRunRegressionTest::gpsExports),
        new Test("I", "import provenance overrides a GPS display label", OpenRunRegressionTest::importExport));

    for (String id : args) {
      require(tests.stream().anyMatch(test -> test.id().equals(id)),
          "Unknown case " + id + ". Choose one or more of A B C D E F G H I.");
    }
    int failed = 0;
    int total = 0;
    for (Test test : tests) {
      if (args.length > 0 && !Arrays.asList(args).contains(test.id())) continue;
      total++;
      Path directory = Files.createTempDirectory("openrun-regression-" + test.id() + "-");
      try {
        test.scenario().run(directory);
        System.out.println("PASS " + test.id() + " " + test.name());
      } catch (AssertionError | Exception failure) {
        failed++;
        System.err.println("FAIL " + test.id() + " " + test.name() + " — " + failure);
      } finally {
        try (var paths = Files.walk(directory)) {
          for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
            Files.delete(path);
          }
        }
      }
    }
    System.out.printf("%d passed, %d failed%n", total - failed, failed);
    if (failed != 0) System.exit(1);
  }

  private static void failedCommit(Path dir) throws Exception {
    Context c = context(dir);
    RunStore s = new RunStore(c);
    String id = "free:failure";
    String draft = new JSONObject().put("id", id).put("route", ROUTE).toString();
    s.checkpoint(draft);
    c.failNextCommit();
    try {
      s.finishRecording(run(id, ROUTE), null, draft);
      throw new AssertionError("Failed write reported success");
    } catch (IllegalStateException expected) {
      require(draft.equals(s.checkpoint()) && !s.completed(id), "Failed commit changed visible history");
    }
    s.finishRecording(run(id, ROUTE), null, draft);
    require(s.completed(id) && s.checkpoint().isEmpty(), "Retry failed");
  }

  private static void sharedRoute(Path dir) throws Exception {
    Context c = context(dir);
    RunStore s = new RunStore(c);
    Files.writeString(dir.resolve(ROUTE), routePoint(0, FIRST_POINT, 0, 1));
    s.add(run("free:deleted", ROUTE));
    s.addWalk(run("walk:kept", ROUTE));
    s.softDelete("free:deleted");
    s.purgeUndo(c, true);
    require(Files.exists(dir.resolve(ROUTE)), "Undo cleanup deleted the walk route");
  }

  private static void discardSaved(Path dir, boolean walk) throws Exception {
    Context context = context(dir);
    RunStore store = new RunStore(context);
    String id = walk ? "walk:saved" : "free:saved";
    String points = routePoint(0.123, FIRST_POINT, 0, 1) + "\n";
    Files.writeString(dir.resolve(ROUTE), points);
    store.checkpoint(new JSONObject().put("id", id).put("route", ROUTE).toString());
    String draft = store.checkpoint();
    try {
      store.finishRecording(run(id, ROUTE), null, new JSONObject(draft).put("route", "route-old.jsonl").toString());
      throw new AssertionError("A stale review replaced a different recording");
    } catch (IllegalStateException expected) {
      require(store.checkpoint().equals(draft) && !store.completed(id), "Stale review changed history");
    }
    store.checkpoint(new JSONObject(draft).put("pausedAtWall", 789).put("seconds", 900).toString());
    try {
      store.finishRecording(run(id, ROUTE), null, draft);
      throw new AssertionError("Accepted metrics from an earlier pause");
    } catch (IllegalStateException expected) {
      require(!store.completed(id), "A stale pause was saved");
    }
    store.checkpoint(new JSONObject(draft).put("heartbeatWall", 1234).toString());
    int before = context.preferenceCommits();
    store.finishRecording(run(id, ROUTE), null, draft);
    require(context.preferenceCommits() == before + 1, "History and checkpoint used separate commits");

    RunStore reopened = new RunStore(context);
    require(reopened.checkpoint().isEmpty(), "Saving left an active checkpoint");
    // Simulate an older build interrupted between saving and clearing the draft.
    reopened.checkpoint(new JSONObject().put("id", id).put("route", ROUTE).toString());
    deleteDiscardedRoute(context, reopened);
    reopened.checkpoint(new JSONObject().put("id", "other").put("route", ROUTE).toString());
    deleteDiscardedRoute(context, reopened);
    require(reopened.checkpoint().isEmpty(), "Discard left the checkpoint pending");
    require(reopened.completed(id), "Discard removed the saved activity");
    require(Files.exists(dir.resolve(ROUTE)), "Discard deleted the saved activity's route");
    require(Files.readString(dir.resolve(ROUTE)).equals(points), "Discard altered the saved route");
    require(reopened.discardCheckpoint().isEmpty(), "Repeated discard returned a route for deletion");
  }

  private static void discardDrafts(Path dir) throws Exception {
    Context context = context(dir);
    RunStore store = new RunStore(context);
    Files.writeString(dir.resolve(ROUTE), routePoint(0, FIRST_POINT, 0, 1) + "\n");
    store.checkpoint("{\"route\":\"" + ROUTE + "\"");
    deleteDiscardedRoute(context, store);
    require(store.checkpoint().isEmpty(), "A corrupt checkpoint blocked recording");
    require(Files.exists(dir.resolve(ROUTE)), "A corrupt checkpoint caused a route to be deleted");

    store.checkpoint(new JSONObject().put("id", "free:draft").put("route", ROUTE).toString());
    deleteDiscardedRoute(context, store);
    require(store.checkpoint().isEmpty(), "Draft was left pending");
    require(Files.notExists(dir.resolve(ROUTE)), "Discard left an unreferenced draft route on disk");
    require(store.discardCheckpoint().isEmpty(), "Repeated discard returned a route for deletion");
  }

  /** Follows the recorder's deletion contract without needing Android views. */
  private static void deleteDiscardedRoute(Context context, RunStore store) {
    String route = store.discardCheckpoint();
    if (!route.isEmpty()) require(context.deleteFile(route), "Could not delete selected fixture route");
  }

  private static void importedHeartRate(Path dir) throws Exception {
    byte[] xml = ActivityFiles.gpx(List.of(
        new ActivityFiles.Sample(0, 0, FIRST_POINT, 139, 1),
        new ActivityFiles.Sample(0, 0.0002, FIRST_POINT + 10_000, 137, 1),
        new ActivityFiles.Sample(0, 0.0004, FIRST_POINT + 20_000, 0, 1)))
        .replace(">139<", ">255<").getBytes(StandardCharsets.UTF_8);
    require(new String(xml, StandardCharsets.UTF_8).contains(">255<"), "Invalid HR fixture missing");
    ActivityFiles.Imported imported = ActivityFiles.parse(xml);
    require(imported.points().size() == 3, "Invalid HR removed valid route points");
    require(imported.points().get(0).hr() == 0, "Invalid sample was retained");
    require(imported.avgHr() == 137, "Missing or invalid HR affected the average");

    Context source = context(dir.resolve("source"));
    RunStore store = new RunStore(source);
    String id = "garmin:" + imported.id();
    StringBuilder routeData = new StringBuilder();
    for (ActivityFiles.Sample point : imported.points()) {
      routeData.append(routePoint(point.lon(), point.time(), point.hr(), point.segment())).append('\n');
    }
    Files.writeString(source.getFileStreamPath(ROUTE).toPath(), routeData);
    store.add(new RunStore.Run(id, imported.date(), imported.km(), 1, 5, 2, false,
        "Garmin file", ROUTE, imported.avgHr(), imported.seconds()));

    Context target = context(dir.resolve("target"));
    RunStore restored = new RunStore(target);
    BackupManager.restoreFrom(target, restored, new ByteArrayInputStream(export(source, store)));
    require(restored.runs().size() == 1 && restored.completed(id), "Imported activity missing after restore");
    RunStore.Run run = restored.runs().get(0);
    require(run.avgHr() == 137 && run.seconds() == 20, "Restored run metrics changed");
    List<String> rows = Files.readAllLines(target.getFileStreamPath(run.routeFile()).toPath());
    require(rows.size() == 3, "Restore lost route points");
    int[] expectedHr = {0, 137, 0};
    for (int i = 0; i < rows.size(); i++) {
      JSONObject point = new JSONObject(rows.get(i));
      require(point.optInt("hr", 0) == expectedHr[i], "Unexpected HR at point " + i);
      require(point.getDouble("lat") == 0 && point.getDouble("lon") == i * 0.0002
          && point.getLong("time") == FIRST_POINT + i * 10_000, "Route geometry or time changed at point " + i);
    }
  }

  private record MoveFixture(RunStore store, PlanEngine.Session original, LocalDate destination) {}

  private static MoveFixture missedMove(Context context, int daysBeforeRace) {
    RunStore store = new RunStore(context);
    store.save(new PlanEngine.Config(8, 3, 12, 5, TODAY.minusWeeks(6)));
    List<PlanEngine.Session> sessions = store.plannedSessions();
    PlanEngine.Session original = sessions.stream()
        .filter(session -> session.date().isBefore(TODAY) && session.km() > 2)
        .max(Comparator.comparingDouble(PlanEngine.Session::km)).orElseThrow();
    LocalDate destination = TODAY.plusDays(1).datesUntil(TODAY.plusDays(7))
        .filter(date -> sessions.stream().noneMatch(session -> session.date().equals(date)))
        .findFirst().orElseThrow();
    store.v103(store.v103().put("race", new JSONObject().put("planId", store.planId())
        .put("date", destination.plusDays(daysBeforeRace).toString()).put("km", 5)));
    return new MoveFixture(store, original, destination);
  }

  private static void reviewedMove(Path dir, int daysBeforeRace) {
    Context context = context(dir);
    MoveFixture move = missedMove(context, daysBeforeRace);
    String key = key(move.store(), move.original());
    if (daysBeforeRace == 7) {
      move.store().skip(key, true);
      move.store().skip(key, false);
    }
    String fingerprint = move.store().proposalFingerprint();
    String preview = move.store().previewMove(fingerprint, key, move.destination());
    double reviewKm = daysBeforeRace == 1 ? 1.5 : 2.0;
    String reviewTitle = daysBeforeRace == 1 ? "Optional easy shakeout" : "Easy race-week run";
    require(preview.contains(reviewTitle)
            && preview.contains(String.format(Locale.ROOT, "%s · %.1f km", move.destination(), reviewKm)),
        "Move preview failed to apply race taper: " + preview);
    move.store().move(fingerprint, key, move.destination());
    PlanEngine.Session saved = session(new RunStore(context), move.original().id());
    require(saved.date().equals(move.destination()) && saved.title().equals(reviewTitle)
            && saved.km() == reviewKm && preview.contains(saved.instructions()),
        "Saved target differs from review: " + saved);
  }

  private static void staleMove(Path dir) {
    MoveFixture move = missedMove(context(dir), 7);
    RunStore store = move.store();
    String key = key(store, move.original());
    String fingerprint = store.proposalFingerprint();
    store.previewMove(fingerprint, key, move.destination());
    store.add(run("free:new-activity", ""));
    boolean rejected = false;
    try {
      store.move(fingerprint, key, move.destination());
    } catch (IllegalStateException expected) {
      rejected = true;
    }
    require(rejected, "Move accepted a review that preceded a new activity");
    require(session(store, move.original().id()).equals(move.original()), "Stale review changed plan");
    require(store.completed("free:new-activity"), "Stale review lost new activity");
  }

  private static void walkingGpx(Path dir) throws Exception {
    List<ActivityFiles.Sample> points = List.of(
        new ActivityFiles.Sample(0, 0, FIRST_POINT, 0, 1),
        new ActivityFiles.Sample(0, 0.0002, FIRST_POINT + 20_000, 0, 1));
    String gpx = ActivityFiles.gpx(points);
    ActivityFiles.Imported compatibleRun = ActivityFiles.parse(gpx.getBytes(StandardCharsets.UTF_8));
    // Use the same walk markup as the native export path.
    String running = gpx.replace("<trkseg>", "<type> Running </type><trkseg>");
    require(!running.equals(gpx), "Running fixture lacks a track segment");
    ActivityFiles.parse(running.getBytes(StandardCharsets.UTF_8));
    byte[] walkGpx = gpx.replace("OpenRun run</name>", "OpenRun walk</name><type>Walking</type>")
        .getBytes(StandardCharsets.UTF_8);

    RunStore store = new RunStore(context(dir));
    store.add(run("free:existing-run", ""));
    List<RunStore.Run> originalRuns = store.runs();
    RunStore.Run walk = new RunStore.Run("walk:exported", compatibleRun.date(), compatibleRun.km(),
        1, 5, 2, false, "Garmin file", "", 0, compatibleRun.seconds());
    JSONObject origin = RunStore.origin("Garmin file", "walk-export", FIRST_POINT, FIRST_POINT + 20_000);
    require(store.importActivity(walk, true, origin) == RunStore.ImportResult.ADDED, "Walk was not saved");
    require(store.importActivity(walk, true, origin) == RunStore.ImportResult.DUPLICATE, "Walk reimport added a duplicate");
    RunStore.Run similar = new RunStore.Run("walk:similar", walk.date(), walk.km(),
        1, 5, 2, false, "Garmin file", "", 0, walk.seconds());
    require(store.importActivity(similar, true,
        RunStore.origin("Garmin file", "near-duplicate", FIRST_POINT, FIRST_POINT + 20_000))
        == RunStore.ImportResult.REVIEW, "Similar walk bypassed duplicate review");
    require(store.walks().length() == 1 && store.runs().equals(originalRuns),
        "Walk import changed running history or added an unreviewed walk");

    try {
      ActivityFiles.parse(walkGpx);
    } catch (IllegalArgumentException rejected) {
      return;
    }
    throw new AssertionError("The run import parser accepted OpenRun's Walking GPX");
  }

  private static void unskip(Path dir) {
    Context context = context(dir);
    RunStore store = new RunStore(context);
    store.save(new PlanEngine.Config(8, 3, 12, 5, TODAY));
    List<PlanEngine.Session> sessions = store.plannedSessions();
    PlanEngine.Session skipped = sessions.get(0);
    PlanEngine.Session moved = sessions.get(1);
    String skippedKey = key(store, skipped), movedKey = key(store, moved);
    store.skip(skippedKey, true);
    store.move(movedKey, skipped.date());
    String conflict = "";
    try {
      store.skip(skippedKey, false);
    } catch (IllegalArgumentException | IllegalStateException expected) {
      conflict = String.valueOf(expected.getMessage()).toLowerCase(Locale.ROOT);
    }
    RunStore reopened = new RunStore(context);
    long active = reopened.plannedSessions().stream()
        .filter(session -> session.date().equals(skipped.date()) && !reopened.skipped(key(reopened, session)))
        .count();
    require(active == 1 && reopened.skipped(skippedKey), "Unskip left " + active + " active workouts on the date");
    require(conflict.contains("day") || conflict.contains("date") || conflict.contains("scheduled"),
        "Unskip did not explain the scheduling conflict");
    reopened.move(movedKey, moved.date());
    reopened.skip(skippedKey, false);
    require(!new RunStore(context).skipped(skippedKey), "Unskip failed after date was cleared");
  }

  private static void backupCapacity(Path dir) throws Exception {
    Context source = context(dir.resolve("source"));
    RunStore store = new RunStore(source);
    int routes = 32;
    for (int i = 0; i < routes; i++) {
      String route = "route-capacity-" + i + ".jsonl";
      writeRoute(source.getFileStreamPath(route).toPath(), 512);
      store.add(run("free:capacity-" + i, route));
    }
    int manifestSize;
    try (var archive = new ZipInputStream(new ByteArrayInputStream(export(source, store)))) {
      require(archive.getNextEntry().getName().equals("manifest.json"), "Backup has no leading manifest");
      manifestSize = archive.readAllBytes().length;
    }
    require(manifestSize > 1, "Missing manifest size");

    for (int delta : new int[]{-1, 0, 1}) {
      long routeBytes = BACKUP_LIMIT - manifestSize + delta;
      for (int i = 0; i < routes; i++) {
        long size = routeBytes / routes + (i == routes - 1 ? routeBytes % routes : 0);
        writeRoute(source.getFileStreamPath("route-capacity-" + i + ".jsonl").toPath(), size);
      }

      byte[] backup;
      try {
        backup = export(source, store);
      } catch (IllegalArgumentException | IOException rejected) {
        String message = String.valueOf(rejected.getMessage()).toLowerCase(Locale.ROOT);
        require(delta > 0 && (message.contains("size") || message.contains("limit") || message.contains("mb")),
            "Export failed at " + delta + " byte(s) from the expanded limit: " + rejected);
        continue;
      }
      require(delta <= 0,
          "Export reported success at " + (BACKUP_LIMIT + delta) + " expanded bytes including the manifest");
      Context target = context(dir.resolve("target-" + delta));
      RunStore restored = new RunStore(target);
      BackupManager.restoreFrom(target, restored, new ByteArrayInputStream(backup));
      require(restored.runs().size() == routes, "Backup lost activity rows");
      for (var run : store.runs()) {
        RunStore.Run copy = restored.runs().stream()
            .filter(candidate -> candidate.sessionId().equals(run.sessionId())).findFirst().orElseThrow();
        require(Files.mismatch(source.getFileStreamPath(run.routeFile()).toPath(),
            target.getFileStreamPath(copy.routeFile()).toPath()) == -1, "Restored route bytes differ");
      }
    }
  }

  private static void writeRoute(Path path, long size) throws IOException {
    // Whitespace keeps each record valid and the archive highly compressible.
    int recordBytes = 512;
    long rows = size / recordBytes;
    require(rows > 0 && rows <= 150_000, "Capacity fixture has invalid point count");
    try (OutputStream output = new BufferedOutputStream(Files.newOutputStream(path))) {
      for (long i = 0; i < rows; i++) {
        String json = routePoint(0.123, FIRST_POINT + i * 1_000, 140, 1);
        int rowSize = recordBytes + (int) (i == rows - 1 ? size % recordBytes : 0);
        output.write((json + " ".repeat(rowSize - json.length() - 1) + "\n").getBytes(StandardCharsets.UTF_8));
      }
    }
    require(Files.size(path) == size, "Route fixture size is wrong");
  }

  private static void treadmill(Path dir) throws Exception {
    Context context = context(dir);
    RunStore store = new RunStore(context);
    store.save(new PlanEngine.Config(8, 3, 12, 5, TODAY));
    var first = store.plannedSessions().get(0);
    store.v103(store.v103().put("race", new JSONObject().put("planId", store.planId())
        .put("date", first.date().plusDays(1).toString()).put("km", 5)));
    PlanEngine.Session target = store.plannedSessions().get(0);
    String key = key(store, target);
    JSONObject active = new JSONObject().put("id", "treadmill").put("kind", "Run")
        .put("date", target.date().toString()).put("planned", key).put("goal", 30);
    V103Data.clock(active, new IndoorClock(1800, 0, 1, true, false));
    store.v103(store.v103().put("activeIndoor", active));
    JSONObject review = new JSONObject(active.toString()).put("distanceSource", "Machine entered")
        .put("km", target.km()).put("effort", 4).put("fatigue", 2).put("pain", false);
    store.finishIndoor(review, 0, new JSONObject().put("stage", -1).put("complete", true));

    RunStore reopened = new RunStore(context);
    require(!reopened.indoorPending(), "An indoor session remained pending after saving");
    require(reopened.completed("indoor:treadmill") && reopened.runs().size() == 1,
        "Indoor save did not preserve one distinct history record");
    require(reopened.completed(key), "Measured treadmill run did not complete its selected workout");
    require(target.equals(session(reopened, target.id())), "Treadmill completion changed reviewed target");
    var week = reopened.weekEntries(target.date().with(java.time.DayOfWeek.MONDAY), target.date());
    require(week.stream().filter(entry -> entry.session().id().equals(target.id())
        && entry.status().equals("Completed") && entry.activity().sessionId().equals("indoor:treadmill"))
        .count() == 1, "Weekly recap lost or duplicated the treadmill match");
    var second = reopened.plannedSessions().get(1);
    String next = key(reopened, second);
    active.put("id", "estimated").put("planned", next).put("date", second.date().toString());
    reopened.v103(reopened.v103().put("activeIndoor", active));
    reopened.finishIndoor(new JSONObject(review.toString()).put("id", "estimated")
        .put("planned", next).put("date", second.date().toString()).put("distanceSource", "Phone steps estimate").put("phoneSteps", 3000).put("stepLength", 0.8).put("km", 2.4),
        0, new JSONObject().put("stage", -1).put("complete", true));
    require(!reopened.completed(next) && reopened.completed("indoor:estimated"),
        "Estimated distance should stay in history without completing a planned run");
    active.put("date", target.date().toString());
    active.put("id", "partial").put("planned", next);
    reopened.v103(reopened.v103().put("activeIndoor", active));
    reopened.finishIndoor(review.put("id", "partial").put("planned", next), 0,
        new JSONObject().put("stage", -1).put("complete", false));
    require(!reopened.completed(next) && reopened.completed("indoor:partial"),
        "Partial run must remain in history without completing the next workout");
  }

  private static void indoorReboot(Path dir, boolean paused) throws Exception {
    Context c = context(dir);
    RunStore store = new RunStore(c);
    long end = FIRST_POINT + 600_000;
    var active = new JSONObject().put("id", "reboot").put("kind", "Walk")
        .put("date", TODAY.toString()).put("goal", 0).put("startedAtWall", FIRST_POINT);
    var clock = new IndoorClock(600, 900_000, 1, paused, false);
    active.put("pausedAtWall", end);
    V103Data.clock(active, clock);
    V103Data.snapshotIndoorClock(active, 30_000, 2);
    store.v103(store.v103().put("activeIndoor", active));
    var review = new JSONObject(active.toString()).put("km", JSONObject.NULL)
        .put("effort", 3).put("fatigue", 2).put("pain", false)
        .put("endedAtWall", end + 3_600_000);
    store.finishIndoor(review);
    RunStore reopened = new RunStore(c);
    var history = reopened.v103().getJSONArray("indoor").getJSONObject(0);
    require(history.getLong("seconds") == 600, "Recovered duration changed");
    var candidates = HealthWritePlan.available(c, reopened);
    if (paused) {
      require(candidates.size() == 1 && candidates.get(0).end().toEpochMilli() == end,
          "Export lost the recorded pause endpoint");
    } else {
      require(history.optLong("endedAtWall") == 0 && candidates.isEmpty(),
          "Review time became the end of an interrupted workout");
    }
  }

  private static void gpsExports(Path dir) throws Exception {
    Context c = context(dir);
    RunStore store = new RunStore(c);
    long end = FIRST_POINT + 750_000;
    writeTimestampedRoute(dir);
    store.add(run("free:original", ROUTE));
    for (var recording : List.of(
        exportRun("free:recovered", "Recovered GPS", ROUTE),
        exportRun("walk:corrected", "Manual walk distance", ""))) {
      var draft = new JSONObject().put("id", recording.sessionId()).put("route", ROUTE)
          .put("startedAtWall", FIRST_POINT).put("endedAtWall", end).toString();
      store.checkpoint(draft);
      store.finishRecording(recording, null, draft);
    }
    RunStore reopened = new RunStore(c);
    var candidates = HealthWritePlan.available(c, reopened);
    require(candidates.size() == 3, "Legacy original, recovered run and corrected walk must be selectable");
    var original = HealthWritePlan.find(c, reopened, "free:original");
    var recovered = HealthWritePlan.find(c, reopened, "free:recovered");
    var corrected = HealthWritePlan.find(c, reopened, "walk:corrected");
    require(original.end().toEpochMilli() == FIRST_POINT + 600_000
        && recovered.end().toEpochMilli() == end && corrected.end().toEpochMilli() == end
        && recovered.start().equals(original.start()) && corrected.start().equals(original.start()),
        "Export endpoints must come from the recording");
    require(corrected.walking() && corrected.km() == 1
        && corrected.distanceSource().equals("Manually corrected distance"), "Manual distance was mislabeled");
  }

  private static void importExport(Path dir) throws Exception {
    Context c = context(dir);
    RunStore store = new RunStore(c);
    writeTimestampedRoute(dir);
    var imported = exportRun("health:external", "GPS", ROUTE);
    require(store.importActivity(imported, false, RunStore.origin("Example provider", "provider-id",
        FIRST_POINT, FIRST_POINT + 600_000)) == RunStore.ImportResult.ADDED, "Import setup failed");
    RunStore reopened = new RunStore(c);
    require(HealthWritePlan.available(c, reopened).isEmpty(), "An imported route became selectable");
    try {
      HealthWritePlan.find(c, reopened, imported.sessionId());
      throw new AssertionError("Direct lookup allowed re-export");
    } catch (IllegalArgumentException expected) {
      require(expected.getMessage().contains("imported"), "Import rejected for an unrelated reason");
    }
  }

  private static RunStore.Run exportRun(String id, String source, String route) {
    return new RunStore.Run(id, TODAY.toString(), 1, 10, 5, 2, false, source, route, 0, 600);
  }

  private static void writeTimestampedRoute(Path dir) throws IOException {
    Files.writeString(dir.resolve(ROUTE), routePoint(0, FIRST_POINT, 0, 0) + "\n"
        + routePoint(0.01, FIRST_POINT + 600_000, 0, 0) + "\n");
  }

  private static byte[] export(Context context, RunStore store) throws Exception {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    BackupManager.exportTo(context, store, output);
    return output.toByteArray();
  }

  private static Context context(Path folder) {
    return new Context(folder.toFile());
  }

  private static String routePoint(double longitude, long time, int hr, int segment) {
    return new JSONObject().put("lat", 0).put("lon", longitude).put("time", time)
        .put("hr", hr).put("segment", segment).toString();
  }

  private static RunStore.Run run(String id, String filename) {
    return new RunStore.Run(id, TODAY.toString(), 1, 10, 5, 2, false, "GPS", filename, 0, 600);
  }

  private static String key(RunStore store, PlanEngine.Session session) {
    return store.planId() + ":" + session.id();
  }

  private static PlanEngine.Session session(RunStore store, String id) {
    return store.plannedSessions().stream().filter(session -> session.id().equals(id)).findFirst().orElseThrow();
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
