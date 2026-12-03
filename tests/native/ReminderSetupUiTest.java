package app.rwun;

import android.app.*;
import android.content.*;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.Instant;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Synthetic native UI/notification checks; no live Health Connect service or OEM delivery claim. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,application=Application.class,qualifiers="w393dp-h852dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ReminderSetupUiTest {
    Application app;
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();
        for(String file:new String[]{"spoken-reminder","rwun",DailyHealthStore.FILE,"health-connect-controls"})app.getSharedPreferences(file,0).edit().clear().commit();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        Shadows.shadowOf(app.getSystemService(NotificationManager.class)).setNotificationsEnabled(true);
        Reminders.channels(app);
    }
    private void detected(boolean enabled){var cfg=DailyHealthRules.defaults();new DailyHealthStore(app).settings(new DailyHealthRules.Settings(enabled,false,cfg.days(),cfg.startMinute(),cfg.endMinute(),60,3),Instant.now());}
    @Test public void workoutTestFromSettingsUsesTheRealChannelWithoutAPlan() {
        try(var controller=Robolectric.buildActivity(TrainingActivity.class,new Intent().putExtra("screen","reminders")).setup().visible()){
            var store=new RunStore(app);
            String before=store.v103().toString();
            NativePlanningTest.click(controller.get(),"Send a test workout reminder");
            var posted=Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(1045);
            assertNotNull(posted);
            assertEquals("workouts",posted.getChannelId());
            assertEquals(before,store.v103().toString());
        }
    }
    @Test public void workoutActionOpensExactSessionAndSnoozesOnce() throws Exception {
        var store=new RunStore(app);
        var today=java.time.LocalDate.now();
        store.save(new PlanEngine.Config(4,2,12,5,today.minusDays(4)));
        var due=store.plannedSessions().get(1);
        assertEquals(today,due.date());
        var prefs=store.v103();
        prefs.put("reminders",V103Data.reminderDefaults().put("workouts",true).put("workoutMinute",720));
        store.v103(prefs);
        var manager=app.getSystemService(NotificationManager.class);
        var shadow=Shadows.shadowOf(manager);
        var at=today.atTime(12,0).atZone(java.time.ZoneId.systemDefault());
        Intent alarm=new Intent(Reminders.WORKOUT);
        WorkoutReminders.receive(app,alarm,at);
        var posted=shadow.getNotification(WorkoutReminders.POST);
        assertEquals(due.title(),posted.extras.getCharSequence(Notification.EXTRA_TITLE));
        posted.contentIntent.send();
        var entry=Shadows.shadowOf(app).getNextStartedActivity();
        var tracking=Robolectric.buildService(TrackingService.class).create().get();
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),tracking.onBind(new Intent()));
        try(var activity=Robolectric.buildActivity(MainActivity.class,new Intent(entry)).setup().visible()){
            assertNotNull(NativePlanningTest.find(activity.get().getWindow().getDecorView(),PlanEngine.distance(due.km())+" main set · "+today));
            assertFalse(tracking.active());
            assertTrue(store.checkpoint().isEmpty());
            var later=Shadows.shadowOf(posted.actions[2].actionIntent).getSavedIntent();
            WorkoutReminders.receive(app,later,at);
            WorkoutReminders.receive(app,alarm,at.plusMinutes(29));
            assertNull(shadow.getNotification(WorkoutReminders.POST));
            WorkoutReminders.receive(app,alarm,at.plusMinutes(30));
            assertEquals(2,shadow.getNotification(WorkoutReminders.POST).actions.length);
            manager.cancel(WorkoutReminders.POST);
            WorkoutReminders.receive(app,later,at.plusMinutes(31));
            WorkoutReminders.receive(app,alarm,at.plusMinutes(61));
            assertNull(shadow.getNotification(WorkoutReminders.POST));
            activity.get().onNewIntent(new Intent(entry));
            assertNotNull(NativePlanningTest.find(activity.get().getWindow().getDecorView(),due.title()));
            store.skip(store.planId()+":"+due.id(),true);
            activity.get().onNewIntent(new Intent(entry));
            var dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(((TextView)dialog.findViewById(android.R.id.message)).getText().toString().contains("no longer current"));
            assertTrue(store.runs().isEmpty());
        }
    }

    @Test public void datedWorkoutTicketHonoursLocalDayAndPlanState() throws Exception {
        var store=new RunStore(app);
        var day=java.time.LocalDate.of(2026,11,1);
        store.save(new PlanEngine.Config(4,2,12,5,day));
        var due=store.plannedSessions().get(0);
        var ticket=WorkoutReminders.ticket(store,due);
        var data=store.v103();
        data.put("reminders",V103Data.reminderDefaults().put("workouts",true).put("workoutMinute",1425));
        store.v103(data);
        var late=day.atTime(23,45).atZone(java.time.ZoneId.of("America/New_York"));
        var shadow=Shadows.shadowOf(app.getSystemService(NotificationManager.class));
        Intent alarm=new Intent(Reminders.WORKOUT).putExtra("expectedWorkout",ticket);
        WorkoutReminders.receive(app,alarm,late.withZoneSameInstant(java.time.ZoneOffset.UTC));
        assertNull(shadow.getNotification(WorkoutReminders.POST));
        WorkoutReminders.receive(app,alarm,late);
        assertEquals(2,shadow.getNotification(WorkoutReminders.POST).actions.length);
        store.setPlanPaused(store.proposalFingerprint(),true);
        WorkoutReminders.schedule(app,late);
        assertNull(shadow.getNotification(WorkoutReminders.POST));
        assertNull(WorkoutReminders.resolve(app,ticket,day));
        store.setPlanPaused(store.proposalFingerprint(),false);
        store.adapt(new AdaptiveCoach.Advice(0,true,"Synthetic hold"));
        assertNull(WorkoutReminders.resolve(app,ticket,day));
    }

    @Test public void workoutTestHonoursBothAndroidGates(){
        var manager=app.getSystemService(NotificationManager.class);
        Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        assertTrue(WorkoutReminders.test(app).contains("Notifications blocked"));
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        manager.deleteNotificationChannel("workouts");
        manager.createNotificationChannel(new NotificationChannel("workouts","Planned workouts",NotificationManager.IMPORTANCE_NONE));
        assertTrue(WorkoutReminders.test(app).contains("channel blocked"));
        assertNull(Shadows.shadowOf(manager).getNotification(1045));
    }

    @Test public void blockedChannelDoesNotPostTestAndOpensExactChannel(){
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        manager.deleteNotificationChannel("movement");manager.createNotificationChannel(new NotificationChannel("movement","Movement breaks",NotificationManager.IMPORTANCE_NONE));
        assertFalse(Reminders.channelAllowed(app,"movement"));assertTrue(Reminders.testMovement(app).contains("channel blocked"));assertEquals(0,Shadows.shadowOf(manager).size());
        java.time.ZonedDateTime now=java.time.ZonedDateTime.parse("2026-11-09T12:00:00Z");var cfg=DailyHealthRules.defaults();
        new DailyHealthStore(app).settings(new DailyHealthRules.Settings(true,false,cfg.days(),cfg.startMinute(),cfg.endMinute(),60,3),now.minusHours(3).toInstant());
        DailyHealthSource.Source source=new DailyHealthSource.Source(){
            public java.util.concurrent.CompletableFuture<DailyHealthRules.Movement> movement(Instant from,Instant to){throw new AssertionError("Blocked notifications must not trigger a step read");}
            public java.util.concurrent.CompletableFuture<String> recovery(Instant at,java.time.ZoneId zone,boolean sleep,boolean heart){throw new AssertionError("Unexpected recovery read");}
        };
        DailyHealthJob.check(app,source,()->true,()->true,()->now).join();
        assertEquals(0,app.getSharedPreferences(DailyHealthStore.FILE,0).getInt("count",0));

        Intent intent=Reminders.channelSettings(app,"movement");assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,intent.getAction());assertEquals("movement",intent.getStringExtra(Settings.EXTRA_CHANNEL_ID));assertEquals(app.getPackageName(),intent.getStringExtra(Settings.EXTRA_APP_PACKAGE));
    }
    @Test public void testNotificationDoesNotClaimHealthConnectWasTested(){
        String result=Reminders.testMovement(app);assertTrue(result.contains("Health Connect movement detection was not tested"));assertEquals(1,Shadows.shadowOf(app.getSystemService(NotificationManager.class)).size());
        assertEquals("No movement check yet. Health Connect data may be missing or delayed.",new DailyHealthStore(app).status());
    }
    @Test public void activeDetectionCannotSaveContradictoryFixedTimePrompts()throws Exception{
        detected(true);
        try(var controller=Robolectric.buildActivity(TrainingActivity.class,new Intent().putExtra("screen","reminders")).setup().visible()){
            var activity=controller.get();Switch fixed=NativePlanningTest.find(activity.getWindow().getDecorView(),"Fixed-time movement prompts");assertFalse(fixed.isEnabled());assertFalse(fixed.isChecked());
            assertFalse(NativePlanningTest.edit(activity,"Movement window starts · hour 0–23").isShown());
            NativePlanningTest.click(activity,"Save reminder preferences");assertFalse(new RunStore(app).v103().getJSONObject("reminders").getBoolean("movement"));assertTrue(new DailyHealthStore(app).settings().movement());
            NativePlanningTest.shot(activity,"reminder-setup-health-connect-mode");
        }
    }
    @Test public void returningFromMovementSettingsRefreshesModeAndKeepsWorkoutDraft(){
        try(var controller=Robolectric.buildActivity(TrainingActivity.class,new Intent().putExtra("screen","reminders")).setup().visible()){
            NativePlanningTest.edit(controller.get(),"Workout reminder · hour 0–23").setText("7");controller.pause();detected(true);controller.resume();
            assertFalse(((Switch)NativePlanningTest.find(controller.get().getWindow().getDecorView(),"Fixed-time movement prompts")).isEnabled());
            assertEquals("7",NativePlanningTest.edit(controller.get(),"Workout reminder · hour 0–23").getText().toString());
        }
    }
    @Test public void permissionResultKeepsMovementFormAndReportsDenial()throws Exception{
        try(var controller=Robolectric.buildActivity(DailyHealthActivity.class,new Intent().putExtra("screen","movement")).setup().visible()){
            var activity=controller.get();EditText interval=NativePlanningTest.edit(activity,"Step lookback · minutes (60–720)");interval.setText("90");
            activity.onRequestPermissionsResult(302,new String[]{DailyHealthSource.STEPS},new int[]{android.content.pm.PackageManager.PERMISSION_DENIED});
            assertSame(interval,NativePlanningTest.edit(activity,"Step lookback · minutes (60–720)"));assertEquals("90",interval.getText().toString());
            assertTrue(ProgressUiTest.all(activity.getWindow().getDecorView()).contains("was not granted"));NativePlanningTest.shot(activity,"reminder-setup-missing-access");
        }
    }
    @Test public void grantedPermissionsAreNotRequestedAgainAndResumePreservesDraft(){
        Shadows.shadowOf(app).grantPermissions(DailyHealthSource.STEPS,HealthJob.BACKGROUND);
        try(var controller=Robolectric.buildActivity(DailyHealthActivity.class,new Intent().putExtra("screen","movement")).setup().visible()){
            var activity=controller.get();Button steps=NativePlanningTest.find(activity.getWindow().getDecorView(),"Health Connect steps allowed");assertNotNull(steps);assertTrue("Granted step access remains manageable",steps.isEnabled());
            NativePlanningTest.click(activity,"Health Connect steps allowed");assertNotNull(Shadows.shadowOf(activity).getNextStartedActivity());
            Button background=NativePlanningTest.find(activity.getWindow().getDecorView(),"Background health reads allowed");assertNotNull(background);assertTrue("Granted background access remains manageable",background.isEnabled());
            NativePlanningTest.click(activity,"Background health reads allowed");assertNotNull(Shadows.shadowOf(activity).getNextStartedActivity());
            NativePlanningTest.edit(activity,"Working hours start · HH:mm").setText("08:30");controller.pause();HealthPreferences.enabled(app,false,false);controller.resume();
            assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Health Connect reading paused"));assertEquals("08:30",NativePlanningTest.edit(activity,"Working hours start · HH:mm").getText().toString());
        }
    }
    @Test public void largeFontSetupRendersWithoutClearingSettings()throws Exception{
        RuntimeEnvironment.setFontScale(1.6f);
        try(var controller=Robolectric.buildActivity(DailyHealthActivity.class,new Intent().putExtra("screen","movement")).setup().visible()){
            NativePlanningTest.shot(controller.get(),"reminder-setup-large-font");
            var target=NativePlanningTest.edit(controller.get(),"Walking break target · steps (1–10000)");
            ((ScrollView)target.getParent().getParent()).scrollTo(0,Math.max(0,target.getTop()-200));
            NativePlanningTest.shot(controller.get(),"reminder-targets-large-font");assertFalse(new DailyHealthStore(app).settings().movement());
        }finally{RuntimeEnvironment.setFontScale(1f);}
    }
    @Test public void spokenSoundFallsBackUntilAudioExists()throws Exception{
        app.getSharedPreferences("spoken-reminder",0).edit().putBoolean("enabled",true).commit();
        java.io.File audio=new java.io.File(app.getFilesDir(),"movement-reminder.wav");audio.delete();
        assertEquals("movement",SpokenReminder.channel(app));
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(audio)){out.write(new byte[100]);}
        assertEquals(SpokenReminder.CHANNEL,SpokenReminder.channel(app));
        app.getSharedPreferences("spoken-reminder",0).edit().putBoolean("enabled",false).commit();assertEquals("movement",SpokenReminder.channel(app));audio.delete();
    }

    @Test public void stepTargetSurvivesSaveAndRecreation()throws Exception{
        try(var controller=Robolectric.buildActivity(DailyHealthActivity.class,new Intent().putExtra("screen","movement")).setup().visible()){
            NativePlanningTest.edit(controller.get(),"Minimum steps in the lookback window · 1–10000").setText("300");
            NativePlanningTest.edit(controller.get(),"Walking break target · steps (1–10000)").setText("75");
            NativePlanningTest.edit(controller.get(),"Check interval · minutes (1–1440)").setText("7");
            NativePlanningTest.edit(controller.get(),"Repeat reminder · minutes (1–1440)").setText("20");
            NativePlanningTest.edit(controller.get(),"Snooze duration · minutes (1–1440)").setText("12");
            controller.recreate();assertEquals("300",NativePlanningTest.edit(controller.get(),"Minimum steps in the lookback window · 1–10000").getText().toString());
            NativePlanningTest.click(controller.get(),"Save movement preferences");assertEquals(300,new DailyHealthStore(app).settings().minimumSteps());
            var saved=new DailyHealthStore(app).settings();assertEquals(75,saved.breakSteps());assertEquals(7,saved.checkMinutes());assertEquals(20,saved.repeatMinutes());assertEquals(12,saved.snoozeMinutes());
            NativePlanningTest.shot(controller.get(),"movement-custom-step-target-overview");
            var target=NativePlanningTest.edit(controller.get(),"Minimum steps in the lookback window · 1–10000");
            ((ScrollView)target.getParent().getParent()).scrollTo(0,Math.max(0,target.getTop()-200));
            NativePlanningTest.shot(controller.get(),"movement-custom-step-target");
        }
    }
    @Test public void legacySettingsKeepTheirStepThreshold()throws Exception{
        detected(true);var prefs=app.getSharedPreferences(DailyHealthStore.FILE,0);var json=new org.json.JSONObject(prefs.getString("settings",""));json.remove("minimumSteps");prefs.edit().putString("settings",json.toString()).commit();
        assertEquals(50,new DailyHealthStore(app).settings().minimumSteps());
    }
    @Test public void remindersRepeatUntilBreakTargetIsReached()throws Exception{
        java.time.ZonedDateTime[] clock={java.time.ZonedDateTime.parse("2026-11-09T12:00:00Z")};long[] steps={10};
        DailyHealthStore store=new DailyHealthStore(app);store.settings(new DailyHealthRules.Settings(true,false,java.util.Set.of(1),480,1080,60,3,300),clock[0].minusHours(3).toInstant());
        DailyHealthSource.Source source=new DailyHealthSource.Source(){
            public java.util.concurrent.CompletableFuture<DailyHealthRules.Movement> movement(Instant from,Instant to){return java.util.concurrent.CompletableFuture.completedFuture(new DailyHealthRules.Movement(steps[0],to,from,to));}
            public java.util.concurrent.CompletableFuture<String> recovery(Instant at,java.time.ZoneId zone,boolean sleep,boolean heart){throw new AssertionError("Unexpected recovery read");}
        };
        DailyHealthJob.check(app,source,()->true,()->true,()->clock[0]).join();
        var manager=app.getSystemService(NotificationManager.class);assertEquals(1,Shadows.shadowOf(manager).getNotification(DailyHealthJob.NOTIFICATION_ID).number);
        clock[0]=clock[0].plusMinutes(9);DailyHealthJob.check(app,source,()->true,()->true,()->clock[0]).join();assertEquals(1,Shadows.shadowOf(manager).getNotification(DailyHealthJob.NOTIFICATION_ID).number);
        clock[0]=clock[0].plusMinutes(1);DailyHealthJob.check(app,source,()->true,()->true,()->clock[0]).join();assertEquals(2,Shadows.shadowOf(manager).getNotification(DailyHealthJob.NOTIFICATION_ID).number);
        steps[0]=50;clock[0]=clock[0].plusMinutes(1);DailyHealthJob.check(app,source,()->true,()->true,()->clock[0]).join();assertTrue(store.status().contains("complete"));
    }

    @Test public void testUsesAVisibleHighImportanceChannel(){
        Reminders.testMovement(app);
        var notification=Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(1044);
        var channel=app.getSystemService(NotificationManager.class).getNotificationChannel(notification.getChannelId());
        assertEquals("Test notifications must support heads-up presentation",NotificationManager.IMPORTANCE_HIGH,channel.getImportance());
    }

    @Test public void testActionDisplaysFeedbackWithoutScrolling(){
        try(var controller=Robolectric.buildActivity(DailyHealthActivity.class,new Intent().putExtra("screen","movement")).setup().visible()){
            NativePlanningTest.click(controller.get(),"Send a test reminder now");
            var dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();assertTrue(dialog.isShowing());
            assertEquals("Open notification settings",dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        }
    }
    @Test public void selectedSpokenChannelDrivesTestsAndSettings()throws Exception{
        var file=new java.io.File(app.getFilesDir(),"movement-reminder.wav");try(var out=new java.io.FileOutputStream(file)){out.write(new byte[100]);}
        String id="movement-spoken-version2";app.getSharedPreferences("spoken-reminder",0).edit().putBoolean("enabled",true).putString("channel",id).commit();
        var sound=android.net.Uri.parse("content://app.rwun.reminder-sound/movement.wav?version=2");
        var channel=new NotificationChannel(id,"Voice",NotificationManager.IMPORTANCE_HIGH);channel.setSound(sound,new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build());
        var manager=app.getSystemService(NotificationManager.class);manager.createNotificationChannel(channel);
        assertEquals(id,Reminders.channelSettings(app,"movement").getStringExtra(Settings.EXTRA_CHANNEL_ID));
        Reminders.testMovement(app);var notification=Shadows.shadowOf(manager).getNotification(1044);assertEquals(sound,manager.getNotificationChannel(notification.getChannelId()).getSound());file.delete();
    }

    @Test public void missingSpokenPreviewExplainsTheRequiredAction(){
        new java.io.File(app.getFilesDir(),"movement-reminder.wav").delete();
        try(var controller=Robolectric.buildActivity(DailyHealthActivity.class,new Intent().putExtra("screen","movement")).setup().visible()){
            NativePlanningTest.click(controller.get(),"Preview spoken audio");var dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(((TextView)dialog.findViewById(android.R.id.message)).getText().toString().contains("Create a spoken sound first"));
        }
    }

}
