package app.rwun;

import android.content.Context;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** Bounded portable ZIP backup. Restore stages routes before committing preferences. */
final class BackupManager {
  private static final int LIMIT = 50 * 1024 * 1024;
  private static final int MAX_ENTRIES = 10_001;
  private static final int MAX_ROUTE_POINTS = 150_000;
  private static final int MAX_ROUTE_LINE_BYTES = 64 * 1024;
  private static final String MANIFEST = "manifest.json";

  private record RouteSnapshot(long sourceBytes, long encodedBytes, byte[] digest) {}

  static void exportTo(Context context, RunStore store, OutputStream output) throws Exception {
    synchronized (RunStore.LOCK) {
      requireIdle(store);
      JSONObject data = store.backupPreferences();
      RunStore.validatePreferences(data);
      byte[] manifest = new JSONObject().put("app", "Rwun").put("schema", 1)
          .put("preferences", data).toString().getBytes(StandardCharsets.UTF_8);
      JSONArray rows = allRows(data);
      Set<String> routes = new LinkedHashSet<>();
      for (int i = 0; i < rows.length(); i++) {
        String route = rows.getJSONObject(i).optString("route", "");
        if (route.isEmpty()) continue;
        if (!isRouteName(route)) throw new IllegalArgumentException("Unsupported backup route name");
        routes.add(route);
      }
      if (routes.size() >= MAX_ENTRIES) throw new IllegalArgumentException("Too many backup entries");

      long remaining = LIMIT - manifest.length;
      for (String route : routes) remaining -= Files.size(context.getFileStreamPath(route).toPath());
      requireSpace(remaining);

      // Validate the source files before starting ZIP output. Compare the bytes again during
      // encoding so a file replaced or changed after preflight cannot produce a successful export.
      Map<String, RouteSnapshot> snapshots = new LinkedHashMap<>();
      long sourceBudget = LIMIT - manifest.length;
      long encodedBudget = sourceBudget;
      for (String route : routes) {
        try (InputStream input = context.openFileInput(route)) {
          RouteSnapshot snapshot = copyRoute(input, null, sourceBudget, encodedBudget, true);
          sourceBudget -= snapshot.sourceBytes();
          encodedBudget -= snapshot.encodedBytes();
          snapshots.put(route, snapshot);
        }
      }

      try (ZipOutputStream zip = new ZipOutputStream(output)) {
        zip.putNextEntry(new ZipEntry(MANIFEST));
        zip.write(manifest);
        zip.closeEntry();
        for (var item : snapshots.entrySet()) {
          String route = item.getKey();
          RouteSnapshot expected = item.getValue();
          zip.putNextEntry(new ZipEntry(route));
          try (InputStream input = context.openFileInput(route)) {
            RouteSnapshot actual = copyRoute(input, zip, expected.sourceBytes(), expected.encodedBytes(), true);
            if (actual.sourceBytes() != expected.sourceBytes()
                || actual.encodedBytes() != expected.encodedBytes()
                || !MessageDigest.isEqual(actual.digest(), expected.digest())) {
              throw new IOException("A saved route changed during backup. Try exporting again.");
            }
          }
          zip.closeEntry();
        }
      }
    }
  }

