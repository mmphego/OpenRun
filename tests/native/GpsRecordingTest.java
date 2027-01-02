package app.rwun;
import android.Manifest;import android.app.*;import android.content.*;import android.location.*;import android.os.*;import android.widget.*;import android.view.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ServiceController;import org.robolectric.shadows.*;import java.time.*;import java.util.*;import static org.junit.Assert.*;
/** Actual foreground recorder driven by timestamped Android Location callbacks; no hardware claim. */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk=35,manifest=Config.NONE) @LooperMode(LooperMode.Mode.PAUSED)
public class GpsRecordingTest {
 ServiceController<TrackingService> controller;TrackingService service;Application app;long start,epoch;
 @Before public void begin(){app=RuntimeEnvironment.getApplication();app.getSharedPreferences("rwun",0).edit().clear().putBoolean("audio",false).commit();Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.POST_NOTIFICATIONS);Shadows.shadowOf(app.getSystemService(LocationManager.class)).setProviderEnabled(LocationManager.GPS_PROVIDER,true);controller=Robolectric.buildService(TrackingService.class).create();service=controller.get();service.onStartCommand(new Intent(app,TrackingService.class).setAction("START").putExtra("id","walk:gps-test").putExtra("request","gps-test"),0,1);assertTrue(service.startFailure(),service.active());start=SystemClock.elapsedRealtime();epoch=System.currentTimeMillis();}
 @After public void stop(){service.discard();controller.destroy();}
 Location point(double metres,long offset){Location l=new Location(LocationManager.GPS_PROVIDER);l.setLatitude(-33.9);l.setLongitude(18.4+Math.toDegrees(metres/(6371000*Math.cos(Math.toRadians(-33.9)))));l.setAccuracy(10);l.setElapsedRealtimeNanos((start+offset)*1000000);l.setTime(epoch+offset);return l;}
 void advance(long offset){long delta=start+offset-SystemClock.elapsedRealtime();if(delta>0)ShadowSystemClock.advanceBy(Duration.ofMillis(delta));}
 private void assertNextWorkoutAlarm(RunStore store) {
  var next=store.plannedSessions().get(1);
  var alarms=Shadows.shadowOf(app.getSystemService(AlarmManager.class)).getScheduledAlarms().stream()
      .filter(a->a.operation!=null && Reminders.WORKOUT.equals(Shadows.shadowOf(a.operation).getSavedIntent().getAction()))
      .toList();
  assertEquals("Saving must arm one alarm for the next workout",1,alarms.size());
  var alarm=alarms.get(0);
  assertEquals(WorkoutReminders.ticket(store,next),Shadows.shadowOf(alarm.operation).getSavedIntent().getStringExtra("expectedWorkout"));
  assertEquals(next.date().atTime(12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),alarm.triggerAtTime);
 }
 @Test public void shorterEasyRunFromTodaySavesOnlyMeasuredActivity() throws Exception {
  service.discard();
  var store=new RunStore(app);
  store.save(new PlanEngine.Config(4,2,12,5,LocalDate.now()));
  var prefs=store.v103();
  prefs.put("reminders",V103Data.reminderDefaults().put("workouts",true).put("workoutMinute",720));
  store.v103(prefs);
  var planned=store.plannedSessions();
  WorkoutReminders.receive(app,new Intent(Reminders.WORKOUT),LocalDate.now().atTime(12,0).atZone(ZoneId.systemDefault()));
  assertNotNull(Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(WorkoutReminders.POST));
  String key=store.planId()+":"+planned.get(0).id();
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),service.onBind(new Intent()));
  try(var activity=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   var screen=activity.get();
   NativePlanningTest.click(screen,"I have less time");
   NativePlanningTest.click(screen,"15 min");
   NativePlanningTest.click(screen,"Cancel");
   assertFalse(service.active());assertTrue(store.runs().isEmpty());
   NativePlanningTest.click(screen,"I have less time");
   NativePlanningTest.click(screen,"15 min");
   assertTrue(ProgressUiTest.all(screen.getWindow().getDecorView()).contains("9 min · Easy conversational run"));
   NativePlanningTest.click(screen,"Start");
   var request=Shadows.shadowOf(app).getNextStartedService();
   while(request!=null && !"START".equals(request.getAction()))request=Shadows.shadowOf(app).getNextStartedService();
   assertNotNull("Start must reach the recorder",request);
   service.onStartCommand(request,0,2);
   assertTrue(service.startFailure(),service.active());
   start=SystemClock.elapsedRealtime();epoch=System.currentTimeMillis();
   var looper=Shadows.shadowOf(Looper.getMainLooper());looper.idle();
   for(int i=0;i<=450;i++){
    advance(1000+i*2000);service.onLocationChanged(point(i*4,1000+i*2000));
    if(i==90 || i==360){looper.idle();assertTrue(service.phase(),service.phase().contains(i==90?"Easy conversational run":"Cool-down"));}
   }
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   NativePlanningTest.click(screen,"Finish and review");
   ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(-1).performClick();
   assertEquals(1,store.runs().size());assertTrue(store.shorter(key));
   assertEquals(1.8,store.runs().get(0).km(),.01);
   assertEquals(901,store.runs().get(0).seconds());
   assertNull(Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(WorkoutReminders.POST));
   assertNextWorkoutAlarm(store);
   assertEquals(planned,store.plannedSessions());
   assertNull(WorkoutReminders.resolve(app,WorkoutReminders.ticket(store,planned.get(0)),LocalDate.now()));
  }
 }
 @Test public void matchedWorkoutDoesNotConsumeAnInterruptedRecording() throws Exception {
  service.discard();
  RunStore store = new RunStore(app);
  LocalDate today = LocalDate.now();
  store.save(new PlanEngine.Config(4,2,12,5,today));
  String key = store.planId()+":"+store.plannedSessions().get(0).id();
  store.add(new RunStore.Run("free:other",today.toString(),2,10,5,2,false,"GPS","",0,600));
  String draft = new org.json.JSONObject().put("id",key).put("date",today.toString())
      .put("seconds",300).put("km",1.1).put("route","").toString();
  store.checkpoint(draft);
  store.matchWorkout("free:other",key);
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
      new ComponentName(app,TrackingService.class),service.onBind(new Intent()));
  try(var screen=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
   MainActivity activity=screen.get();
   assertEquals(draft,store.checkpoint());
   NativePlanningTest.click(activity,"Review recording");
   NativePlanningTest.click(activity,"Review saved portion");
   AlertDialog choice=(AlertDialog)ShadowDialog.getLatestDialog();
   assertEquals("Review as free run",choice.getButton(-1).getText().toString());
   choice.getButton(-2).performClick();
   assertEquals(draft,store.checkpoint());
   NativePlanningTest.click(activity,"Review saved portion");
   ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(-1).performClick();
   ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(-1).performClick();
   assertEquals(2,store.runs().size());
   assertEquals(key,store.v103().getJSONObject("matches").getString("free:other"));
   assertTrue(store.checkpoint().isEmpty());
   assertTrue(store.runs().stream().anyMatch(r -> r.sessionId().startsWith("free:")
       && r.seconds()==300 && r.km()==1.1));
  }
 }

 @Test public void recoveredShorterSessionWithoutGpsKeepsTimeAndCanBeDeleted() throws Exception {
  service.discard();
  var store=new RunStore(app);
  store.save(new PlanEngine.Config(4,2,12,5,LocalDate.now()));
  var prefs=store.v103();
  prefs.put("reminders",V103Data.reminderDefaults().put("workouts",true).put("workoutMinute",720));
  store.v103(prefs);
  String key=store.planId()+":"+store.plannedSessions().get(0).id();
  store.checkpoint(new org.json.JSONObject().put("id",key).put("date",LocalDate.now().toString())
      .put("seconds",600).put("km",0).put("route","").put("workoutType",WorkoutFactory.SHORTER).toString());
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),service.onBind(new Intent()));
  try(var activity=Robolectric.buildActivity(MainActivity.class,new Intent().putExtra("destination","Run")).setup().visible()){
   NativePlanningTest.click(activity.get(),"Review saved portion");
   var review=(AlertDialog)ShadowDialog.getLatestDialog();
   assertTrue(ProgressUiTest.all(review.getWindow().getDecorView()).contains("Distance unavailable"));
   review.getButton(-1).performClick();
   assertEquals(1,store.runs().size());assertTrue(store.shorter(key));
   assertEquals(600,store.runs().get(0).seconds());assertEquals(0,store.runs().get(0).km(),0);
   assertTrue(store.checkpoint().isEmpty());
   assertNextWorkoutAlarm(store);
   store.softDelete(key);assertFalse(store.completed(key));store.undoDelete();assertTrue(store.shorter(key));
  }
 }
 @Test public void delayedBatchKeepsRecordedMovement(){advance(70000);List<Location> batch=new ArrayList<>();for(int i=0;i<=25;i++)batch.add(point(i*4,1000+i*2000));service.onLocationChanged(batch);assertEquals("100 m recorded inside this session must survive a delayed callback",.100,service.km(),.002);assertTrue("delayed data must not be advertised as fresh GPS",service.status().toLowerCase(Locale.ROOT).contains("delayed"));}
 @Test public void twoKilometresInDelayedBatches(){for(int first=0;first<=1000;first+=50){int last=Math.min(first+49,1000);advance(1000+last*2000+20000);List<Location> batch=new ArrayList<>();for(int i=first;i<=last;i++)batch.add(point(i*2,1000+i*2000));service.onLocationChanged(batch);}assertEquals("delayed GPS must keep the full measured 2 km",2,service.km(),.005);assertTrue("delayed GPS is not a live pace sample",Double.isNaN(service.currentPace()));}
 @Test public void noDistanceShowsWarning()throws Exception{advance(61000);service.onLocationChanged(point(0,60000));assertTrue(service.distanceNeedsAttention());assertTrue(service.status().contains("No GPS distance"));recordingScreen("13-walk-no-distance-warning");}
 @Test public void knownWalkDistanceCanBeSavedWithoutInventingRoute()throws Exception{
  advance(70000);Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),service.onBind(new Intent()));
  try(var activity=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("destination","Run")).setup().visible()){
   MainActivity screen=activity.get();NativePlanningTest.click(screen,"Finish and review");AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();EditText value=findEntry(dialog.getWindow().getDecorView(),"Known walking distance in kilometres");assertNotNull(value);value.setText("2");dialog.getButton(-1).performClick();
   var walks=new RunStore(app).walks();assertEquals(1,walks.length());var walk=walks.getJSONObject(0);assertEquals(2,walk.getDouble("km"),0);assertEquals(70,walk.getLong("seconds"));assertEquals("Manual walk distance",walk.getString("source"));assertEquals("",walk.getString("route"));assertTrue(new RunStore(app).runs().isEmpty());
  }
 }
 void recordingScreen(String name)throws Exception{Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),service.onBind(new Intent()));try(var activity=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("destination","Run")).setup().visible()){Shadows.shadowOf(Looper.getMainLooper()).idle();assertNotNull(NativePlanningTest.find(activity.get().getWindow().getDecorView(),service.distanceNeedsAttention()?"CHECK DISTANCE":"RECORDING"));NativePlanningTest.shot(activity.get(),name);}}
 static EditText findEntry(View view,String description){if(view instanceof EditText&&description.contentEquals(view.getContentDescription()))return (EditText)view;if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){EditText found=findEntry(((ViewGroup)view).getChildAt(i),description);if(found!=null)return found;}return null;}

 @Test public void discardedRecordingShowsCleanReadyMetrics(){
  advance(12000);service.onLocationChanged(List.of(point(0,1000),point(20,11000)));assertTrue(service.km()>0);service.discard();
  RunDashboard dashboard=new RunDashboard(app,new UiKit.Palette(true));dashboard.setWalking(true);dashboard.update(service,false);
  String shown=ProgressUiTest.all(dashboard);assertTrue(shown.contains("0.00"));assertTrue(shown.contains("00:00:00"));
 }
 @Test public void walkControlsUseWalkLabelsAndPause(){
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),service.onBind(new Intent()));
  try(var activity=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("destination","Run")).setup().visible()){
   Shadows.shadowOf(Looper.getMainLooper()).idle();NativePlanningTest.click(activity.get(),"Pause walk");assertTrue(service.paused());
   NativePlanningTest.click(activity.get(),"Resume walk");assertFalse(service.paused());
  }
 }
 @Test public void twoKilometreWalk()throws Exception{for(int i=0;i<=1000;i++){advance(1000+i*2000);service.onLocationChanged(point(i*2,1000+i*2000));}assertEquals(2,service.km(),.005);assertTrue(service.walking());recordingScreen("14-two-kilometre-walk");}
 @Test public void beforeStartAndFutureFixesDoNotCount(){advance(70000);service.onLocationChanged(point(500,-1000));service.onLocationChanged(point(800,100000));assertEquals(0,service.km(),0);}
 @Test public void duplicateAndOutOfOrderCallbacksDoNotDoubleCount(){advance(12000);service.onLocationChanged(List.of(point(0,1000),point(20,11000)));double distance=service.km();service.onLocationChanged(List.of(point(0,1000),point(20,11000)));assertEquals(distance,service.km(),0);}
 @Test public void stalePauseNotificationCannotPauseNewRecording(){
  Notification first=Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(7);
  Intent stale=Shadows.shadowOf(first.actions[0].actionIntent).getSavedIntent();
  service.onStartCommand(stale,0,2);
  assertTrue("The current recording notification must still pause its own recording",service.paused());
  service.onStartCommand(stale,0,3);
  assertFalse(service.paused());
  service.discard();
  service.onStartCommand(new Intent(app,TrackingService.class).setAction("START").putExtra("id","walk:gps-test-next").putExtra("request","gps-test-next"),0,4);
  assertTrue(service.startFailure(),service.active());
  service.onStartCommand(stale,0,5);
  assertFalse("A previous recording notification must not pause the current recording",service.paused());
 }
 @Test public void pauseAndResumeExcludeMovementWhilePaused(){advance(12000);service.onLocationChanged(List.of(point(0,1000),point(20,11000)));service.togglePause();advance(72000);service.onLocationChanged(point(400,60000));service.togglePause();service.onLocationChanged(point(450,65000));advance(73000);service.onLocationChanged(point(500,73000));advance(83000);service.onLocationChanged(point(520,83000));assertEquals(.040,service.km(),.002);}
 @Test public void longMissingIntervalDoesNotInventDistance(){advance(120000);service.onLocationChanged(List.of(point(0,1000),point(150,119000)));assertEquals(0,service.km(),0);}
 @Test public void poorAccuracyAndTeleportAreRejected(){advance(12000);Location poor=point(500,1000);poor.setAccuracy(100);service.onLocationChanged(poor);service.onLocationChanged(point(0,2000));service.onLocationChanged(point(2000,3000));assertEquals(0,service.km(),0);}
}
