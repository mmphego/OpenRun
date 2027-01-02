package app.rwun;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/** Native Android host renders and interactions, not physical-device acceptance. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w360dp-h780dp-mdpi", manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class HomeNavigationUiTest {
  RunStore store;

  @Before public void setup() {
    Application app=RuntimeEnvironment.getApplication();
    app.getSharedPreferences("rwun",0).edit().clear().commit();
    store=new RunStore(app);
    TrackingService service=Robolectric.buildService(TrackingService.class).create().get();
    Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
        new ComponentName(app,TrackingService.class),service.onBind(new Intent()));
  }

  private View navigation(MainActivity activity,String title) {
    View item=findNavigation(activity.getWindow().getDecorView(),title);
    assertNotNull("Missing destination: "+title,item);
    assertTrue(item.isClickable());
    assertTrue(item.isFocusable());
    var node=item.createAccessibilityNodeInfo();
    assertEquals(title,node.getContentDescription());
    assertEquals(Button.class.getName(),node.getClassName());
    assertEquals(item.isSelected(),node.isSelected());
    assertTrue(item.getHeight()>=48);
    assertTrue(((ViewGroup)item).getChildAt(0) instanceof ImageView);
    assertNotNull(((ImageView)((ViewGroup)item).getChildAt(0)).getDrawable());
    return item;
  }

  private View findNavigation(View view,String title) {
    CharSequence description=view.getContentDescription();
    if(view.isClickable()&&description!=null&&
        (description.toString().equals(title)||description.toString().equals(title+", selected")))return view;
    if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++) {
      View found=findNavigation(((ViewGroup)view).getChildAt(i),title);
      if(found!=null)return found;
    }
    return null;
  }

  private ScrollView layout(MainActivity activity,int width,int height,String name) throws Exception {
    View decor=activity.getWindow().getDecorView();
    View root=((ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);
    root.dispatchApplyWindowInsets(new WindowInsets.Builder().setSystemWindowInsets(android.graphics.Insets.of(0,24,0,24)).build());
    decor.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
    decor.layout(0,0,width,height);
    Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
    decor.draw(new Canvas(bitmap));
    File file=new File(System.getProperty("rwun.evidence"),name+".png");
    file.getParentFile().mkdirs();
    try(FileOutputStream out=new FileOutputStream(file)){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}
    bitmap.recycle();
    return (ScrollView)((ViewGroup)root).getChildAt(1);
  }

  @Test public void interruptedWalkTakesPriorityWithoutAPlan() throws Exception {
    store.checkpoint(new org.json.JSONObject().put("id","walk:interrupted")
        .put("date",LocalDate.now().toString()).put("seconds",120)
        .put("km",0.2).put("route","").toString());
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      var activity=controller.get();
      layout(activity,360,640,"home-interrupted-walk");
      View root=activity.getWindow().getDecorView();
      assertNull(NativePlanningTest.find(root,"Start free run"));
      NativePlanningTest.click(activity,"Review recording");
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Review saved portion"));
      assertFalse(store.checkpoint().isEmpty());
    }
  }

  @Test public void holdTakesPriorityOverTodaysWorkout() {
    store.save(new PlanEngine.Config(4,2,12,5,LocalDate.now()));
    RuntimeEnvironment.getApplication().getSharedPreferences("rwun",0).edit().putBoolean("rest",true).commit();
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      var root=controller.get().getWindow().getDecorView();
      assertTrue(store.resting());
      assertNotNull(NativePlanningTest.find(root,"Review recovery"));
      assertNull(NativePlanningTest.find(root,"View workout"));
    }
  }

  @Test public void noPlanHomeShowsIconsAndActionsWithoutScrolling() throws Exception {
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      ScrollView scroll=layout(activity,360,780,"home-no-plan-compact");
      for(String title:new String[]{"Home","Plan","Calendar","Progress","Coach"})navigation(activity,title);
      assertTrue(navigation(activity,"Home").isSelected());
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Movement reminders"));
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free run"));
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free walk"));
      assertTrue("Home actions should fit at default font size",scroll.getChildAt(0).getHeight()<=scroll.getHeight());
    }
  }

  @Test public void homeExitsSetupAndSurvivesRecreation() throws Exception {
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      NativePlanningTest.click(activity,"Plan");
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"What are you training for?"));
      NativePlanningTest.click(activity,"Home");
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free walk"));
      controller.recreate();activity=controller.get();layout(activity,360,780,"home-after-recreation");
      assertTrue(navigation(activity,"Home").isSelected());
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Create my plan"));
      assertNull(store.config());
    }
  }

  @Test public void noPlanDestinationsReturnHomeWithoutToolbar() throws Exception {
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      for(String title:new String[]{"Calendar","Progress","Coach"}) {
        NativePlanningTest.click(activity,title);layout(activity,360,780,"no-plan-"+title.toLowerCase());
        assertTrue(navigation(activity,title).isSelected());
        NativePlanningTest.click(activity,"Home");
        assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free walk"));
      }
    }
  }

  @Test public void largeFontsKeepNavigationFixedAndActionsReachable() throws Exception {
    RuntimeEnvironment.setFontScale(1.6f);
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      ScrollView scroll=layout(activity,320,640,"home-large-font-small-screen");
      View home=navigation(activity,"Home");int[] before=new int[2];home.getLocationOnScreen(before);
      scroll.scrollTo(0,scroll.getChildAt(0).getHeight());
      int[] after=new int[2];home.getLocationOnScreen(after);assertArrayEquals(before,after);
      Rect visible=new Rect();
      assertTrue(NativePlanningTest.find(activity.getWindow().getDecorView(),"Movement reminders").getGlobalVisibleRect(visible));
      assertTrue(home.getGlobalVisibleRect(visible));
    } finally {RuntimeEnvironment.setFontScale(1f);}
  }

  @Test @Config(qualifiers="w320dp-h640dp-mdpi")
  public void compactHomeAtMaximumFontKeepsLabelsAndActionsReadable() throws Exception {
    RuntimeEnvironment.setFontScale(2f);
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      layout(activity,320,640,"home-compact-max-font");
      for(String destination:new String[]{"Home","Plan","Calendar","Progress","Coach"}) {
        ViewGroup item=(ViewGroup)navigation(activity,destination);
        TextView label=(TextView)item.getChildAt(1);
        assertEquals(destination+" should fit on one line",1,label.getLineCount());
        assertEquals(destination.length(),label.getLayout().getLineEnd(0));
        for(int line=0;line<label.getLineCount();line++) {
          assertEquals(destination+" must not be ellipsized",0,label.getLayout().getEllipsisCount(line));
        }
      }
      View run=NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free run");
      View walk=NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free walk");
      assertTrue("Free actions should stack when both labels cannot fit",run.getBottom()<=walk.getTop());
      for(View action:new View[]{run,walk}){
        assertTrue(action.getHeight()>=48);
        action.requestRectangleOnScreen(new Rect(0,0,action.getWidth(),action.getHeight()),true);
        Rect visible=new Rect();
        assertTrue(action.getGlobalVisibleRect(visible));
        assertEquals(action.getHeight(),visible.height());
      }
      layout(activity,320,640,"home-compact-max-font-actions");
    } finally {RuntimeEnvironment.setFontScale(1f);}
  }

  @Test @Config(sdk=28,qualifiers="w360dp-h780dp-mdpi")
  @GraphicsMode(GraphicsMode.Mode.LEGACY)
  public void homeStacksActionsAtTheAvailableWidth() {
    store.save(new PlanEngine.Config(8,3,12,5,LocalDate.now()));
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      View root=activity.getWindow().getDecorView();
      // The content can have less width than the configuration reports, for example with insets.
      root.measure(View.MeasureSpec.makeMeasureSpec(180,View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(780,View.MeasureSpec.EXACTLY));
      root.layout(0,0,180,780);
      TextView run=NativePlanningTest.find(root,"Start free run");
      TextView walk=NativePlanningTest.find(root,"Start free walk");
      assertTrue("Free actions should stack when the measured width is tight",run.getBottom()<=walk.getTop());
      assertEquals("Free run should fit on one line",1,run.getLineCount());
      assertEquals("Free walk should fit on one line",1,walk.getLineCount());
    }
  }

  @Test public void activeHomeShowsWorkoutBeforeFreeActivities() throws Exception {
    store.save(new PlanEngine.Config(8,3,12,5,LocalDate.now()));
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      layout(activity,360,780,"active-home-priority");
      View root=activity.getWindow().getDecorView();
      View workout=NativePlanningTest.find(root,"View workout");
      View freeRun=NativePlanningTest.find(root,"Start free run");
      assertNotNull(workout);
      assertNotNull(freeRun);
      int[] workoutLocation=new int[2],freeRunLocation=new int[2];
      workout.getLocationOnScreen(workoutLocation);
      freeRun.getLocationOnScreen(freeRunLocation);
      assertTrue("The scheduled workout should come before free activity",
          workoutLocation[1]<freeRunLocation[1]);
    }
  }

  @Test public void calendarWithoutPlanOpensPlanCreation() throws Exception {
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();
      NativePlanningTest.click(activity,"Calendar");
      layout(activity,360,780,"calendar-without-plan");
      NativePlanningTest.click(activity,"Create my plan");
      Intent intent=Shadows.shadowOf(activity).getNextStartedActivityForResult().intent;
      assertEquals(RacePlanActivity.class.getName(),intent.getComponent().getClassName());
    }
  }

  @Test public void existingPlanHubFitsAndHomePreservesPlan() throws Exception {
    store.save(new PlanEngine.Config(8,3,12,5,LocalDate.now()));
    String planId=store.planId();
    try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
      MainActivity activity=controller.get();NativePlanningTest.click(activity,"Plan");
      ScrollView scroll=layout(activity,360,780,"plan-hub-compact");
      assertTrue("Plan hub actions should fit",scroll.getChildAt(0).getHeight()<=scroll.getHeight());
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Continue plan"));
      NativePlanningTest.click(activity,"Home");
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Your training, today."));
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free run"));
      assertNotNull(NativePlanningTest.find(activity.getWindow().getDecorView(),"Start free walk"));
      assertEquals(planId,store.planId());
    }
  }
}