  static void restoreFrom(Context context, RunStore store, InputStream input) throws Exception {
    synchronized (RunStore.LOCK) {
      requireIdle(store);
      Map<String, String> staged = new HashMap<>();
      Set<String> used;
      try {
        byte[] manifest = null;
        Set<String> names = new HashSet<>();
        long remaining = LIMIT;
        long encodedBudget = LIMIT;
        try (ZipInputStream zip = new ZipInputStream(input)) {
          ZipEntry entry;
          while ((entry = zip.getNextEntry()) != null) {
            String name = entry.getName();
            if (entry.isDirectory() || (!name.equals(MANIFEST) && !isRouteName(name))
                || !names.add(name) || names.size() > MAX_ENTRIES) {
              throw new IllegalArgumentException("Unsupported backup entry");
            }
            if (name.equals(MANIFEST)) {
              manifest = readManifest(zip, Math.min(remaining, encodedBudget));
              remaining -= manifest.length;
              encodedBudget -= manifest.length;
            } else {
              String replacement = "route-" + UUID.randomUUID() + ".jsonl";
              staged.put(name, replacement);
              try (FileOutputStream file = context.openFileOutput(replacement, Context.MODE_PRIVATE);
                   OutputStream buffered = new BufferedOutputStream(file)) {
                RouteSnapshot snapshot = copyRoute(zip, buffered, remaining, encodedBudget, false);
                remaining -= snapshot.sourceBytes();
                encodedBudget -= snapshot.encodedBytes();
                buffered.flush();
                file.getFD().sync();
              }
            }
          }
        }

        if (manifest == null) throw new IllegalArgumentException("Backup manifest is missing");
        JSONObject header = readObject(manifest);
        if (!"Rwun".equals(header.opt("app")) || !Integer.valueOf(1).equals(header.opt("schema"))) {
          throw new IllegalArgumentException("Unsupported backup format");
        }
        JSONObject data = header.getJSONObject("preferences");
        RunStore.validatePreferences(data);
        used = remapRoutes(data, staged);
        store.restorePreferences(data);
      } catch (Exception error) {
        for (String file : staged.values()) context.deleteFile(file);
        throw error;
      }
      // Extra route entries were validated for legacy compatibility. Keep only referenced routes.
      for (var item : staged.entrySet()) {
        if (!used.contains(item.getKey())) context.deleteFile(item.getValue());
      }
    }
  }

  private static void requireIdle(RunStore store) {
    if (!store.checkpoint().isEmpty() || store.indoorPending()) {
      throw new IllegalStateException("Finish or recover the pending run before backup/restore");
    }
  }

  private static boolean isRouteName(String name) {
    return name.matches("route-[a-zA-Z0-9-]+\\.jsonl");
  }

  private static void requireSpace(long remaining) {
    if (remaining < 0) throw new IllegalArgumentException("Expanded backup exceeds the 50 MB limit");
  }

