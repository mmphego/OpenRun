package app.rwun;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import org.json.*;

final class RunStore {
  static final Object LOCK=new Object();
  record Run(
      String sessionId,
      String date,
      double km,
      int minutes,
      int rpe,
      int fatigue,
      boolean pain,
      String source,
      String routeFile,
      int avgHr,
      long seconds,
      String workoutType,
      double qualityKm,
      long qualitySeconds,
      double targetPace,
      long benchmark) {
    Run(
        String sessionId,
        String date,
        double km,
        int minutes,
        int rpe,
        int fatigue,
        boolean pain,
        String source,
        String routeFile,
        int avgHr,
        long seconds) {
      this(
          sessionId,
          date,
          km,
          minutes,
          rpe,
          fatigue,
          pain,
          source,
          routeFile,
          avgHr,
          seconds,
          "Unstructured",
          0,
          0,
          0,
          0);
    }

    Run(String id, String date, double km, int minutes) {
      this(id, date, km, minutes, 5, 2, false, "Manual", "", 0, minutes * 60L);
    }
  }

  private final SharedPreferences preferences;
  private String cachedVoiceState;private VoiceGuidance.Settings cachedVoiceSettings;
  VoiceGuidance.Settings voiceSettings(){String raw=preferences.getString("v103","{}");if(cachedVoiceSettings==null||!raw.equals(cachedVoiceState)){try{JSONObject c=new JSONObject(raw).optJSONObject("coaching");cachedVoiceSettings=CoachingMemory.settings(c==null?new JSONObject():c);cachedVoiceState=raw;}catch(JSONException e){throw new IllegalStateException("Voice preferences cannot be read",e);}}return cachedVoiceSettings;}


  RunStore(Context context) {
    this(context.getSharedPreferences("rwun", Context.MODE_PRIVATE));
  }

  RunStore(SharedPreferences preferences) { this.preferences=preferences; }

  PlanEngine.Config config() {
    if (!preferences.contains("start")) return null;
    try {
      return new PlanEngine.Config(
          preferences.getInt("weeks", 8),
          preferences.getInt("days", 3),
          preferences.getFloat("volume", 12),
          Math.round(preferences.getFloat("goal", 5) * 10.0) / 10.0,
          LocalDate.parse(preferences.getString("start", "")));
    } catch (RuntimeException e) {
      throw new IllegalStateException(
          "Saved plan cannot be read. Data has not been overwritten.", e);
    }
  }

  JSONObject v1(){ synchronized(LOCK){try{return new JSONObject(preferences.getString("v1","{}"));}catch(Exception e){throw new IllegalStateException("V1 preferences cannot be read",e);}}}
  void v1(JSONObject data){ synchronized(LOCK){try{V1State.validate(data);commit(new PreferenceEdit(preferences).putString("v1",data.toString()));}catch(Exception e){throw new IllegalArgumentException("Invalid v1 preferences",e);}}}
  void event(String name){ synchronized(LOCK){try{JSONObject data=v1();if(!data.optBoolean("metrics",false))return;V1State.event(data,name,LocalDate.now());v1(data);}catch(Exception ignored){/* Optional metrics never interrupt training. */}}}

