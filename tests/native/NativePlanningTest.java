package app.rwun;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import android.app.*;import android.content.*;import android.graphics.*;import android.view.*;import android.widget.*;import java.io.*;
import static org.junit.Assert.*;
/** Host-side native Android rendering. Does not substitute for adb / Samsung acceptance. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w393dp-h852dp-mdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NativePlanningTest {
 static <T extends View> T find(View v,String text){if(v instanceof TextView&&((TextView)v).getText().toString().equals(text))return (T)v;if(v instanceof ViewGroup){for(int i=0;i<((ViewGroup)v).getChildCount();i++){T result=find(((ViewGroup)v).getChildAt(i),text);if(result!=null)return result;}}return null;}
 static void click(Activity a,String text){View v=find(a.getWindow().getDecorView(),text);assertNotNull("Missing "+text,v);while(!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();assertTrue(v.performClick());org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}
 static void shot(Activity a,String name)throws Exception{View v=a.getWindow().getDecorView();int w=393,h=852;v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);v.draw(new Canvas(bitmap));File f=new File(System.getProperty("rwun.evidence"),name+".png");f.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(f)){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}bitmap.recycle();}
 @Test public void reviewedWeeklySkipKeepsBothActualRuns() throws Exception {
  var app=RuntimeEnvironment.getApplication();
  var tracking=Robolectric.buildService(TrackingService.class).create().get();
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),tracking.onBind(new Intent()));
  var store=new RunStore(app);
  var monday=java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY).minusWeeks(1);
  store.save(new PlanEngine.Config(4,3,12,5,monday));
  var sessions=store.plannedSessions();
  for(int i=0;i<2;i++){
   var session=sessions.get(i);
   store.add(new RunStore.Run(store.planId()+":"+session.id(),session.date().toString(),1.25,15,4,2,false,
       "GPS","",0,900,i==0?"Easy run":"Completed shorter version",0,0,0,0));
  }
  try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   var screen=controller.get();click(screen,"This week");click(screen,"Previous week");
   assertTrue(ProgressUiTest.all(screen.getWindow().getDecorView()).contains("2 of 3 planned runs"));
   assertTrue(ProgressUiTest.all(screen.getWindow().getDecorView()).contains("1 shorter"));
   shot(screen,"weekly-recap");
   click(screen,"Let this one go");
   String key=store.planId()+":"+sessions.get(2).id();
   assertFalse(store.skipped(key));
   ((AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(-1).performClick();
   Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   assertTrue(new RunStore(app).skipped(key));
   assertTrue(ProgressUiTest.all(screen.getWindow().getDecorView()).contains("Skipped"));
   assertEquals(2,store.runs().size());
  }
 }
 @Test public void movedWorkoutCountsInItsOriginalWeekOnly(){
  var app=RuntimeEnvironment.getApplication();
  var store=new RunStore(app);
  var tracking=Robolectric.buildService(TrackingService.class).create().get();
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),tracking.onBind(new Intent()));
  var monday=java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY);
  store.save(new PlanEngine.Config(4,2,12,5,monday.minusWeeks(1)));
  var target=monday.plusWeeks(1).plusDays(1);
  try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   var screen=controller.get();click(screen,"This week");click(screen,"Previous week");click(screen,"Find another day");
   var picker=(DatePickerDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
   picker.updateDate(target.getYear(),target.getMonthValue()-1,target.getDayOfMonth());
   picker.getButton(-1).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   ((AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(-1).performClick();
   Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   var persisted=new RunStore(app);
   var original=persisted.weekEntries(monday.minusWeeks(1),monday);
   assertEquals(2,original.size());
   assertTrue(original.stream().anyMatch(e->e.session().date().equals(target)));
   assertEquals(2,persisted.weekEntries(monday.plusWeeks(1),monday).size());
  }
 }
 @Test public void weeklyAvailabilityStartsWithPlanDaysAndDismissalKeepsTheWorkout(){
  var app=RuntimeEnvironment.getApplication();
  var store=new RunStore(app);
  var tracking=Robolectric.buildService(TrackingService.class).create().get();
  Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,TrackingService.class),tracking.onBind(new Intent()));
  var today=java.time.LocalDate.now();
  store.save(new PlanEngine.Config(4,2,12,5,today.with(java.time.DayOfWeek.MONDAY).minusWeeks(1)));
  try(var activity=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   var screen=activity.get();
   click(screen,"This week");click(screen,"Review availability");
   var intent=Shadows.shadowOf(screen).getNextStartedActivity();
   try(var editor=Robolectric.buildActivity(TrainingActivity.class,intent).setup().visible()){
    String label=today.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"));
    CheckBox day=find(editor.get().getWindow().getDecorView(),label);
    assertEquals(store.trainingPreferences().weekdays().contains(today.getDayOfWeek()),day.isChecked());
    day.performClick();
    click(editor.get(),"Preview balanced week");
    assertTrue(store.runs().isEmpty());
   }
   click(screen,"Previous week");click(screen,"Dismiss");
   assertFalse(store.skipped(store.planId()+":0-0"));
   assertTrue(ProgressUiTest.all(screen.getWindow().getDecorView()).contains("0 of 2 planned runs"));
  }
 }
 @Test public void planningFlow()throws Exception{
  try(ActivityController<RacePlanActivity> controller=Robolectric.buildActivity(RacePlanActivity.class,new Intent().putExtra("mode","goal")).setup().visible()){
   RacePlanActivity a=controller.get();shot(a,"01-goals");click(a,"Race");shot(a,"02-race-search");assertEquals(RaceDiscoveryActivity.class.getName(),org.robolectric.Shadows.shadowOf(a).getNextStartedActivityForResult().intent.getComponent().getClassName());a.onActivityResult(620,Activity.RESULT_CANCELED,null);click(a,"Run a specific distance");shot(a,"04-distances");click(a,"10 km");assertNotNull(find(a.getWindow().getDecorView(),"Start with your actual running"));shot(a,"05-fitness");click(a,"Continue");shot(a,"06-availability");click(a,"Preview my plan");shot(a,"07-preview");assertNotNull(find(a.getWindow().getDecorView(),"Create my plan"));
  }
 }
 @Test public void manualRaceValidationAndRotation()throws Exception{
  try(ActivityController<RacePlanActivity> controller=Robolectric.buildActivity(RacePlanActivity.class,new Intent().putExtra("mode","search")).setup().visible()){
   RacePlanActivity a=controller.get();a.onActivityResult(620,Activity.RESULT_FIRST_USER,null);edit(a,"Race name").setText("My autumn 10 km");edit(a,"City").setText("Cape Town");click(a,"Choose a date");DatePickerDialog date=(DatePickerDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();java.time.LocalDate target=java.time.LocalDate.now().plusWeeks(16);date.updateDate(target.getYear(),target.getMonthValue()-1,target.getDayOfMonth());date.getButton(-1).performClick();click(a,"Choose distance");AlertDialog distances=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();distances.getListView().performItemClick(null,1,1);Button add=find(a.getWindow().getDecorView(),"Add race");assertTrue("valid details enable Add",add.isEnabled());click(a,"Add race");assertNotNull(find(a.getWindow().getDecorView(),"Start with your actual running"));controller.recreate();a=controller.get();assertNotNull(find(a.getWindow().getDecorView(),"Start with your actual running"));click(a,"Continue");click(a,"Preview my plan");assertNotNull(find(a.getWindow().getDecorView(),"My autumn 10 km"));shot(a,"09-race-preview");
  }
 }
 static EditText edit(Activity a,String description){return editView(a.getWindow().getDecorView(),description);}
 static EditText editView(View v,String description){if(v instanceof EditText&&description.contentEquals(v.getContentDescription()))return (EditText)v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){EditText result=editView(((ViewGroup)v).getChildAt(i),description);if(result!=null)return result;}return null;}
 @Test public void planHub()throws Exception{android.app.Application application=RuntimeEnvironment.getApplication();TrackingService tracking=Robolectric.buildService(TrackingService.class).create().get();org.robolectric.Shadows.shadowOf(application).setComponentNameAndServiceForBindService(new ComponentName(application,TrackingService.class),tracking.onBind(new Intent()));new RunStore(application).save(new PlanEngine.Config(8,3,12,5,java.time.LocalDate.now()));try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup().visible()){click(controller.get(),"Plan");shot(controller.get(),"10-plan-hub");assertNotNull(find(controller.get().getWindow().getDecorView(),"Manage plan"));}}
 @Test public void largeFontLayout()throws Exception{RuntimeEnvironment.setFontScale(1.6f);try(ActivityController<RacePlanActivity> controller=Robolectric.buildActivity(RacePlanActivity.class,new Intent().putExtra("mode","search")).setup().visible()){shot(controller.get(),"11-races-large-font");controller.get().onActivityResult(620,Activity.RESULT_FIRST_USER,null);shot(controller.get(),"12-manual-large-font");}finally{RuntimeEnvironment.setFontScale(1f);}}
 @Test public void apiKeyCoachScreen()throws Exception{try(ActivityController<AiCoachActivity> controller=Robolectric.buildActivity(AiCoachActivity.class).setup().visible()){shot(controller.get(),"08-ai-coach");assertNotNull(find(controller.get().getWindow().getDecorView(),"Ask coach"));assertNotNull(AiPlanningUiTest.findDescription(controller.get().getWindow().getDecorView(),"AI settings"));}}
}