  private static byte[] readManifest(InputStream input, long remaining) throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    int count;
    while ((count = input.read(buffer)) != -1) {
      remaining -= count;
      requireSpace(remaining);
      output.write(buffer, 0, count);
    }
    return output.toByteArray();
  }

  private static RouteSnapshot copyRoute(InputStream input, OutputStream output,
      long sourceBudget, long encodedBudget, boolean fingerprint) throws Exception {
    RouteReader reader = new RouteReader(input, sourceBudget, fingerprint);
    ByteArrayOutputStream line = new ByteArrayOutputStream();
    int points = 0;
    long written = 0;
    while (reader.readLine(line)) {
      if (++points > MAX_ROUTE_POINTS) throw new IllegalArgumentException("Too many route points");
      byte[] raw = line.toByteArray();
      JSONObject point = readObject(raw);
      byte[] normalized = normalizePoint(point, raw);
      written += normalized.length;
      requireSpace(encodedBudget - written);
      if (output != null) output.write(normalized);
    }
    return new RouteSnapshot(reader.bytes, written, reader.digest == null ? null : reader.digest.digest());
  }

  private static JSONObject readObject(byte[] bytes) throws Exception {
    String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    JSONTokener tokens = new JSONTokener(text);
    Object result = tokens.nextValue();
    if (!(result instanceof JSONObject object) || tokens.nextClean() != 0 || text.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("Invalid JSON object in backup");
    }
    return object;
  }

  private static byte[] normalizePoint(JSONObject point, byte[] raw) throws Exception {
    long segment = point.has("segment") ? whole(point.get("segment")) : 0;
    if (!validCoordinate(point.get("lat"), 90) || !validCoordinate(point.get("lon"), 180)
        || whole(point.get("time")) < 0
        || segment < 0 || segment > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Invalid saved route point");
    }
    if (point.has("hr")) {
      long hr = whole(point.get("hr"));
      if (hr < 0 || hr > 250) {
        // Earlier importers accepted out-of-range integer readings for otherwise valid points.
        // Recover that isolated field without inventing a measurement or editing the source.
        point.put("hr", 0);
        String ending = raw[raw.length - 1] == '\n' ? "\n"
            : raw[raw.length - 1] == '\r' ? "\r" : "";
        if (ending.equals("\n") && raw.length > 1 && raw[raw.length - 2] == '\r') ending = "\r\n";
        return (point.toString() + ending).getBytes(StandardCharsets.UTF_8);
      }
    }
    return raw;
  }

  private static boolean validCoordinate(Object value, double limit) {
    return value instanceof Number number && Double.isFinite(number.doubleValue())
        && Math.abs(number.doubleValue()) <= limit;
  }

  private static long whole(Object value) {
    if (value instanceof Integer || value instanceof Long) return ((Number) value).longValue();
    throw new IllegalArgumentException("Invalid whole number in saved route point");
  }

  /** Reads bounded lines while retaining exact route bytes and original line endings. */
  private static final class RouteReader {
    private final InputStream input;
    private final long budget;
    private final MessageDigest digest;
    private final byte[] buffer = new byte[8192];
    private int cursor;
    private int available;
    private long bytes;

    RouteReader(InputStream input, long budget, boolean fingerprint) throws Exception {
      this.input = input;
      this.budget = budget;
      this.digest = fingerprint ? MessageDigest.getInstance("SHA-256") : null;
    }

    private boolean fill() throws IOException {
      if (cursor < available) return true;
      available = input.read(buffer);
      cursor = 0;
      if (available < 0) return false;
      bytes += available;
      requireSpace(budget - bytes);
      if (digest != null) digest.update(buffer, 0, available);
      return true;
    }

    boolean readLine(ByteArrayOutputStream line) throws IOException {
      line.reset();
      while (fill()) {
        int start = cursor;
        while (cursor < available && buffer[cursor] != '\n' && buffer[cursor] != '\r') cursor++;
        boolean ended = cursor < available;
        if (ended) cursor++;
        if (line.size() + cursor - start > MAX_ROUTE_LINE_BYTES) {
          throw new IllegalArgumentException("Saved route point exceeds the size limit");
        }
        line.write(buffer, start, cursor - start);
        if (ended) {
          if (buffer[cursor - 1] == '\r' && fill() && buffer[cursor] == '\n') {
            if (line.size() == MAX_ROUTE_LINE_BYTES)
              throw new IllegalArgumentException("Saved route point exceeds the size limit");
            line.write(buffer[cursor++]);
          }
          return true;
        }
      }
      return line.size() > 0;
    }
  }

  private static JSONArray allRows(JSONObject data) throws Exception {
    JSONArray rows = new JSONArray(data.optString("runs", "[]"));
    if (data.has("cycling")) {
      JSONObject cycling = new JSONObject(data.getString("cycling"));
      for (String key : List.of("rides", "archivedRecordings")) {
        JSONArray items = CyclingData.rows(cycling, key);
        for (int i = 0; i < items.length(); i++) rows.put(items.getJSONObject(i));
      }
    }
    if (data.has("v103")) {
      JSONArray walks = WalkData.outdoor(new JSONObject(data.getString("v103")));
      for (int i = 0; i < walks.length(); i++) rows.put(walks.getJSONObject(i));
    }
    return rows;
  }

  private static Set<String> remapRoutes(JSONObject data, Map<String, String> staged) throws Exception {
    JSONArray rows = allRows(data);
    Set<String> used = new HashSet<>();
    for (int i = 0; i < rows.length(); i++) {
      JSONObject row = rows.getJSONObject(i);
      String old = row.optString("route", "");
      if (old.isEmpty()) continue;
      String replacement = staged.get(old);
      if (replacement == null) throw new IllegalArgumentException("A referenced route is missing");
      row.put("route", replacement);
      used.add(old);
    }

    int position = new JSONArray(data.optString("runs", "[]")).length();
    data.put("runs", slice(rows, 0, position).toString());
    if (data.has("cycling")) {
      JSONObject cycle = new JSONObject(data.getString("cycling"));
      int count = CyclingData.rows(cycle, "rides").length();
      cycle.put("rides", slice(rows, position, position + count));
      position += count;
      int archived = CyclingData.rows(cycle, "archivedRecordings").length();
      if (archived > 0) cycle.put("archivedRecordings", slice(rows, position, position + archived));
      position += archived;
      data.put("cycling", cycle.toString());
    }
    if (data.has("v103")) {
      JSONObject local = new JSONObject(data.getString("v103"));
      int count = WalkData.outdoor(local).length();
      if (count > 0) local.put("walks", slice(rows, position, position + count));
      data.put("v103", local.toString());
    }
    return used;
  }

  private static JSONArray slice(JSONArray rows, int from, int to) throws Exception {
    JSONArray result = new JSONArray();
    for (int i = from; i < to; i++) result.put(rows.getJSONObject(i));
    return result;
  }
}