  JSONObject cycling(){synchronized(LOCK){return object("cycling");}}
  void cycling(JSONObject d,boolean clear,boolean pain){synchronized(LOCK){try{CyclingData.validate(d);var e=new PreferenceEdit(preferences).putString("cycling",d.toString());if(clear)e.remove("active");if(pain)e.putBoolean("rest",true).putString("adaptReason","Pain reported during cycling. Review recovery before resuming training.");commit(e);}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  List<WeekBalance.Other> otherActivities(){return List.of();}
  void refocus(Context context) { synchronized(LOCK) {
    try {
      if (preferences.getInt("focusVersion", 0) >= 1) return;
      JSONObject cycle = cycling();
      JSONArray archived = CyclingData.rows(cycle, "archivedRecordings");
      JSONObject indoor = cycle.optJSONObject("active");
      if (indoor != null) {
        indoor.put("archiveType", "Indoor ride");
        archived.put(indoor);
        cycle.remove("active");
      }
      boolean clear = false;
      if (!checkpoint().isEmpty()) try {
        JSONObject record = new JSONObject(checkpoint());
        if (record.optBoolean("cycling")) {
          record.put("archiveType", "GPS ride");
          String route = record.optString("route");
          if (!route.isEmpty() && !context.getFileStreamPath(route).isFile())
            record.put("missingRoute", route).put("route", "");
          archived.put(record);
          clear = true;
        }
      } catch (JSONException ignored) {
        // Leave malformed checkpoints available for the recovery screen to discard.
      }
      if (archived.length() > 0) cycle.put("archivedRecordings", archived);
      CyclingData.validate(cycle);
      var edit = new PreferenceEdit(preferences).putString("cycling", cycle.toString()).putInt("focusVersion", 1);
      if (clear) edit.remove("active");
      commit(edit);
    } catch (Exception error) {
      throw new IllegalStateException("Previous recording could not be archived safely", error);
    }
  }}
  JSONArray walks(){return WalkData.outdoor(v103());}
  void addWalk(Run run){addWalk(run,null);}
  void addWalk(Run run,JSONObject reflection){addWalk(run, reflection, false);}
  private void addWalk(Run run,JSONObject reflection,boolean finish){synchronized(LOCK){try{JSONArray rows=walks();for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).getString("id").equals(run.sessionId()))throw new IllegalArgumentException("This walk is already saved");rows.put(WalkData.from(run));WalkData.validate(rows);JSONObject d=v103().put("walks",rows);if(finish)captureGpsOrigin(d,run.sessionId());attachCoachReview(d,run.sessionId(),reflection);V103Data.validate(d);var e=new PreferenceEdit(preferences).putString("v103",d.toString());if(finish)e.remove("active");if(run.pain())e.putBoolean("rest",true).putString("adaptReason","Pain reported during walking. Review recovery before resuming training.");commit(e);}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  void correctWalkDistance(String id,double km){synchronized(LOCK){
    if(!Double.isFinite(km)||km<0||km>250)throw new IllegalArgumentException("Enter a walking distance from 0 to 250 km");
    try{JSONArray rows=walks();for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);if(row.getString("id").equals(id)){
      if(!row.has("recordedSource"))row.put("recordedSource",row.optString("source"));
      row.put("km",km).put("distanceKnown",km>0).put("source","Manual walk distance");
      WalkData.validate(rows);v103(v103().put("walks",rows));return;
    }}throw new IllegalArgumentException("This saved walk was not found");}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}
  }}
  void deleteWalk(String id){synchronized(LOCK){try{JSONObject d=v103();JSONArray keep=new JSONArray(),rows=walks();JSONObject removed=null;for(int i=0;i<rows.length();i++){var r=rows.getJSONObject(i);if(r.getString("id").equals(id))removed=r;else keep.put(r);}if(removed==null)return;if(d.has("walkUndo"))throw new IllegalStateException("Undo the previous walk deletion or wait for its cleanup before deleting another");d.put("walks",keep).put("walkUndo",new JSONObject().put("walk",removed).put("expires",System.currentTimeMillis()+900000));v103(d);}catch(Exception e){throw new IllegalArgumentException(e);}}}
  void undoWalk(){synchronized(LOCK){try{JSONObject d=v103(),u=d.optJSONObject("walkUndo");if(u==null||u.getLong("expires")<System.currentTimeMillis())throw new IllegalArgumentException("The 15-minute undo window ended");JSONArray rows=walks();rows.put(u.getJSONObject("walk"));WalkData.validate(rows);d.put("walks",rows);d.remove("walkUndo");v103(d);}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  void purgeWalkUndo(Context c) { purgeExpiredRoute(c, "walkUndo", "walk", false); }
  JSONObject v103(){synchronized(LOCK){return object("v103");}}
  void v103(JSONObject data){synchronized(LOCK){try{V103Data.validate(data);commit(new PreferenceEdit(preferences).putString("v103",data.toString()));}catch(Exception e){throw new IllegalArgumentException("Invalid feature settings: "+e.getMessage(),e);}}}
  boolean indoorPending(){return v103().has("activeIndoor")||cycling().has("active");}
  String proposalFingerprint(){synchronized(LOCK){return PlanChanges.context(new HashMap<>(preferences.getAll()));}}
  void applyProposal(String fingerprint,List<ScheduleProposer.Change> changes){applyReviewedProposal(fingerprint,changes,"");}
  void applyReviewedProposal(String fingerprint,List<ScheduleProposer.Change> changes,String reviewTicket){synchronized(LOCK){
    commit(proposalEdit(fingerprint,changes,reviewTicket),reviewTicket.isEmpty()?"Weekly adjustment":"Recent-running adaptation",changes.stream().map(ScheduleProposer.Change::reason).distinct().collect(java.util.stream.Collectors.joining(" ")),"Reviewed "+changes.size()+" upcoming workouts. "+runningEvidence());
  }}
  String previewProposal(String fingerprint,List<ScheduleProposer.Change> changes,String reviewTicket){synchronized(LOCK){return PlanChanges.describe(proposalEdit(fingerprint,changes,reviewTicket));}}
  private PreferenceEdit proposalEdit(String fingerprint,List<ScheduleProposer.Change> changes,String reviewTicket){
    if(!reviewTicket.isEmpty()&&v103().optString("raceReview").equals(reviewTicket))throw new IllegalStateException("This running evidence has already been reviewed and applied.");
    if(!fingerprint.equals(proposalFingerprint()))throw new IllegalStateException("Your plan changed. Generate a new preview.");
    if(resting()||!checkpoint().isEmpty()||indoorPending())throw new IllegalStateException("Review the training hold or pending recording first");
    try{JSONObject data=v103(),overrides=data.optJSONObject("overrides");if(overrides==null)overrides=new JSONObject();JSONObject skips=object("skips"),moves=object("moves");Set<LocalDate> occupied=new HashSet<>();Set<String> changed=new HashSet<>();for(var c:changes)if(!changed.add(c.id()))throw new IllegalArgumentException("Duplicate proposal session");
      for(var s:plannedSessions())if(!changed.contains(s.id())&&!skipped(planId()+":"+s.id()))occupied.add(s.date());
      Map<String,PlanEngine.Session> current=new HashMap<>();for(var s:plannedSessions())current.put(s.id(),s);
      for(var c:changes){var old=current.get(c.id());String key=planId()+":"+c.id();if(old==null||completed(key)||old.date().isBefore(LocalDate.now())||skipped(key)||c.km()>old.km()+.001||c.km()<=0)throw new IllegalArgumentException("Proposal changes protected history or increases mileage");if(c.skip()){skips.put(key,true);continue;}if(c.after().isBefore(LocalDate.now())||c.after().isBefore(config().start())||!c.after().isBefore(config().start().plusWeeks(config().weeks()))||!occupied.add(c.after()))throw new IllegalArgumentException("Invalid or occupied proposal date");moves.put(key,c.after().toString());overrides.put(key,new JSONObject().put("date",c.after().toString()).put("km",c.km()).put("factor",factor(c.after())).put("title",c.title()));}
      data.put("overrides",overrides);if(!reviewTicket.isEmpty())data.put("raceReview",reviewTicket);V103Data.validate(data);return new PreferenceEdit(preferences).putString("v103",data.toString()).putString("moves",moves.toString()).putString("skips",skips.toString());
    }catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}
  }
  void matchWorkout(String activity,String session){synchronized(LOCK){if(runs().stream().noneMatch(r->r.sessionId().equals(activity)))throw new IllegalArgumentException("Activity is no longer available");if(completed(session))throw new IllegalArgumentException("Workout is already completed");boolean exists=plannedSessions().stream().anyMatch(s->(planId()+":"+s.id()).equals(session));if(!exists||skipped(session))throw new IllegalArgumentException("Choose an unskipped planned workout");try{JSONObject d=v103(),m=d.optJSONObject("matches");if(m==null)m=new JSONObject();if(m.has(activity))throw new IllegalArgumentException("Unmatch the existing workout first");m.put(activity,session);d.put("matches",m);v103(d);}catch(JSONException e){throw new IllegalArgumentException(e);}}}
  void unmatch(String activity){synchronized(LOCK){JSONObject d=v103(),m=d.optJSONObject("matches");if(m!=null){m.remove(activity);v103(d);}}}
  void correctTotals(String id,double km,long seconds){synchronized(LOCK){try{if(!Double.isFinite(km)||km<=0||km>250||seconds<1||seconds>180000)throw new IllegalArgumentException("Check distance and duration");JSONArray records=new JSONArray(preferences.getString("runs","[]"));boolean found=false;for(int i=0;i<records.length();i++){JSONObject row=records.getJSONObject(i);if(row.getString("id").equals(id)){if(id.startsWith("indoor:"))row.put("source","Indoor · corrected totals");row.put("km",km).put("seconds",seconds).put("minutes",Math.max(1,seconds/60)).put("qualityKm",0).put("qualitySeconds",0).put("targetPace",0).put("benchmark",0);found=true;}}if(!found)throw new IllegalArgumentException("Activity no longer exists");JSONObject d=v103();JSONObject coaching=d.optJSONObject("coaching"),reviews=coaching==null?null:coaching.optJSONObject("reviews"),review=reviews==null?null:reviews.optJSONObject(id);if(review!=null){review.put("complete",false);for(String key:List.of("paceSegments","firstPace","lastPace","variation"))review.remove(key);}JSONArray indoor=d.optJSONArray("indoor");if(indoor!=null)for(int i=0;i<indoor.length();i++){JSONObject row=indoor.getJSONObject(i);if(id.equals("indoor:"+row.getString("id")))row.put("km",km).put("seconds",seconds).put("distanceSource","Corrected totals");}V103Data.validate(d);commit(new PreferenceEdit(preferences).putString("runs",records.toString()).putString("v103",d.toString()));}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  void softDelete(String id){synchronized(LOCK){try{JSONArray rows=new JSONArray(preferences.getString("runs","[]")),keep=new JSONArray();JSONObject removed=null;for(int i=0;i<rows.length();i++){var row=rows.getJSONObject(i);if(row.getString("id").equals(id))removed=row;else keep.put(row);}if(removed==null)return;JSONObject d=v103(),undo=new JSONObject().put("run",removed).put("expires",System.currentTimeMillis()+15*60*1000);JSONArray indoor=d.optJSONArray("indoor");if(indoor!=null){JSONArray retained=new JSONArray();for(int i=0;i<indoor.length();i++){JSONObject row=indoor.getJSONObject(i);if(id.equals("indoor:"+row.getString("id")))undo.put("indoor",row);else retained.put(row);}d.put("indoor",retained);}JSONObject matches=d.optJSONObject("matches");if(matches!=null&&matches.has(id)){undo.put("match",matches.getString(id));matches.remove(id);}d.put("undo",undo);V103Data.validate(d);commit(new PreferenceEdit(preferences).putString("runs",keep.toString()).putString("v103",d.toString()));}catch(Exception e){throw new IllegalArgumentException(e);}}}
  void undoDelete(){synchronized(LOCK){try{JSONObject d=v103(),u=d.optJSONObject("undo");if(u==null||u.getLong("expires")<System.currentTimeMillis())throw new IllegalStateException("The 15-minute undo window has ended");var r=u.getJSONObject("run");JSONArray rows=new JSONArray(preferences.getString("runs","[]"));if(completed(r.getString("id")))throw new IllegalStateException("Activity already restored");rows.put(r);JSONObject check=backupPreferences();check.put("runs",rows.toString());validatePreferences(check);if(u.has("match")){JSONObject matches=d.optJSONObject("matches");if(matches==null)matches=new JSONObject();for(String key:V1State.keys(matches))if(matches.optString(key).equals(u.getString("match")))throw new IllegalStateException("Unmatch the other activity from this workout before restoring this one");matches.put(r.getString("id"),u.getString("match"));d.put("matches",matches);}if(u.has("indoor")){JSONArray indoor=d.optJSONArray("indoor");if(indoor==null)indoor=new JSONArray();indoor.put(u.getJSONObject("indoor"));d.put("indoor",indoor);}d.remove("undo");V103Data.validate(d);commit(new PreferenceEdit(preferences).putString("runs",rows.toString()).putString("v103",d.toString()));}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}

  private PlanEngine.Session matchCompletedTreadmill(JSONObject data, JSONObject active, JSONObject row,
      JSONObject reflection, String activityId) throws JSONException {
    String planned = active.optString("planned");
    if (planned.isEmpty() || reflection == null || !reflection.optBoolean("complete")
        || !"Machine entered".equals(row.optString("distanceSource"))
        || !planned.equals(row.optString("planned")) || skipped(planned) || completed(planned))
      return null;
    // Keep partial, beginner and stale sessions in history without claiming a plan completion.
    var target = plannedSessions().stream()
        .filter(s -> (planId() + ":" + s.id()).equals(planned)).findFirst().orElse(null);
    if (target == null) return null;
    JSONObject matches = data.optJSONObject("matches");
    if (matches == null) matches = new JSONObject();
    matches.put(activityId, planned);
    data.put("matches", matches);
    return target;
  }

  private void retainCompletedTarget(PreferenceEdit edit, PlanEngine.Session target) throws JSONException {
    // Completion can disable tapering or recovery factors. Keep the target actually run.
    var after = new RunStore(PreferenceEdit.view(edit.after));
    if (after.plannedSessions().contains(target)) return;
    JSONObject targets = object("protectedTargets");
    targets.put(planId() + ":" + target.id(), new JSONObject()
        .put("id", target.id()).put("date", target.date().toString())
        .put("km", target.km()).put("title", target.title())
        .put("instructions", target.instructions()));
    PlanChanges.validateTargets(targets);
    edit.putString("protectedTargets", targets.toString());
  }

  void finishIndoor(JSONObject row){finishIndoor(row,0);}
  void finishIndoor(JSONObject row,double calibration){finishIndoor(row,calibration,null);}
  void finishIndoor(JSONObject row,double calibration,JSONObject reflection){synchronized(LOCK){try{JSONObject d=v103();JSONObject active=d.optJSONObject("activeIndoor");if(active==null||!active.getString("id").equals(row.getString("id"))||!active.getBoolean("paused"))throw new IllegalStateException("This session changed. Reopen its review before saving.");if(!active.getString("kind").equals(row.getString("kind"))||!active.getString("date").equals(row.getString("date")))throw new IllegalArgumentException("Session identity changed");
    row.put("startedAtWall",active.optLong("startedAtWall")).put("endedAtWall",active.optLong("pausedAtWall"));
    if(calibration!=0){if(!Double.isFinite(calibration)||calibration<.2||calibration>(row.getString("kind").equals("Walk")?1.5:2)||row.optLong("phoneSteps")<100||!row.optString("distanceSource").equals("Machine entered"))throw new IllegalArgumentException("Invalid calibration evidence");JSONObject lengths=d.optJSONObject("stepLengths");if(lengths==null)lengths=new JSONObject();lengths.put(row.getString("kind"),calibration);d.put("stepLengths",lengths);}JSONArray history=d.optJSONArray("indoor");if(history==null)history=new JSONArray();history.put(row);d.put("indoor",history);if(row.optLong("startedAtWall")>0){JSONObject origins=d.optJSONObject("importOrigins");if(origins==null)origins=new JSONObject();String localId=row.getString("kind").equals("Run")?"indoor:"+row.getString("id"):row.getString("id");long begun=row.getLong("startedAtWall"),ended=row.getLong("endedAtWall");origins.put(localId,origin("OpenRun indoor",localId,ended>=begun?begun:0,ended>=begun?ended:0));d.put("importOrigins",origins);}attachCoachReview(d,row.getString("kind").equals("Run")?"indoor:"+row.getString("id"):row.getString("id"),reflection);d.remove("activeIndoor");PlanEngine.Session target=null;JSONArray records=new JSONArray(preferences.getString("runs","[]"));if(row.getString("kind").equals("Run")&&!row.isNull("km")){String id="indoor:"+row.getString("id");if(completed(id))throw new IllegalArgumentException("Indoor session already saved");target=matchCompletedTreadmill(d,active,row,reflection,id);records.put(new JSONObject().put("id",id).put("date",row.getString("date")).put("km",row.getDouble("km")).put("minutes",Math.max(1,row.getLong("seconds")/60)).put("seconds",row.getLong("seconds")).put("rpe",row.getInt("effort")).put("fatigue",row.getInt("fatigue")).put("pain",row.getBoolean("pain")).put("source","Indoor · "+row.optString("distanceSource","Machine entered")).put("route","").put("hr",0).put("workoutType","Indoor run"));}V103Data.validate(d);var edit=new PreferenceEdit(preferences).putString("v103",d.toString()).putString("runs",records.toString());if(row.getBoolean("pain"))edit.putBoolean("rest",true).putString("adaptReason","Pain reported during an indoor session. Review recovery before further training.");if(target!=null)retainCompletedTarget(edit,target);commit(edit);}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  void deleteIndoorTimeOnly(String id){synchronized(LOCK){if(runs().stream().anyMatch(r->r.sessionId().equals("indoor:"+id)))throw new IllegalStateException("Delete the saved running activity in Progress so it can be undone");try{JSONObject d=v103();JSONArray rows=d.optJSONArray("indoor"),keep=new JSONArray();if(rows!=null)for(int i=0;i<rows.length();i++)if(!rows.getJSONObject(i).getString("id").equals(id))keep.put(rows.getJSONObject(i));d.put("indoor",keep);v103(d);}catch(Exception e){throw new IllegalArgumentException(e);}}}
  void purgeUndo(Context context,boolean replace) { purgeExpiredRoute(context, "undo", "run", replace); }

  String planId() {
    return preferences.getString("planId", preferences.getString("start", "legacy"));
  }

  void save(PlanEngine.Config c) { synchronized(LOCK) {
    JSONObject retained=options();retained.remove("mode");retained.remove("weekdays");retained.remove("longDay");retained.remove("goalPace");
    commit(
        new PreferenceEdit(preferences)
            .putString("planId", UUID.randomUUID().toString())
            .putInt("weeks", c.weeks())
            .putInt("days", c.days())
            .putFloat("volume", (float) c.weeklyKm())
            .putFloat("goal", (float) c.goalKm())
            .putString("start", c.start().toString())
            .remove("moves")
            .remove("schedule")
            .putString("options",retained.toString())
            .remove("skips")
            .remove("adaptFrom")
            .remove("adaptFactor")
            .putString("adaptReason", resting() ? adaptation() : "No adjustments applied.")
            .putBoolean("rest", preferences.getBoolean("rest", false)));
   }}

  /** Atomic creation keeps preview, first week, history and recovery state consistent. */
  void createPlan(PlanEngine.Config c,PaceProfile p,boolean returning){
    createPlan(c,p,returning?OnboardingPlan.returning(c,p):null);
  }

  void createPlan(PlanEngine.Config c,PaceProfile p,PlanPreferences preference){synchronized(LOCK){
    if(!checkpoint().isEmpty())throw new IllegalStateException("Finish or recover the pending run first");
    JSONObject options=options();options.remove("mode");options.remove("weekdays");options.remove("longDay");options.remove("goalPace");
    try{
    if(preference!=null){
      JSONArray days=new JSONArray();
      preference.weekdays().stream().sorted().forEach(day->days.put(day.getValue()));
      options.put("mode",preference.mode()).put("weekdays",days).put("longDay",preference.longDay().getValue());
    }
    validateOptions(options);
    var schedule=preference==null?OnboardingPlan.sessions(c,p,false):preference.generate(c,p);
    commit(new PreferenceEdit(preferences).remove("planPaused").putString("planId",UUID.randomUUID().toString()).putInt("weeks",c.weeks()).putInt("days",c.days()).putFloat("volume",(float)c.weeklyKm()).putFloat("goal",(float)c.goalKm()).putString("start",c.start().toString()).putFloat("profileDistance",(float)p.distanceKm()).putLong("profileSeconds",p.seconds()).putBoolean("speedWork",p.speedWork()).putString("options",options.toString()).putString("schedule",serializeSchedule(schedule).toString()).remove("moves").remove("skips").remove("adaptFrom").remove("adaptFactor").putString("adaptReason",resting()?adaptation():"No adjustments applied."));
    }catch(JSONException e){throw new IllegalArgumentException(e);}
  }}

  /** Commit race identity, generated schedule and settings together; retain history and holds. */
  void createRacePlan(String expectedFingerprint,PlanEngine.Config c,PaceProfile p,JSONObject race,JSONObject options,List<PlanEngine.Session> sessions){if(race==null)throw new IllegalArgumentException("Choose a race");createStructuredPlan(expectedFingerprint,c,p,race,options,sessions);}
  void createGoalPlan(String expectedFingerprint,PlanEngine.Config c,PaceProfile p,JSONObject options,List<PlanEngine.Session> sessions){createStructuredPlan(expectedFingerprint,c,p,null,options,sessions);}
  void createStructuredPlan(String expectedFingerprint,PlanEngine.Config c,PaceProfile p,JSONObject race,JSONObject options,List<PlanEngine.Session> sessions){
    createStructuredPlan(expectedFingerprint,c,p,race,options,sessions,"Plan created","Plan created from reviewed running history.","Deterministic OpenRun rules; "+runningEvidence());
  }
  void createStructuredPlan(String expectedFingerprint,PlanEngine.Config c,PaceProfile p,JSONObject race,JSONObject options,List<PlanEngine.Session> sessions,String kind,String reason,String evidence){synchronized(LOCK){
    if(!expectedFingerprint.equals(proposalFingerprint()))throw new IllegalStateException("Your plan or running history changed. Preview again.");
    if(!checkpoint().isEmpty()||indoorPending())throw new IllegalStateException("Finish or recover your pending session first");
    try{
      String id=UUID.randomUUID().toString();JSONObject target=race==null?null:new JSONObject(race.toString()).put("planId",id),data=v103();if(target==null)data.remove("race");else data.put("race",target);V103Data.validate(data);validateOptions(options);
      if(options.getJSONArray("weekdays").length()!=c.days()||(target!=null&&(Math.abs(target.getDouble("km")-c.goalKm())>.001||!LocalDate.parse(target.getString("date")).equals(c.start().plusWeeks(c.weeks())))))throw new IllegalArgumentException("Race and training dates disagree");
      if (sessions.size() != c.weeks() * c.days()
          || sessions.stream().anyMatch(session -> !session.id().matches("[0-9]{1,2}-[0-6]")
              || session.id().charAt(session.id().length() - 1) - '0' >= c.days()))
        throw new IllegalArgumentException("Incomplete training schedule");
      JSONObject candidate=new JSONObject().put("weeks",c.weeks()).put("days",c.days()).put("volume",c.weeklyKm()).put("goal",c.goalKm()).put("start",c.start().toString()).put("schedule",serializeSchedule(sessions).toString());validatePreferences(candidate);
      commit(new PreferenceEdit(preferences).remove("planPaused").putString("planId",id).putInt("weeks",c.weeks()).putInt("days",c.days()).putFloat("volume",(float)c.weeklyKm()).putFloat("goal",(float)c.goalKm()).putString("start",c.start().toString()).putFloat("profileDistance",(float)p.distanceKm()).putLong("profileSeconds",p.seconds()).putBoolean("speedWork",p.speedWork()).putString("options",options.toString()).putString("schedule",serializeSchedule(sessions).toString()).putString("v103",data.toString()).remove("moves").remove("skips").remove("adaptFrom").remove("adaptFactor").putString("adaptReason",resting()?adaptation():reason),kind,reason,evidence);
    }catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}
  }}

  boolean planPaused(){return preferences.getBoolean("planPaused",false);}
  private void requirePlanManagement(String fingerprint){
    requirePreview(fingerprint);
    if(config()==null)throw new IllegalStateException("There is no current plan.");
    if(!checkpoint().isEmpty()||indoorPending())throw new IllegalStateException("Finish or recover the pending session first.");
  }
  void setPlanPaused(String fingerprint,boolean paused){synchronized(LOCK){
    requirePlanManagement(fingerprint);
    if(planPaused()==paused)throw new IllegalStateException("The plan status has already changed.");
    commit(new PreferenceEdit(preferences).putBoolean("planPaused",paused),paused?"Plan paused":"Plan resumed",paused?"Plan paused by you.":"Plan resumed by you.","User reviewed plan status.");
  }}
  void deletePlan(String fingerprint){synchronized(LOCK){
    requirePlanManagement(fingerprint);
    PreferenceEdit edit=new PreferenceEdit(preferences);
    for(String key:List.of("start","planId","weeks","days","volume","goal","schedule","moves","skips","planPaused"))edit.remove(key);
    commit(edit,"Plan deleted","Current plan deleted by you.","Saved activities and recovery holds retained.");
  }}

  /** Restart creates new completion IDs; historical runs, pace profile and safety hold remain. */
  void restartPlan(LocalDate start){ synchronized(LOCK) {
    if(start==null)throw new IllegalArgumentException("Choose a start date.");
    if(config()==null)throw new IllegalStateException("Create a plan first.");
    if(!checkpoint().isEmpty())throw new IllegalStateException("Finish, recover or discard the pending run first.");
    var current=config();var next=new PlanEngine.Config(current.weeks(),current.days(),current.weeklyKm(),current.goalKm(),start);
    var editor=new PreferenceEdit(preferences).putString("planId",UUID.randomUUID().toString()).putString("start",start.toString()).remove("moves").remove("skips").remove("schedule");
    if(options().has("weekdays"))editor.putString("schedule",serializeSchedule(preferred(next,options())).toString());
    commit(editor);
   }}

  List<Run> runs() { synchronized(LOCK) {
    List<Run> result = new ArrayList<>();
    try {
      JSONArray a = new JSONArray(preferences.getString("runs", "[]"));
      for (int i = 0; i < a.length(); i++) {
        JSONObject o = a.getJSONObject(i);
        result.add(
            new Run(
                o.getString("id"),
                o.getString("date"),
                o.getDouble("km"),
                o.getInt("minutes"),
                o.optInt("rpe", 5),
                o.optInt("fatigue", 2),
                o.optBoolean("pain"),
                o.optString("source", "Manual"),
                o.optString("route", ""),
                o.optInt("hr"),
                o.optLong("seconds", o.getInt("minutes") * 60L),
                o.optString("workoutType", "Unstructured"),
                o.optDouble("qualityKm", 0),
                o.optLong("qualitySeconds", 0),
                o.optDouble("targetPace", 0),
                o.optLong("benchmark", 0)));
      }
    } catch (JSONException e) {
      throw new IllegalStateException(
          "Run history cannot be read. Data has not been overwritten.", e);
    }
    result.sort(Comparator.comparing(Run::date));
    return result;
   }}

  boolean shorter(String id) {
    return runs().stream().anyMatch(r->r.sessionId().equals(id) && "Completed shorter version".equals(r.workoutType()));
  }

  boolean completed(String id) {
    if(id.startsWith("walk:")){JSONArray rows=walks();for(int i=0;i<rows.length();i++)if(rows.optJSONObject(i).optString("id").equals(id))return true;}
    if(runs().stream().anyMatch(r->r.sessionId().equals(id)))return true;
    JSONObject matches=v103().optJSONObject("matches");if(matches!=null)for(String key:V1State.keys(matches))if(matches.optString(key).equals(id)&&runs().stream().anyMatch(r->r.sessionId().equals(key)))return true;return false;
  }

  enum ImportResult { ADDED, DUPLICATE, REVIEW }
  static JSONObject importRow(Run r){try{return new JSONObject().put("id",r.sessionId()).put("date",r.date()).put("km",r.km()).put("minutes",r.minutes()).put("seconds",r.seconds()).put("rpe",r.rpe()).put("fatigue",r.fatigue()).put("pain",r.pain()).put("source",r.source()).put("route",r.routeFile()).put("hr",r.avgHr()).put("distanceKnown",r.km()>0);}catch(Exception e){throw new IllegalArgumentException(e);}}
  private static Run importedRun(JSONObject row)throws Exception{return new Run(row.getString("id"),row.getString("date"),row.getDouble("km"),row.getInt("minutes"),row.getInt("rpe"),row.getInt("fatigue"),row.getBoolean("pain"),row.getString("source"),row.optString("route"),row.optInt("hr"),row.getLong("seconds"));}
  static JSONObject origin(String provider,String external,long started,long ended){try{return new JSONObject().put("provider",provider).put("externalId",external).put("started",started).put("ended",ended);}catch(Exception e){throw new IllegalArgumentException(e);}}
  JSONArray pendingImports(){JSONArray a=v103().optJSONArray("possibleImports");return a==null?new JSONArray():a;}
  JSONObject possibleImport(Run candidate,boolean walk,JSONObject origin){synchronized(LOCK){
    JSONObject incoming=importRow(candidate),origins=v103().optJSONObject("importOrigins");
    List<JSONObject> rows=new ArrayList<>();if(walk)rows.addAll(WalkData.all(v103()));else for(var run:runs())rows.add(importRow(run));
    for(JSONObject row:rows){if(row.optString("id").equals(candidate.sessionId()))continue;JSONObject previous=origins==null?null:origins.optJSONObject(row.optString("id"));if(ActivityImportPolicy.possible(incoming,row,origin,previous))return row;}
    return null;
  }}
  ImportResult importActivity(Run run,boolean walk,JSONObject origin){synchronized(LOCK){try{
    ActivityImportPolicy.validateOrigin(origin);
    JSONObject d=v103(),ignored=d.optJSONObject("ignoredImports");
    if(completed(run.sessionId())||ignored!=null&&ignored.optBoolean(run.sessionId()))return ImportResult.DUPLICATE;
    JSONArray queue=pendingImports();for(int i=0;i<queue.length();i++)if(queue.getJSONObject(i).getString("id").equals(run.sessionId()))return ImportResult.REVIEW;
    JSONObject row=importRow(run),match=possibleImport(run,walk,origin);
    if(match!=null){if(queue.length()>=500)throw new IllegalStateException("Review pending imports before importing more activities");
      row.put("walk",walk).put("origin",origin).put("matchId",match.optString("id")).put("matchSource",match.optString("source",match.optString("distanceSource","Saved activity"))).put("matchKm",match.optDouble("km")).put("matchSeconds",match.optLong("seconds"));
      JSONObject origins=d.optJSONObject("importOrigins"),matched=origins==null?null:origins.optJSONObject(match.optString("id"));row.put("matchDate",match.optString("date")).put("matchStarted",matched==null?0:matched.optLong("started"));queue.put(row);d.put("possibleImports",queue);v103(d);return ImportResult.REVIEW;
    }
    commitImport(d,row,walk,origin);return ImportResult.ADDED;
  }catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  void resolveImport(String id,boolean importSeparately){synchronized(LOCK){try{
    JSONObject d=v103(),selected=null;JSONArray rows=pendingImports(),keep=new JSONArray();
    for(int i=0;i<rows.length();i++){var row=rows.getJSONObject(i);if(row.getString("id").equals(id))selected=row;else keep.put(row);}
    if(selected==null)throw new IllegalStateException("This import review is no longer available");
    d.put("possibleImports",keep);
    if(importSeparately){if(completed(id))throw new IllegalStateException("This activity was already saved");commitImport(d,selected,selected.getBoolean("walk"),selected.getJSONObject("origin"));}
    else{JSONObject ignored=d.optJSONObject("ignoredImports");if(ignored==null)ignored=new JSONObject();ignored.put(id,true);d.put("ignoredImports",ignored);v103(d);}
  }catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  private void commitImport(JSONObject d,JSONObject row,boolean walk,JSONObject origin)throws Exception{
    JSONObject origins=d.optJSONObject("importOrigins");if(origins==null)origins=new JSONObject();origins.put(row.getString("id"),origin);d.put("importOrigins",origins);
    var edit=new PreferenceEdit(preferences);
    if(walk){JSONArray rows=WalkData.outdoor(d);rows.put(row);d.put("walks",rows);}
    else{JSONArray rows=new JSONArray(preferences.getString("runs","[]"));rows.put(row);validatePreferences(new JSONObject().put("runs",rows.toString()));edit.putString("runs",rows.toString());}
    V103Data.validate(d);edit.putString("v103",d.toString());commit(edit);
  }
  private void captureGpsOrigin(JSONObject d,String id)throws Exception{
    if(checkpoint().isEmpty())return;JSONObject cp=new JSONObject(checkpoint());if(!id.equals(cp.optString("id"))||cp.optLong("startedAtWall")<=0)return;
    JSONObject origins=d.optJSONObject("importOrigins");if(origins==null)origins=new JSONObject();long started=cp.getLong("startedAtWall"),ended=cp.optLong("endedAtWall",started);origins.put(id,origin("OpenRun GPS",id,ended>=started?started:0,ended>=started?ended:0));d.put("importOrigins",origins);
  }

  void add(Run r){add(r,null);}
  /** Validate the same recording the user reviewed, then retire it in the history edit. */
  void finishRecording(Run run, JSONObject review, String reviewedDraft) {
    synchronized (LOCK) {
      try {
        JSONObject active = new JSONObject(checkpoint());
        JSONObject expected = new JSONObject(reviewedDraft);
        // Paused sessions still emit a heartbeat, but resuming changes the pause epoch.
        active.remove("heartbeatWall");
        expected.remove("heartbeatWall");
        if (!expected.toString().equals(active.toString())
            || !run.sessionId().equals(active.getString("id"))
            || (!run.routeFile().isEmpty() && !active.getString("route").equals(run.routeFile())))
          throw new IllegalStateException("Recording changed. Reopen the review.");
      } catch (JSONException invalid) {
        throw new IllegalStateException("Recording unavailable. Reopen the review.", invalid);
      }
      if (run.sessionId().startsWith("walk:")) addWalk(run, review, true);
      else add(run, review, true);
    }
  }

  void add(Run r,JSONObject review) { add(r, review, false); }
  private void add(Run r,JSONObject review,boolean finish) { synchronized(LOCK) {
    if (!Double.isFinite(r.km())
        || r.km() < 0 || r.km() == 0 && !"Completed shorter version".equals(r.workoutType())
        || r.km() > 250
        || r.seconds() < 1
        || r.seconds() > 180000
        || r.rpe() < 1
        || r.rpe() > 10
        || r.fatigue() < 1
        || r.fatigue() > 5)
      throw new IllegalArgumentException("Check distance, duration and feedback.");
    LocalDate.parse(r.date());
    List<Run> list = runs();
    if (completed(r.sessionId()))
      throw new IllegalArgumentException("This activity has already been saved.");
    list.add(r);
    writeRuns(list,r.sessionId(),review,r.pain(),finish);
   }}

  void delete(String id) { synchronized(LOCK) {
    List<Run> list = runs();
    list.removeIf(r -> r.sessionId().equals(id));
    writeRuns(list);
   }}

  private void writeRuns(List<Run> runs){writeRuns(runs,"",null,false,false);}
  private void writeRuns(List<Run> runs,String id,JSONObject review,boolean pain,boolean finish) {
    JSONArray a = new JSONArray();
    try {
      for (Run r : runs)
        a.put(
            new JSONObject()
                .put("id", r.sessionId())
                .put("date", r.date())
                .put("km", r.km())
                .put("distanceKnown", r.km()>0)
                .put("minutes", r.minutes())
                .put("rpe", r.rpe())
                .put("fatigue", r.fatigue())
                .put("pain", r.pain())
                .put("source", r.source())
                .put("route", r.routeFile())
                .put("hr", r.avgHr())
                .put("seconds", r.seconds())
                .put("workoutType", r.workoutType())
                .put("qualityKm", r.qualityKm())
                .put("qualitySeconds", r.qualitySeconds())
                .put("targetPace", r.targetPace())
                .put("benchmark", r.benchmark()));
    } catch (JSONException e) {
      throw new IllegalStateException(e);
    }
    try{JSONObject d=v103();if(finish)captureGpsOrigin(d,id);attachCoachReview(d,id,review);V103Data.validate(d);var edit=new PreferenceEdit(preferences).putString("runs",a.toString()).putString("v103",d.toString());if(finish)edit.remove("active");if(pain)edit.putBoolean("rest",true).putString("adaptReason","Pain reported after running. Review recovery before resuming training.");commit(edit);}catch(Exception e){throw new IllegalStateException("Activity could not be saved",e);}
  }

  void adapt(AdaptiveCoach.Advice advice) { synchronized(LOCK) {
    if (resting() && !advice.rest()) return;
    commit(adaptationEdit(advice),advice.rest()?"Recovery hold":"Training adaptation",advice.reason(),runningEvidence());
  }}
  private PreferenceEdit adaptationEdit(AdaptiveCoach.Advice advice) {
    if(!Double.isFinite(advice.factor())||advice.factor()<0||advice.factor()>1)throw new IllegalArgumentException("Invalid workload adjustment");
    if(!advice.rest()&&(!checkpoint().isEmpty()||indoorPending()))throw new IllegalStateException("Finish or recover the pending recording first.");
    PreferenceEdit edit=new PreferenceEdit(preferences).putBoolean("rest",advice.rest()).putString("adaptReason",advice.reason());
    // A hold pauses recording; it does not turn scheduled distances into zero-km workouts.
    if(!advice.rest())edit.putFloat("adaptFactor",(float)advice.factor()).putString("adaptFrom",LocalDate.now().plusDays(1).toString());
    PlanChanges.protectHistory(edit);
    return edit;
  }
  String previewAdaptation(String fingerprint,AdaptiveCoach.Advice advice){synchronized(LOCK){requirePreview(fingerprint);return PlanChanges.describe(adaptationEdit(advice));}}

  boolean resting() {
    return preferences.getBoolean("rest", false);
  }

  String adaptation() {
    return preferences.getString("adaptReason", "No adjustments applied.");
  }

  void resumeTraining(String fingerprint){synchronized(LOCK){requirePreview(fingerprint);if(!resting())throw new IllegalStateException("There is no training hold to review.");resumeTraining();}}
  void resumeTraining() { synchronized(LOCK) {
    commit(
        new PreferenceEdit(preferences)
            .putBoolean("rest", false)
            .putFloat("adaptFactor", .8f)
            .putString("adaptFrom", LocalDate.now().plusDays(1).toString())
            .putString(
                "adaptReason",
                "Training resumed at 80% of base distance for the next seven days."),"Recovery review","You explicitly reviewed recovery and resumed training.","User-confirmed recovery review; 80% workload for the next seven days.");
   }}

  double factor(LocalDate date) {
    String from = preferences.getString("adaptFrom", "");
    if (from.isEmpty()) return 1;
    LocalDate start = LocalDate.parse(from);
    return !date.isBefore(start) && date.isBefore(start.plusDays(7))
        ? preferences.getFloat("adaptFactor", 1)
        : 1;
  }

  void coachSettings(VoiceGuidance.Settings value){synchronized(LOCK){try{JSONObject d=v103(),c=CoachingMemory.data(this);c.put("version",1).put("settings",CoachingMemory.settingsJson(value));d.put("coaching",c);v103(d);}catch(JSONException e){throw new IllegalArgumentException(e);}}}
  void coachCheckin(int fatigue,boolean pain){synchronized(LOCK){if(fatigue<1||fatigue>5)throw new IllegalArgumentException("Choose fatigue 1–5");try{JSONObject d=v103(),c=CoachingMemory.data(this);c.put("version",1).put("checkin",new JSONObject().put("date",LocalDate.now().toString()).put("fatigue",fatigue));d.put("coaching",c);V103Data.validate(d);var edit=new PreferenceEdit(preferences).putString("v103",d.toString());if(pain)edit.putBoolean("rest",true).putString("adaptReason","Pain reported in coach check-in. Review recovery before resuming training.");commit(edit);}catch(Exception e){throw new IllegalArgumentException(e.getMessage(),e);}}}
  private void coachIdle(){if(resting()||!checkpoint().isEmpty()||indoorPending())throw new IllegalStateException("Review the recovery hold or finish the pending recording first");}
  void changeCoachStage(String expected,int next){synchronized(LOCK){coachIdle();if(!expected.equals(CoachingMemory.fingerprint(this)))throw new IllegalStateException("Your training or feedback changed. Review a new preview.");String reason=CoachingMemory.progressionReason(this,next);try{JSONObject d=v103(),c=CoachingMemory.data(this);int before=CoachingMemory.stage(this);c.put("version",1).put("stage",next);appendCoachChange(c,"APPLY",before,next,reason,CoachingMemory.fingerprint(this,c));d.put("coaching",c);v103(d);}catch(JSONException e){throw new IllegalArgumentException(e);}}}
  JSONObject latestCoachChange(){JSONArray a=CoachingMemory.data(this).optJSONArray("changes");return a==null||a.length()==0?null:a.optJSONObject(a.length()-1);}
  void undoCoachStage(String expected){synchronized(LOCK){coachIdle();JSONObject last=latestCoachChange();if(last==null||!last.optString("kind").equals("APPLY")||!expected.equals(last.optString("id"))||!last.optString("afterHash").equals(CoachingMemory.fingerprint(this)))throw new IllegalStateException("This change cannot be undone because newer training, feedback or settings must be preserved.");try{JSONObject d=v103(),c=CoachingMemory.data(this);int before=CoachingMemory.stage(this),after=last.getInt("before");c.put("stage",after);appendCoachChange(c,"UNDO",before,after,"You reviewed and undid change "+expected+". Completed activities and recovery holds are preserved.",CoachingMemory.fingerprint(this,c));d.put("coaching",c);v103(d);}catch(JSONException e){throw new IllegalArgumentException(e);}}}
  private static void appendCoachChange(JSONObject c,String kind,int before,int after,String reason,String hash)throws JSONException{JSONArray a=c.optJSONArray("changes");if(a==null)a=new JSONArray();a.put(new JSONObject().put("id",UUID.randomUUID().toString()).put("kind",kind).put("at",System.currentTimeMillis()).put("before",before).put("after",after).put("reason",reason).put("afterHash",hash));c.put("changes",a);}
  private void attachCoachReview(JSONObject d,String id,JSONObject review)throws JSONException{if(review==null)return;JSONObject c=d.optJSONObject("coaching");if(c==null)c=new JSONObject().put("version",1);JSONObject rows=c.optJSONObject("reviews");if(rows==null)rows=new JSONObject();rows.put(id,review);c.put("reviews",rows);d.put("coaching",c);}
  JSONObject recordingReview(String id,Boolean manageable,Boolean helpful){try{JSONObject cp=checkpoint().isEmpty()?new JSONObject():new JSONObject(checkpoint());boolean match=id.equals(cp.optString("id"));JSONObject r=new JSONObject().put("stage",match?cp.optInt("coachStage",-1):-1).put("complete",match&&cp.optBoolean("workoutComplete"));if(match&&cp.optInt("paceSegments")>=2)for(String k:List.of("paceSegments","firstPace","lastPace","variation"))r.put(k,cp.get(k));if(manageable!=null)r.put("manageable",manageable);if(helpful!=null)r.put("helpful",helpful);return r;}catch(JSONException e){throw new IllegalStateException(e);}}
  void reviewRun(String id,String expected,int effort,int fatigue,boolean pain,Boolean manageable,Boolean helpful){synchronized(LOCK){if(effort<1||effort>10||fatigue<1||fatigue>5)throw new IllegalArgumentException("Choose effort 1–10 and fatigue 1–5");List<Run> rows=runs();Run old=rows.stream().filter(r->r.sessionId().equals(id)).findFirst().orElseThrow(()->new IllegalStateException("Activity is no longer available"));if(!CoachingMemory.hash(old.toString()).equals(expected))throw new IllegalStateException("This activity changed. Reopen its reflection.");try{JSONObject all=CoachingMemory.data(this).optJSONObject("reviews"),prior=all==null?null:all.optJSONObject(id),review=prior==null?new JSONObject().put("stage",-1).put("complete",false):new JSONObject(prior.toString());if(manageable==null)review.remove("manageable");else review.put("manageable",manageable);if(helpful==null)review.remove("helpful");else review.put("helpful",helpful);rows.set(rows.indexOf(old),new Run(old.sessionId(),old.date(),old.km(),old.minutes(),effort,fatigue,pain,old.source(),old.routeFile(),old.avgHr(),old.seconds(),old.workoutType(),old.qualityKm(),old.qualitySeconds(),old.targetPace(),old.benchmark()));writeRuns(rows,id,review,pain,false);}catch(JSONException e){throw new IllegalArgumentException(e);}}}

  boolean audio() {
    return preferences.getBoolean("audio", true);
  }

  void audio(boolean on) {
    commit(new PreferenceEdit(preferences).putBoolean("audio", on));
  }

  void checkpoint(String json) { synchronized(LOCK) {
    commit(new PreferenceEdit(preferences).putString("active", json));
   }}

  String checkpoint() { synchronized(LOCK) {
    return preferences.getString("active", "");
   }}

  void clearCheckpoint() {
    commit(new PreferenceEdit(preferences).remove("active"));
  }

  /** Clears a pending recorder state even when an interrupted write left malformed JSON behind. */
  String discardCheckpoint() {
    synchronized (LOCK) { return discardCheckpoint(checkpoint()); }
  }

  String discardCheckpoint(String reviewed) {
    synchronized (LOCK) {
      if (!checkpoint().equals(reviewed)) return "";
      String route = "";
      try {
        String candidate = new JSONObject(reviewed).optString("route", "");
        if (candidate.matches("route-[a-zA-Z0-9-]+[.]jsonl") && !routeReferenced(candidate))
          route = candidate;
      } catch (JSONException ignored) {
        // Retire an unreadable draft but never infer ownership of its file.
      }
      clearCheckpoint();
      return route;
    }
  }

  private void purgeExpiredRoute(Context context, String key, String kind, boolean replace) {
    synchronized (LOCK) {
      try {
        JSONObject data = v103();
        JSONObject undo = data.optJSONObject(key);
        if (undo == null || (!replace && undo.getLong("expires") >= System.currentTimeMillis())) return;
        String route = undo.getJSONObject(kind).optString("route");
        data.remove(key);
        v103(data);
        if (route.matches("route-[a-zA-Z0-9-]+[.]jsonl") && !routeReferenced(route)
            && (checkpoint().isEmpty() || !containsRoute(new JSONObject(checkpoint()), route)))
          context.deleteFile(route);
      } catch (Exception ignored) {
        // Preserve files when the commit or reference check is uncertain.
      }
    }
  }

  private boolean routeReferenced(String route) throws JSONException {
    // Include undo rows, pending imports, walks and archived rides. Fail closed on bad JSON.
    return containsRoute(new JSONArray(preferences.getString("runs", "[]")), route)
        || containsRoute(new JSONObject(preferences.getString("v103", "{}")), route)
        || containsRoute(new JSONObject(preferences.getString("cycling", "{}")), route);
  }

  private static boolean containsRoute(Object value, String route) throws JSONException {
    if (value instanceof JSONObject object) {
      for (Iterator<String> keys = object.keys(); keys.hasNext(); )
        if (containsRoute(object.get(keys.next()), route)) return true;
    } else if (value instanceof JSONArray array) {
      for (int i = 0; i < array.length(); i++)
        if (containsRoute(array.get(i), route)) return true;
    }
    return route.equals(value);
  }

  PaceProfile profile() {
    return new PaceProfile(
        Math.round(preferences.getFloat("profileDistance", 5) * 10.0) / 10.0,
        preferences.getLong("profileSeconds", 0),
        preferences.getBoolean("speedWork", false));
  }

  void profile(PaceProfile p) {
    commit(
        new PreferenceEdit(preferences)
            .putFloat("profileDistance", (float) p.distanceKm())
            .putLong("profileSeconds", p.seconds())
            .putBoolean("speedWork", p.speedWork()));
  }

  boolean paceAlerts() {
    return preferences.getBoolean("paceAlerts", true);
  }

  void paceAlerts(boolean value) {
    commit(new PreferenceEdit(preferences).putBoolean("paceAlerts", value));
  }

  boolean skipped(String id) {
    return object("skips").optBoolean(id, false);
  }

  private void requireFreeDate(String id, LocalDate date) {
    for (var s : plannedSessions())
      if (!(planId() + ":" + s.id()).equals(id)
          && !skipped(planId() + ":" + s.id())
          && s.date().equals(date))
        throw new IllegalArgumentException("Another workout is already scheduled that day.");
  }

  void skip(String id, boolean skip) { synchronized(LOCK) {
    if (!skip && skipped(id)) {
      var target = plannedSessions().stream().filter(s -> (planId() + ":" + s.id()).equals(id))
          .findFirst().orElseThrow(() -> new IllegalArgumentException("Workout is no longer in this plan."));
      requireFreeDate(id, target.date());
    }
    JSONObject values = object("skips");
    try {
      values.put(id, skip);
    } catch (JSONException e) {
      throw new IllegalStateException(e);
    }
    commit(new PreferenceEdit(preferences).putString("skips", values.toString()));
   }}

  private JSONObject object(String key) {
    try {
      return new JSONObject(preferences.getString(key, "{}"));
    } catch (JSONException e) {
      throw new IllegalStateException("Saved schedule cannot be read.", e);
    }
  }

  int goalPace(JSONObject settings){return options().optInt("goalPace",settings.optInt("goalPace",0));}
  JSONObject options(){ synchronized(LOCK) {return object("options"); }}
  void options(JSONObject value){ synchronized(LOCK) {
    validateOptions(value);
    var editor = new PreferenceEdit(preferences).putString("options", value.toString());
    JSONObject previous = options();
    boolean changed = !value.optString("mode").equals(previous.optString("mode"))
        || !value.optString("weekdays").equals(previous.optString("weekdays"))
        || value.optInt("longDay") != previous.optInt("longDay");
    if (changed && value.has("weekdays") && config() != null) {
      applyTrainingSchedule(editor, value, config().weeklyKm());
    }
    commit(editor);
  }}

  record TrainingScheduleReview(String fingerprint, PlanPreferences settings, double weeklyKm,
      LocalDate weekStart, List<PlanEngine.Session> workouts) {}

  PlanPreferences trainingPreferences() { synchronized (LOCK) {
    var current = config();
    if (current == null) throw new IllegalStateException("Create a plan first.");
    var options = options();
    if (options.has("weekdays")) return readTrainingPreferences(options);
    var days = EnumSet.noneOf(DayOfWeek.class);
    DayOfWeek longDay = null;
    for (var session : new PlanEngine().generate(current, profile())) {
      if (!session.date().isBefore(current.start().plusWeeks(1))) break;
      longDay = session.date().getDayOfWeek();
      days.add(longDay);
    }
    return new PlanPreferences("Race preparation", days, longDay);
  }}

  TrainingScheduleReview reviewTrainingSchedule(String fingerprint, PlanPreferences settings,
      double weeklyKm) { synchronized (LOCK) {
    requirePreview(fingerprint);
    if (settings.equals(trainingPreferences()) && Double.isFinite(weeklyKm)
        && (float) weeklyKm == (float) config().weeklyKm())
      throw new IllegalArgumentException("Change a training setting to review your schedule.");
    var value = trainingOptions(settings);
    var edit = new PreferenceEdit(preferences).putString("options", value.toString());
    int week = applyTrainingSchedule(edit, value, weeklyKm);
    LocalDate start = config().start().plusWeeks(week);
    var workouts = new RunStore(PreferenceEdit.view(edit.after)).plannedSessions().stream()
        .filter(session -> scheduleWeek(session.id()) == week).collect(java.util.stream.Collectors.toList());
    return new TrainingScheduleReview(fingerprint, settings, weeklyKm, start, List.copyOf(workouts));
  }}

  void saveTrainingSchedule(TrainingScheduleReview review) { synchronized (LOCK) {
    requirePreview(review.fingerprint());
    var value = trainingOptions(review.settings());
    var edit = new PreferenceEdit(preferences).putString("options", value.toString());
    applyTrainingSchedule(edit, value, review.weeklyKm());
    commit(edit, "Training schedule", "Updated upcoming training weeks",
        "Reviewed training days, programme and starting weekly distance.");
  }}

  private JSONObject trainingOptions(PlanPreferences settings) {
    JSONObject value = options();
    try {
      JSONArray days = new JSONArray();
      settings.weekdays().stream().sorted().forEach(day -> days.put(day.getValue()));
      value.put("weekdays", days).put("longDay", settings.longDay().getValue())
          .put("mode", settings.mode());
    } catch (JSONException e) { throw new IllegalStateException(e); }
    return value;
  }

  private int applyTrainingSchedule(PreferenceEdit edit, JSONObject value, double weeklyKm) {
    if (!checkpoint().isEmpty() || indoorPending())
      throw new IllegalStateException("Finish or recover the pending session first.");
    var current = config();
    var next = new PlanEngine.Config(current.weeks(), value.optJSONArray("weekdays").length(),
        weeklyKm, current.goalKm(), current.start());
    var today = LocalDate.now();
    var frozen = new HashSet<Integer>();
    var moves = object("moves");
    var overrides = v103().optJSONObject("overrides");
    String prefix = planId() + ":";
    for (var session : plannedSessions()) {
      int week = scheduleWeek(session.id());
      String key = prefix + session.id();
      if (!current.start().plusWeeks(week).isAfter(today) || !session.date().isAfter(today)
          || moves.has(key) || skipped(key) || completed(key)
          || (overrides != null && overrides.has(key))) frozen.add(week);
    }
    // A moved workout also occupies its destination week.
    for (var key : V1State.keys(moves)) {
      if (!key.startsWith(prefix)) continue;
      var movedDate = LocalDate.parse(moves.optString(key));
      long offset = java.time.temporal.ChronoUnit.DAYS.between(current.start(), movedDate);
      if (offset >= 0 && offset < current.weeks() * 7L) frozen.add((int) (offset / 7));
    }
    int first = 0;
    while (first < current.weeks() && frozen.contains(first)) first++;
    if (first == current.weeks())
      throw new IllegalStateException("There are no full training weeks available to edit.");

    var schedule = new ArrayList<PlanEngine.Session>();
    for (var session : generated(current))
      if (frozen.contains(scheduleWeek(session.id()))) schedule.add(session);
    var race = v103().optJSONObject("race");
    LocalDate raceDate = race != null && race.optString("planId").equals(planId())
        ? LocalDate.parse(race.optString("date")) : null;
    for (var session : preferred(next, value)) {
      if (frozen.contains(scheduleWeek(session.id()))) continue;
      schedule.add(raceDate == null ? session : PlanEngine.raceWeek(session, raceDate, next.goalKm()));
    }
    edit.putInt("days", next.days()).putFloat("volume", (float) next.weeklyKm())
        .putString("schedule", serializeSchedule(schedule).toString());
    Set<LocalDate> occupied = new HashSet<>();
    var candidate = new RunStore(PreferenceEdit.view(edit.after));
    for (var session : candidate.plannedSessions()) {
      String key = prefix + session.id();
      if (!session.date().isBefore(today) && !skipped(key) && !completed(key)
          && !occupied.add(session.date()))
        throw new IllegalArgumentException("Two workouts would land on " + session.date()
            + ". Move one in Calendar before editing the schedule.");
    }
    return first;
  }

  private static int scheduleWeek(String id) {
    return Integer.parseInt(id.substring(0, id.indexOf('-')));
  }

  private static JSONArray serializeSchedule(List<PlanEngine.Session> sessions){JSONArray out=new JSONArray();try{for(var s:sessions)out.put(new JSONObject().put("id",s.id()).put("date",s.date()).put("title",s.title()).put("km",s.km()).put("instructions",s.instructions()));}catch(JSONException e){throw new IllegalArgumentException(e);}return out;}

  private static void validateOptions(JSONObject value){
    if(value.length()>12)throw new IllegalArgumentException("Too many preference fields");
    for(Iterator<String> keys=value.keys();keys.hasNext();){String key=keys.next();if(!Set.of("mode","weekdays","longDay","strengthLevel","strengthMinutes","equipment","units","goalPace").contains(key))throw new IllegalArgumentException("Unknown preference");}
    if(value.has("goalPace")&&(!(value.opt("goalPace") instanceof Number)||value.optDouble("goalPace")!=Math.rint(value.optDouble("goalPace"))||value.optInt("goalPace")<180||value.optInt("goalPace")>1800))throw new IllegalArgumentException("Goal pace must be 3:00–30:00 min/km.");
    String mode=value.optString("mode","Race preparation");if(!PlanPreferences.MODES.contains(mode))throw new IllegalArgumentException("Unknown programme");
    if(value.has("weekdays")){var days=value.optJSONArray("weekdays");if(days==null||days.length()<1||days.length()>7)throw new IllegalArgumentException("Choose 1–7 weekdays");Set<Integer> unique=new HashSet<>();for(int i=0;i<days.length();i++){int day=days.optInt(i,0);if(day<1||day>7||!unique.add(day))throw new IllegalArgumentException("Invalid weekday");}if(!unique.contains(value.optInt("longDay",0)))throw new IllegalArgumentException("Choose a long-run day from your training days");}
    if(value.optInt("strengthLevel",1)<1||value.optInt("strengthLevel",1)>3||!Set.of(10,20,30).contains(value.optInt("strengthMinutes",20))||!Set.of("bodyweight","dumbbells").contains(value.optString("equipment","bodyweight"))||!Set.of("km","mi").contains(value.optString("units","km")))throw new IllegalArgumentException("Invalid training preferences");
  }
  private List<PlanEngine.Session> preferred(PlanEngine.Config c,JSONObject o){
    return o.has("weekdays") ? readTrainingPreferences(o).generate(c, profile())
        : new PlanEngine().generate(c, profile());
  }

  private static PlanPreferences readTrainingPreferences(JSONObject options) {
    var days = options.optJSONArray("weekdays");
    var selected = EnumSet.noneOf(DayOfWeek.class);
    for (int i = 0; i < days.length(); i++) selected.add(DayOfWeek.of(days.optInt(i)));
    return new PlanPreferences(options.optString("mode", "Race preparation"), selected,
        DayOfWeek.of(options.optInt("longDay")));
  }

  private List<PlanEngine.Session> generated(PlanEngine.Config c){
    String saved=preferences.getString("schedule","");if(saved.isEmpty())return new PlanEngine().generate(c,profile());
    try{JSONArray rows=new JSONArray(saved);List<PlanEngine.Session> out=new ArrayList<>();for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);out.add(new PlanEngine.Session(row.getString("id"),LocalDate.parse(row.getString("date")),row.getString("title"),row.getDouble("km"),row.getString("instructions")));}return out;}catch(Exception e){throw new IllegalStateException("Saved training schedule could not be read",e);}
  }

  record WeekEntry(PlanEngine.Session session,LocalDate original,String status,Run activity) {}

  List<WeekEntry> weekEntries(LocalDate monday, LocalDate today) {
    synchronized(LOCK){
      if(config()==null)return List.of();
      Map<String,LocalDate> originals=new HashMap<>();
      for(var session:generated(config()))originals.put(session.id(),session.date());
      Map<String,Run> recorded=new HashMap<>();
      JSONObject matches=v103().optJSONObject("matches");
      for(var run:runs()){
        recorded.put(run.sessionId(),run);
        if(matches!=null && matches.has(run.sessionId()))recorded.put(matches.optString(run.sessionId()),run);
      }
      List<WeekEntry> entries=new ArrayList<>();
      for(var session:plannedSessions()){
        LocalDate original=originals.get(session.id());
        if(original.isBefore(monday)||!original.isBefore(monday.plusWeeks(1)))continue;
        String id=planId()+":"+session.id();
        Run actual=recorded.get(id);
        boolean shorter=actual!=null && actual.sessionId().equals(id) && "Completed shorter version".equals(actual.workoutType());
        String status=shorter?"Completed shorter version":actual!=null?"Completed":skipped(id)?"Skipped":
            session.date().isBefore(today)?"Not yet resolved":"Scheduled";
        entries.add(new WeekEntry(session,original,status,actual));
      }
      return entries;
    }
  }

  void skipReviewed(String fingerprint,String id){
    synchronized(LOCK){
      requirePreview(fingerprint);
      if(completed(id)||skipped(id)||resting()||planPaused()||!checkpoint().isEmpty()||indoorPending())
        throw new IllegalStateException("Review the current plan before changing this workout.");
      skip(id,true);
    }
  }

  List<PlanEngine.Session> plannedSessions() {
    PlanEngine.Config c = config();
    if (c == null) return List.of();
    List<PlanEngine.Session> out = new ArrayList<>();
    JSONObject moves = object("moves");
    for (var s : generated(c)) {
      if((!profile().speedWork()||profile().seconds()==0)&&(s.title().equals("Intervals")||s.title().equals("Tempo run")))s=new PlanEngine.Session(s.id(),s.date(),"Easy run",s.km(),"Keep this run conversational; speed work is disabled in your pace profile.");
      LocalDate date =
          LocalDate.parse(moves.optString(planId() + ":" + s.id(), s.date().toString()));
      for(Run saved:runs())if(saved.sessionId().equals(planId()+":"+s.id()))date=LocalDate.parse(saved.date());
      double factor = factor(date);
      out.add(
          new PlanEngine.Session(
              s.id(),
              date,
              factor < 1 ? "Easy recovery run" : s.title(),
              Math.round(s.km() * factor * 10) / 10.0,
              factor < 1
                  ? "Keep this adjusted run easy. Walk breaks are welcome."
                  : s.instructions()));
    }
    JSONObject overrides=v103().optJSONObject("overrides");if(overrides!=null)for(int i=0;i<out.size();i++){var session=out.get(i);JSONObject o=overrides.optJSONObject(planId()+":"+session.id());if(o!=null){double ratio=completed(planId()+":"+session.id())?1:Math.min(1,factor(session.date())/o.optDouble("factor",1));out.set(i,new PlanEngine.Session(session.id(),session.date(),ratio<1?"Easy recovery run":o.optString("title",session.title()),ratio<1||!o.optBoolean("precise",false)?Math.max(.1,Math.floor(o.optDouble("km",session.km())*ratio*10+.00001)/10):o.optDouble("km",session.km()),ratio<1?"Reviewed weekly change. Keep effort controlled; no catch-up mileage.":o.optString("instructions","Reviewed weekly change. Keep effort controlled; no catch-up mileage.")));}}
    JSONObject race=v103().optJSONObject("race");
    if(race!=null&&race.optString("planId").equals(planId())){
      LocalDate target=LocalDate.parse(race.optString("date"));
      for(int i=0;i<out.size();i++){var session=out.get(i);long remaining=java.time.temporal.ChronoUnit.DAYS.between(session.date(),target);if(remaining>0&&remaining<=7&&!completed(planId()+":"+session.id())){double cap=remaining<=2?1.5:c.goalKm()<=10?2:4;if(session.km()>cap||ScheduleProposer.demanding(session.title()))out.set(i,new PlanEngine.Session(session.id(),session.date(),remaining<=2?"Optional easy shakeout":"Easy race-week run",Math.min(session.km(),cap),"Keep this race-week session conversational. Rest is welcome; no catch-up or hard effort."));}}
    }
    JSONObject protectedTargets=object("protectedTargets");
    for(int i=0;i<out.size();i++){var s=out.get(i);JSONObject saved=protectedTargets.optJSONObject(planId()+":"+s.id());if(saved!=null)out.set(i,new PlanEngine.Session(s.id(),LocalDate.parse(saved.optString("date")),saved.optString("title"),saved.optDouble("km"),saved.optString("instructions")));}
    out.sort(Comparator.comparing(PlanEngine.Session::date));
    return out;
  }

  void move(String id,LocalDate date){synchronized(LOCK){commit(moveEdit(id,date),"Rescheduled workout","You chose a new workout date.","User-selected date; distance and date consequences reviewed before applying.");}}
  String previewMove(String fingerprint,String id,LocalDate date){synchronized(LOCK){requirePreview(fingerprint);return PlanChanges.describe(moveEdit(id,date));}}
  private PreferenceEdit moveEdit(String id,LocalDate date) {
    if(!checkpoint().isEmpty()||indoorPending())throw new IllegalStateException("Finish or recover the pending recording first.");
    var original=plannedSessions().stream().filter(s->(planId()+":"+s.id()).equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Workout is no longer in this plan."));
    if(original.date().isBefore(LocalDate.now()) && (resting()||planPaused()||skipped(id)))throw new IllegalArgumentException("Review your plan before moving this workout.");
    if (date.isBefore(LocalDate.now())
        || date.isBefore(config().start())
        || !date.isBefore(config().start().plusWeeks(config().weeks())))
      throw new IllegalArgumentException("Choose a future date within your plan.");
    if (completed(id))
      throw new IllegalArgumentException("Completed workouts cannot be rescheduled.");
    requireFreeDate(id, date);
    JSONObject moves = object("moves");
    try {
      moves.put(id, date.toString());
    } catch (JSONException e) {
      throw new IllegalStateException(e);
    }
    PreferenceEdit edit=new PreferenceEdit(preferences).putString("moves",moves.toString());
    JSONObject targets=object("protectedTargets");
    // Release the old protected target before previewing a new date.
    if (targets.remove(id) != null) edit.putString("protectedTargets", targets.toString());
    return edit;
  }

  PaceInsights.Suggestion paceSuggestion() {
    if (resting() || factor(LocalDate.now()) < 1) return null;
    List<PaceInsights.Observation> observations = new ArrayList<>();
    List<Run> records = runs();
    LocalDate cutoff = LocalDate.now().minusDays(21);
    for (int i = records.size() - 1; i >= 0; i--) {
      var r = records.get(i);
      if (r.qualityKm() > .1
          && r.qualitySeconds() > 0
          && !LocalDate.parse(r.date()).isBefore(cutoff)
          && !LocalDate.parse(r.date()).isAfter(LocalDate.now()))
        observations.add(
            new PaceInsights.Observation(
                r.qualitySeconds() / r.qualityKm(),
                r.targetPace(),
                r.rpe(),
                r.fatigue(),
                r.pain(),
                r.benchmark()));
    }
    return new PaceInsights().suggest(profile().equivalent5k(), observations);
  }

  JSONArray strengthSessions() { synchronized(LOCK) {
    try { return new JSONArray(preferences.getString("strength", "[]")); }
    catch (JSONException e) { throw new IllegalStateException("Cannot read strength history", e); }
  }}

  void completeStrength(String routine) { synchronized(LOCK) {
    StrengthPlan.find(routine);
    try {
      JSONArray sessions = strengthSessions();
      if (sessions.length() >= 10000) throw new IllegalStateException("Export and archive strength history first");
      sessions.put(new JSONObject().put("id", UUID.randomUUID().toString())
          .put("date", LocalDate.now().toString()).put("routine", routine));
      commit(new PreferenceEdit(preferences).putString("strength", sessions.toString()));
    } catch (JSONException e) { throw new IllegalArgumentException(e); }
   }}

  JSONObject backupPreferences() { synchronized(LOCK) {
    JSONObject out = new JSONObject(preferences.getAll());
    out.remove("active");
    if(out.has("cycling"))try{JSONObject d=new JSONObject(out.getString("cycling"));CyclingData.sanitise(d);out.put("cycling",d.toString());}catch(Exception e){throw new IllegalStateException(e);}
    if(out.has("v103"))try{JSONObject d=new JSONObject(out.getString("v103"));V103Data.sanitiseBackup(d);out.put("v103",d.toString());}catch(Exception e){throw new IllegalStateException(e);}
    if(out.has("v1"))try{JSONObject local=new JSONObject(out.getString("v1"));local.remove("events");local.put("metrics",false);out.put("v1",local.toString());}catch(Exception e){throw new IllegalStateException("V1 preferences cannot be backed up",e);}
    return out;
   }}

  static final Set<String> FLOAT_KEYS = Set.of("volume", "goal", "adaptFactor", "profileDistance");
  static final Set<String> INT_KEYS = Set.of("focusVersion", "weeks", "days");
  static final Set<String> LONG_KEYS = Set.of("profileSeconds");
  static final Set<String> BOOL_KEYS = Set.of("rest", "audio", "speedWork", "paceAlerts", "planPaused");
  static final Set<String> STRING_KEYS =
      Set.of("start", "planId", "runs", "adaptFrom", "adaptReason", "moves", "skips", "strength", "options", "schedule", "v1", "v103", "cycling", "planChanges", "planRevision", "planEpoch", "protectedTargets", "aiReviewedRuns");

  static void validatePreferences(JSONObject data) throws Exception {
    if(data.has("protectedTargets"))PlanChanges.validateTargets(new JSONObject(data.getString("protectedTargets")));
    if(data.has("planChanges"))PlanChanges.validate(new JSONArray(data.getString("planChanges")));
    if(data.has("cycling"))CyclingData.validate(new JSONObject(data.getString("cycling")));
    if(data.has("focusVersion")&&(data.getInt("focusVersion")<0||data.getInt("focusVersion")>1))throw new IllegalArgumentException("Unsupported focus migration version");
    if(data.has("v103"))V103Data.validate(new JSONObject(data.getString("v103")));
    if(data.has("v1"))V1State.validate(new JSONObject(data.getString("v1")));
    try{if(data.has("options"))validateOptions(new JSONObject(data.getString("options")));}catch(JSONException e){throw new IllegalArgumentException("Invalid training preferences",e);}
    for (Iterator<String> keys = data.keys(); keys.hasNext(); ) {
      String k = keys.next();
      Object value = data.get(k);
      if (FLOAT_KEYS.contains(k) || INT_KEYS.contains(k) || LONG_KEYS.contains(k)) {
        if (!(value instanceof Number)
            || !Double.isFinite(((Number) value).doubleValue())
            || ((INT_KEYS.contains(k) || LONG_KEYS.contains(k))
                && ((Number) value).doubleValue() != Math.rint(((Number) value).doubleValue())))
          throw new IllegalArgumentException("Invalid numeric setting: " + k);
      } else if (BOOL_KEYS.contains(k)) {
        if (!(value instanceof Boolean)) throw new IllegalArgumentException("Invalid toggle: " + k);
      } else if (STRING_KEYS.contains(k)) {
        if (!(value instanceof String))
          throw new IllegalArgumentException("Invalid text setting: " + k);
      } else throw new IllegalArgumentException("Unknown backup setting: " + k);
    }
    if (data.has("start"))
      new PlanEngine.Config(
          data.getInt("weeks"),
          data.getInt("days"),
          data.getDouble("volume"),
          Math.round(data.getDouble("goal") * 10) / 10.0,
          LocalDate.parse(data.getString("start")));
    new PaceProfile(
        Math.round(data.optDouble("profileDistance", 5) * 10) / 10.0,
        data.optLong("profileSeconds", 0),
        data.optBoolean("speedWork", false));
    if (data.has("adaptFrom")) LocalDate.parse(data.getString("adaptFrom"));
    if (data.optDouble("adaptFactor", 1) < 0 || data.optDouble("adaptFactor", 1) > 1)
      throw new IllegalArgumentException("Invalid workload adjustment");
    JSONObject moves = new JSONObject(data.optString("moves", "{}"));
    for (Iterator<String> keys = moves.keys(); keys.hasNext(); )
      LocalDate.parse(moves.getString(keys.next()));
    new JSONObject(data.optString("skips", "{}"));
    JSONArray strength = new JSONArray(data.optString("strength", "[]"));
    if (strength.length() > 10000) throw new IllegalArgumentException("Too many strength sessions");
    Set<String> strengthIds = new HashSet<>();
    for (int i = 0; i < strength.length(); i++) {
      JSONObject row = strength.getJSONObject(i);
      if (row.getString("id").isEmpty() || !strengthIds.add(row.getString("id")))
        throw new IllegalArgumentException("Invalid strength session identity");
      LocalDate.parse(row.getString("date"));
      String routine = row.getString("routine");
      StrengthPlan.find(routine);
    }
    if (data.has("schedule")) {
      JSONArray schedule = new JSONArray(data.getString("schedule"));
      int weeks = data.getInt("weeks");
      LocalDate start = LocalDate.parse(data.getString("start"));
      int[] slots = new int[weeks];
      Set<LocalDate> dates = new HashSet<>();
      for (int i = 0; i < schedule.length(); i++) {
        JSONObject row = schedule.getJSONObject(i);
        String id = row.getString("id");
        if (!id.matches("[0-9]{1,2}-[0-6]")) throw new IllegalArgumentException("Invalid schedule identity");
        int week = scheduleWeek(id);
        int slot = id.charAt(id.length() - 1) - '0';
        if (week >= weeks || !id.equals(week + "-" + slot) || (slots[week] & (1 << slot)) != 0)
          throw new IllegalArgumentException("Invalid schedule identity");
        slots[week] |= 1 << slot;
        LocalDate date = LocalDate.parse(row.getString("date"));
        double km = row.getDouble("km");
        if (date.isBefore(start.plusWeeks(week)) || !date.isBefore(start.plusWeeks(week + 1))
            || !dates.add(date) || !Double.isFinite(km) || km <= 0 || km > 250
            || row.getString("title").length() > 100 || row.getString("instructions").length() > 5000)
          throw new IllegalArgumentException("Invalid saved workout");
      }
      // Older plans have the same count every week. Edits can preserve weeks with a different count.
      for (int mask : slots)
        if (mask == 0 || (mask & (mask + 1)) != 0)
          throw new IllegalArgumentException("Incomplete training schedule");
    }
    JSONArray rows = new JSONArray(data.optString("runs", "[]"));
    Set<String> ids = new HashSet<>();
    if (rows.length() > 10000) throw new IllegalArgumentException("Too many runs in backup");
    for (int i = 0; i < rows.length(); i++) {
      JSONObject r = rows.getJSONObject(i);
      LocalDate.parse(r.getString("date"));
      String id = r.getString("id");
      if (id.isEmpty()
          || !ids.add(id)
          || !Double.isFinite(r.getDouble("km"))
          || r.getDouble("km") < 0
          || (r.getDouble("km") == 0 && !((id.startsWith("health:") || "Completed shorter version".equals(r.optString("workoutType"))) && r.has("distanceKnown") && !r.getBoolean("distanceKnown")))
          || r.getDouble("km") > 250
          || r.getInt("minutes") < 1
          || r.getInt("minutes") > 3000
          || r.optLong("seconds", r.getInt("minutes") * 60L) < 1
          || r.optLong("seconds", 1) > 180000
          || r.optInt("rpe", 5) < 1
          || r.optInt("rpe", 5) > 10
          || r.optInt("fatigue", 2) < 1
          || r.optInt("fatigue", 2) > 5)
        throw new IllegalArgumentException("Invalid run in backup");
      if (!Double.isFinite(r.optDouble("qualityKm", 0))
          || r.optDouble("qualityKm", 0) < 0
          || r.optDouble("qualityKm", 0) > 250
          || r.optLong("qualitySeconds", 0) < 0
          || r.optLong("qualitySeconds", 0) > 180000
          || !Double.isFinite(r.optDouble("targetPace", 0))
          || r.optDouble("targetPace", 0) < 0
          || r.optDouble("targetPace", 0) > 3600)
        throw new IllegalArgumentException("Invalid pace metrics");
      String route = r.optString("route", "");
      if (!route.isEmpty() && !route.matches("route-[a-zA-Z0-9-]+\\.jsonl"))
        throw new IllegalArgumentException("Invalid route filename");
    }
  }

  void restorePreferences(JSONObject data) throws Exception { synchronized(LOCK) {
    validatePreferences(data);
    JSONObject old = new JSONObject(preferences.getAll());old.remove("active");
    try {
      JSONObject clean=new JSONObject(data.toString());
      if(clean.has("v1")){JSONObject local=new JSONObject(clean.getString("v1"));local.remove("events");local.put("metrics",false);clean.put("v1",local.toString());}
      if(clean.has("cycling")){JSONObject d=new JSONObject(clean.getString("cycling"));CyclingData.sanitise(d);clean.put("cycling",d.toString());}
      if(clean.has("v103")){JSONObject d=new JSONObject(clean.getString("v103"));V103Data.sanitiseBackup(d);clean.put("v103",d.toString());}
      writePreferences(clean);
    } catch (RuntimeException failure) {
      writePreferences(old);
      throw failure;
    }
   }}

  private void writePreferences(JSONObject data) {
    PreferenceEdit e = new PreferenceEdit(preferences).clear();
    try {
      for (Iterator<String> keys = data.keys(); keys.hasNext(); ) {
        String k = keys.next();
        if (FLOAT_KEYS.contains(k)) e.putFloat(k, (float) data.getDouble(k));
        else if (INT_KEYS.contains(k)) e.putInt(k, data.getInt(k));
        else if (LONG_KEYS.contains(k)) e.putLong(k, data.getLong(k));
        else if (BOOL_KEYS.contains(k)) e.putBoolean(k, data.getBoolean(k));
        else e.putString(k, data.getString(k));
      }
    } catch (JSONException error) {
      throw new IllegalArgumentException(error);
    }
    e.putString("planEpoch",UUID.randomUUID().toString());
    if (!e.commit()) throw new IllegalStateException("Could not restore. Please try again.");
  }

  double aiBaselineKm(String id){return generated(config()).stream().filter(s->s.id().equals(id)).findFirst().orElseThrow().km();}
  String aiHistoryToken(){synchronized(LOCK){return CoachingMemory.hash(planId()+preferences.getString("runs","[]")+CoachingMemory.data(this).optJSONObject("reviews"));}}
  boolean aiHistoryReviewed(){return aiHistoryToken().equals(preferences.getString("aiReviewedRuns",""));}
  void applyAiPlan(String fingerprint,List<PlanEngine.Session> replacements,String reason,String provider,String runToken){synchronized(LOCK){
    requirePreview(fingerprint);
    if(config()==null||resting()||!checkpoint().isEmpty()||indoorPending())throw new IllegalStateException("Finish your session and review any recovery hold before changing the plan.");
    if(!aiHistoryToken().equals(runToken))throw new IllegalStateException("Running history changed. Generate a fresh plan.");
    try{JSONObject data=v103(),overrides=data.optJSONObject("overrides");if(overrides==null)overrides=new JSONObject();
      Map<String,PlanEngine.Session> current=new HashMap<>();for(var session:plannedSessions())current.put(session.id(),session);
      Set<String> seen=new HashSet<>();
      for(var next:replacements){var old=current.get(next.id());String key=planId()+":"+next.id();
        if(old==null||!seen.add(key)||completed(key)||skipped(key)||old.date().isBefore(LocalDate.now())||!old.date().equals(next.date())||!old.title().equals(next.title())||!Double.isFinite(next.km())||next.km()<.1||next.km()>old.km()*1.04+.001||next.km()<old.km()*.5-.001||next.instructions().length()>2000)throw new IllegalArgumentException("AI proposal changes a protected workout or exceeds adjustment limits.");
        overrides.put(key,new JSONObject().put("date",next.date().toString()).put("km",next.km()).put("factor",factor(next.date())).put("title",next.title()).put("instructions",next.instructions()).put("precise",true));
      }
      data.put("overrides",overrides);V103Data.validate(data);
      commit(new PreferenceEdit(preferences).putString("v103",data.toString()).putString("aiReviewedRuns",runToken),"AI Coach update",reason,"Provider: "+provider+". Explicit AI consent; "+runningEvidence());
    }catch(Exception e){throw new IllegalStateException("AI plan could not be saved: "+e.getMessage(),e);}
  }}

  String runningEvidence() {
    var recent=runs().stream().filter(r->!LocalDate.parse(r.date()).isBefore(LocalDate.now().minusDays(28))&&!LocalDate.parse(r.date()).isAfter(LocalDate.now())).collect(java.util.stream.Collectors.toList());
    return String.format(Locale.ROOT,"Last 28 days: %d runs, %.1f km. Effort/fatigue only where reported; walking excluded.",recent.size(),recent.stream().mapToDouble(Run::km).sum());
  }
  JSONArray planChanges(){synchronized(LOCK){try{return new JSONArray(preferences.getString("planChanges","[]"));}catch(JSONException e){throw new IllegalStateException("Plan-change history cannot be read. Data has not been overwritten.",e);}}}
  void adapt(String fingerprint,AdaptiveCoach.Advice advice){synchronized(LOCK){requirePreview(fingerprint);if(resting()&&!advice.rest())throw new IllegalStateException("Review recovery before changing training.");adapt(advice);}}
  void move(String fingerprint,String id,LocalDate date){synchronized(LOCK){requirePreview(fingerprint);move(id,date);}}
  private void requirePreview(String fingerprint){if(!proposalFingerprint().equals(fingerprint))throw new IllegalStateException("Your plan or evidence changed. Generate a new preview.");}
  PlanChanges.Undo previewUndo(){synchronized(LOCK){return PlanChanges.previewUndo(new HashMap<>(preferences.getAll()));}}
  void undoPlanChange(PlanChanges.Undo preview){synchronized(LOCK){
    PlanChanges.Undo current=previewUndo();
    if(!current.equals(preview))throw new IllegalStateException("Your plan changed. Review undo again.");
    PreferenceEdit edit=new PreferenceEdit(preferences);
    PlanChanges.restoreLatest(edit);
    edit.putString("planRevision",UUID.randomUUID().toString());
    PlanChanges.append(edit,"Undo","Undid the latest plan change after review.","Undo of "+preview.eventId()+". User reviewed the workout consequences.");
    if(!edit.commit())throw new IllegalStateException("Could not save undo. Please try again.");
  }}

  private void commit(PreferenceEdit e) {
    commit(e,"Plan settings","Training settings changed","User edited training settings.");
  }
  private void commit(PreferenceEdit e,String kind,String reason,String evidence) {
    synchronized(LOCK) {
      if(!e.before.equals(preferences.getAll()))throw new IllegalStateException("Saved data changed. Reopen and review this change.");
      if(!PlanChanges.samePlan(e.before,e.after)) {
        PlanChanges.protectHistory(e);
        e.putString("planRevision",UUID.randomUUID().toString());
        if(!Objects.equals(e.before.get("rest"),e.after.get("rest"))&&Boolean.TRUE.equals(e.after.get("rest"))){kind="Recovery hold";reason=(String)e.after.getOrDefault("adaptReason","Pain reported; training paused.");evidence="Reported pain. Recovery requires explicit review.";}
        // Creation/replacement invalidates undo but never invents earlier adaptations.
        if(kind.equals("Plan created")||kind.equals("AI plan created")||new RunStore(PreferenceEdit.view(e.before)).planId().equals(new RunStore(PreferenceEdit.view(e.after)).planId()))
          PlanChanges.append(e,kind,reason,evidence);
      }
      if (!e.commit()) {
        // Android can expose the editor's in-memory changes even on disk failure.
        if (e.before.containsKey("active") && !e.after.containsKey("active")
            && preferences.getAll().equals(e.after)) {
          PreferenceEdit rollback = new PreferenceEdit(preferences).clear();
          rollback.after.putAll(e.before);
          if (!rollback.commit())
            throw new IllegalStateException("Could not persist the recovery state. Check free storage.");
        }
        throw new IllegalStateException("Could not save. Please try again.");
      }
    }
  }
}
