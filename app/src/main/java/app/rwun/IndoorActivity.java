package app.rwun;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Walking-pad and treadmill setup, timer, review and receipt. */
public final class IndoorActivity extends Activity {
 private final RecoveryPrompt recoveryPrompt=new RecoveryPrompt();
 private final UiKit.Palette p=new UiKit.Palette(true);
 private final Handler handler=new Handler(Looper.getMainLooper());
 private RunStore store;
 private LinearLayout body,controls;
 private CheckBox setupSteps;
 private TextView timer,phase,status,distanceValue,stepCount,stepStatus;
 private Button distanceStep;
 private AlertDialog reviewDialog;
 private boolean renderedPaused,selectedSteps=true;
 private int countdown,selectedGoal;
 private long lastSave;
 private String selectedKind="Walk",receiptId="";
 private String formKm="",formEffort="4",formFatigue="2";
 private int formManageable,formHelpful;
 private boolean formPain,formEstimate=true,formCalibration;

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  store=new RunStore(this);
  selectedGoal=getIntent().getIntExtra("goal",0);
  if("Run".equals(getIntent().getStringExtra("kind")))selectedKind="Run";
  if(state!=null){
   receiptId=state.getString("receiptId","");
   formKm=state.getString("km","");
   formEffort=state.getString("effort","4");
   formFatigue=state.getString("fatigue","2");
   formPain=state.getBoolean("pain");
   formEstimate=state.getBoolean("estimate",true);
   formCalibration=state.getBoolean("calibration");
   formManageable=state.getInt("manageable");
   formHelpful=state.getInt("helpful");
   selectedKind=state.getString("kind","Walk");
   selectedGoal=state.getInt("goal",0);
   selectedSteps=state.getBoolean("steps",true);
  }
  consumeFinishIntent();
 }

 @Override protected void onStart(){
  super.onStart();
  try{
   IndoorState.snapshot(this);
   IndoorCoaching.catchUp(this);
  }catch(Exception e){RecordingDiagnostics.error(this,"indoor_open_failed");}
  show();
  handler.post(tick);
  Reminders.sessionNotification(this);
  IndoorStepService.sync(this);
  reopenReview();
 }

 @Override protected void onStop(){
  handler.removeCallbacksAndMessages(null);
  countdown=0;
  try{IndoorState.snapshot(this);}catch(Exception e){RecordingDiagnostics.error(this,"indoor_snapshot_failed");}
  super.onStop();
 }

 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);
  setIntent(intent);
  if(IndoorState.active(this)!=null)receiptId="";
  consumeFinishIntent();
  show();
  reopenReview();
 }

 private void reopenReview(){
  JSONObject active=IndoorState.active(this);
  if(active!=null&&active.optBoolean("reviewPending")){
   try{saveForm();}catch(Exception e){clearReview(active.optString("id"));status(UserErrors.message(e));}
  }
 }

 private void consumeFinishIntent(){
  String expected=getIntent().getStringExtra("finishSession");
  if(expected==null)return;
  getIntent().removeExtra("finishSession");
  try{
   if(!retireSavedCheckpoint(expected))IndoorState.finishForReview(this,expected);
  }catch(Exception e){RecordingDiagnostics.error(this,"indoor_finish_review_failed");}
 }

 private void clearReview(String expected){
  try{
   synchronized(RunStore.LOCK){
    JSONObject data=store.v103(),active=data.optJSONObject("activeIndoor");
    if(active!=null&&expected.equals(active.optString("id"))){
     active.put("reviewPending",false);
     store.v103(data);
    }
   }
  }catch(Exception e){RecordingDiagnostics.error(this,"indoor_review_save_failed");}
 }

 private void finishAndReview(String expected){
  try{
   if(retireSavedCheckpoint(expected)){show();return;}
   if(IndoorState.finishForReview(this,expected)){show();saveForm();}
   else status("Record at least one second before saving");
  }catch(Exception e){clearReview(expected);status(UserErrors.message(e));}
 }

 @Override protected void onSaveInstanceState(Bundle out){
  super.onSaveInstanceState(out);
  out.putString("receiptId",receiptId);
  out.putString("km",formKm);
  out.putString("effort",formEffort);
  out.putString("fatigue",formFatigue);
  out.putBoolean("pain",formPain);
  out.putBoolean("estimate",formEstimate);
  out.putBoolean("calibration",formCalibration);
  out.putInt("manageable",formManageable);
  out.putInt("helpful",formHelpful);
  out.putString("kind",selectedKind);
  out.putInt("goal",selectedGoal);
  out.putBoolean("steps",selectedSteps);
 }
 private void show(){
  LinearLayout root=new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);
  root.setBackgroundColor(p.background);
  root.setOnApplyWindowInsetsListener((v,i)->{
   v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
   return i.consumeSystemWindowInsets();
  });
  LinearLayout bar=new LinearLayout(this);
  bar.setGravity(Gravity.CENTER_VERTICAL);
  bar.setPadding(dp(8),0,dp(12),0);
  bar.addView(UiKit.iconButton(this,p,R.drawable.ic_arrow_back,"Back",this::finish),new LinearLayout.LayoutParams(dp(48),dp(48)));
  bar.addView(UiKit.label(this,"Indoors",19,p.ink,true));
  root.addView(bar);
  ScrollView scroll=new ScrollView(this);
  body=new LinearLayout(this);
  body.setOrientation(LinearLayout.VERTICAL);
  body.setPadding(dp(20),dp(4),dp(20),dp(8));
  scroll.addView(body);
  root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  controls=new LinearLayout(this);
  controls.setOrientation(LinearLayout.VERTICAL);
  controls.setPadding(dp(20),0,dp(20),dp(6));
  status=UiKit.status(this,p);
  controls.addView(status);
  root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
  setupSteps=null;
  timer=phase=distanceValue=stepCount=stepStatus=null;
  distanceStep=null;
  setContentView(root);
  try{
   JSONObject active=IndoorState.active(this);
   if(active!=null&&retireSavedCheckpoint(active.optString("id")))active=null;
   JSONObject saved=savedActivity(receiptId);
   if(active!=null)recording(active);
   else if(saved!=null)receipt(saved);
   else ready();
  }catch(Exception e){status(UserErrors.message(e));}
 }
 private int dp(int n){return UiKit.dp(this,n);}private TextView text(String s,int size){TextView v=UiKit.label(this,s,size,p.ink,size>=20);body.addView(v);return v;}private Button button(String label,Runnable r){return UiKit.action(this,p,label,()->{try{r.run();}catch(Exception e){status(UserErrors.message(e));}});}
 private void status(String message){if(status==null)return;status.setText(message);status.setVisibility(message==null||message.isBlank()?View.GONE:View.VISIBLE);}
 private LinearLayout card(){LinearLayout card=UiKit.card(this,p);body.addView(card);return card;}
 private TextView cardText(LinearLayout card,String value,int size,int color,boolean medium){TextView label=UiKit.label(this,value,size,color,medium);card.addView(label);return label;}
 private void sourceChip(String label){TextView chip=UiKit.label(this,label,12,p.primary,true);chip.setAllCaps(true);chip.setPadding(dp(10),dp(6),dp(10),dp(6));chip.setBackground(UiKit.shape(this,p.tonal,12));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.setMargins(0,dp(6),0,0);chip.setLayoutParams(lp);body.addView(chip);}
 private void quietAction(String label,boolean dangerous,Runnable run){body.addView(UiKit.quietAction(this,p,label,dangerous,()->{try{run.run();}catch(Exception e){status(UserErrors.message(e));}}));}
 private Spinner spinner(String label,List<String> items){
  TextView name=text(label,14);
  Spinner view=new Spinner(this);
  view.setId(View.generateViewId());
  name.setLabelFor(view.getId());
  view.setMinimumHeight(dp(48));
  view.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,items));
  body.addView(view);
  return view;
 }
 private String workoutName(String planned){
  if(planned==null||planned.isEmpty())return "";
  int beginner=BeginnerProgramme.stageFromId(planned);
  if(beginner>=0)return "Beginner run / walk · Stage "+(beginner+1);
  String plan=store.planId();
  return store.plannedSessions().stream()
      .filter(session->(plan+":"+session.id()).equals(planned))
      .findFirst().map(PlanEngine.Session::title).orElse("Previous planned workout");
 }
 private void ready(){
  text("Walking pad & treadmill",24);
  String planned=getIntent().getStringExtra("planned");
  int beginner=BeginnerProgramme.stageFromId(planned);
  if(planned!=null)text(workoutName(planned),18);
  Spinner kind=spinner("Session",List.of("Walk","Run"));
  kind.setSelection(planned!=null||selectedKind.equals("Run")?1:0);
  kind.setEnabled(planned==null);
  kind.setOnItemSelectedListener(answerListener(i->selectedKind=i==0?"Walk":"Run"));
  int[] minutes=java.util.stream.IntStream.concat(java.util.stream.IntStream.of(0),java.util.stream.IntStream.rangeClosed(3,60)).toArray();
  Spinner goal=spinner("Time goal",beginner>=0
      ?List.of(BeginnerProgramme.duration(BeginnerProgramme.totalSeconds(beginner)))
      :Arrays.stream(minutes).mapToObj(n->n==0?"No time goal":n+" minutes").collect(java.util.stream.Collectors.toList()));
  if(beginner>=0)goal.setEnabled(false);
  else{
   for(int i=0;i<minutes.length;i++)if(minutes[i]==selectedGoal)goal.setSelection(i);
   goal.setOnItemSelectedListener(answerListener(i->selectedGoal=minutes[i]));
  }
  boolean available=IndoorStepService.available(this);
  setupSteps=new CheckBox(this);
  setupSteps.setText("Count phone steps · carry phone in pocket");
  setupSteps.setTextColor(p.ink);
  setupSteps.setMinimumHeight(dp(48));
  setupSteps.setChecked(selectedSteps&&available);
  setupSteps.setEnabled(available);
  setupSteps.setOnCheckedChangeListener((button,on)->selectedSteps=on);
  body.addView(setupSteps);
  cardText(body,available?"Carry your phone to estimate distance. You can enter the machine distance later."
      :"This phone has no step counter. You can record time and enter machine distance later.",14,p.muted,false);
  quietAction("How distance works",false,()->distanceHelp(available));
  timer=cardText(controls,"",22,p.ink,true);
  timer.setVisibility(View.GONE);
  controls.addView(button("Start indoor session",()->{
   if(countdown>0)return;
   selectedKind=kind.getSelectedItem().toString();
   selectedGoal=beginner>=0?(BeginnerProgramme.totalSeconds(beginner)+59)/60:minutes[goal.getSelectedItemPosition()];
   selectedSteps=setupSteps.isChecked();
   if(store.resting()||store.indoorPending()||!store.checkpoint().isEmpty())
    throw new IllegalStateException("Review your recovery hold or pending recording first");
   requestStart();
  }));
 }
 private void distanceHelp(boolean sensorAvailable){
  AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("How distance works")
      .setMessage("Phone steps estimate distance without GPS. Walking starts at about 0.70 m per step. A running estimate needs calibration. Carry your phone throughout the session. A machine distance entered at review replaces the estimate.")
      .setPositiveButton("Done",null);
  if(sensorAvailable)dialog.setNeutralButton("Calibrate step length",(d,w)->calibrate());
  dialog.show();
 }
 @Override protected void onDestroy(){
  recoveryPrompt.close();
  if(reviewDialog!=null)reviewDialog.dismiss();
  super.onDestroy();
 }
 private void requestStart(){recoveryPrompt.beforeStart(this,this::requestReviewedStart);}
 private void requestReviewedStart(){
  if(countdown>0||setupSteps==null)return;
  if(selectedSteps&&!IndoorStepService.permitted(this)&&Build.VERSION.SDK_INT>=29){
   requestPermissions(new String[]{android.Manifest.permission.ACTIVITY_RECOGNITION},104);
   return;
  }
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
   requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},103);
   return;
  }
  beginCountdown(selectedKind,selectedGoal);
 }
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result){
  super.onRequestPermissionsResult(request,permissions,result);
  if(request==104){
   if(IndoorStepService.permitted(this)){requestReviewedStart();return;}
   new AlertDialog.Builder(this).setTitle("Physical activity permission denied")
       .setMessage("You can record a timer and enter machine distance afterward.")
       .setNegativeButton("Keep editing",null).setPositiveButton("Record time only",(d,w)->{
        selectedSteps=false;
        if(setupSteps!=null)setupSteps.setChecked(false);
        requestReviewedStart();
       }).show();
  }else if(request==103)beginCountdown(selectedKind,selectedGoal);
 }
 private void calibrate(){LinearLayout f=new LinearLayout(this);f.setOrientation(LinearLayout.VERTICAL);EditText distance=entry(f,"Known machine distance · km",""),count=entry(f,"Detected steps over that same distance · minimum 100","");Spinner type=new Spinner(this);type.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,List.of("Walk","Run")));f.addView(type);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Your step length").setMessage("Use a steady session with the phone carried on your body. One step, not a two-step stride. Calibration applies to future sessions.").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.setOnShowListener(x->dialog.getButton(-1).setOnClickListener(v->{try{String kind=type.getSelectedItem().toString();double length=StepEstimate.length(Double.parseDouble(distance.getText().toString()),Long.parseLong(count.getText().toString()),kind);synchronized(RunStore.LOCK){JSONObject d=store.v103(),lengths=d.optJSONObject("stepLengths");if(lengths==null)lengths=new JSONObject();lengths.put(kind,length);d.put("stepLengths",lengths);store.v103(d);}dialog.dismiss();status(String.format(Locale.ROOT,"%s step length saved: %.2f m · applies to future sessions",kind,length));}catch(Exception e){Toast.makeText(this,UserErrors.message(e),Toast.LENGTH_LONG).show();}}));dialog.show();}
 private void beginCountdown(String kind,int goal){
  if(countdown>0||setupSteps==null)return;
  String planned=getIntent().getStringExtra("planned");
  boolean phoneSteps=selectedSteps;
  countdown=3;
  timer.setText("3");
  timer.setVisibility(View.VISIBLE);
  handler.postDelayed(new Runnable(){
   @Override public void run(){
    if(--countdown>0){
     timer.setText(Integer.toString(countdown));
     handler.postDelayed(this,1000);
     return;
    }
    try{
     IndoorState.start(IndoorActivity.this,kind,goal,planned,phoneSteps);
     show();
    }catch(Exception e){
     timer.setVisibility(View.GONE);
     status(UserErrors.message(e));
    }
   }
  },1000);
 }
 private void recording(JSONObject a)throws Exception{
  String expected=a.getString("id");
  IndoorClock clock=V103Data.clock(a);
  renderedPaused=clock.paused();
  boolean recovery=clock.interrupted()&&clock.paused();
  text(a.getString("kind").equals("Walk")?"Your walking-pad walk":"Your indoor run",24);
  if(recovery){
   text("Recording interrupted",18);
   text("The last saved portion is available. Time and steps after that checkpoint could not be recovered.",14);
  }
  sourceChip(a.optBoolean("phoneSteps")?"Phone steps · No GPS":"Time only · No GPS");
  LinearLayout metrics=card();
  cardText(metrics,"Estimated distance",12,p.muted,true).setAllCaps(true);
  distanceValue=cardText(metrics,"—",32,p.ink,true);
  cardText(metrics,"Duration",12,p.muted,true).setAllCaps(true);
  timer=cardText(metrics,"",28,p.ink,true);
  phase=cardText(metrics,"",15,p.ink,true);
  phase.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  if(a.optBoolean("phoneSteps")){
   stepStatus=cardText(metrics,"",14,p.muted,false);
   stepStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  }
  WorkoutFactory.Workout workout=definition(a);
  if(workout!=null){
   text(workoutName(a.optString("planned")),18);
   distanceStep=button("Mark current distance step done",this::advanceDistanceStep);
   body.addView(distanceStep);
  }
  if(clock.paused()&&store.resting())text("Recovery hold · you can review and save this recording.",14);
  Button toggle=button(clock.paused()?"Resume timer":"Pause timer",()->toggle(expected,clock.paused()));
  toggle.setEnabled(!clock.paused()||!store.resting());
  String reviewLabel=recovery?"Review saved portion":"Finish and review";
  Button review=UiKit.quietAction(this,p,reviewLabel,false,()->finishAndReview(expected));
  if(recovery){
   body.addView(toggle);
   controls.addView(review);
  }else controls.addView(UiKit.actionPair(this,toggle,review));
  if(a.optBoolean("phoneSteps"))stepCount=cardText(body,"",14,p.muted,false);
  quietAction("Recording diagnostics",false,()->new AlertDialog.Builder(this)
      .setTitle("Recording diagnostics").setMessage(RecordingDiagnostics.report(this)).setPositiveButton("Done",null).show());
  quietAction(recovery?"Discard unsaved recording":"Discard indoor session",true,
      ()->new AlertDialog.Builder(this).setTitle("Discard this indoor recording?")
          .setMessage("This permanently removes the unsaved recording.")
          .setNegativeButton("Keep",null).setPositiveButton("Discard",(d,w)->discard(expected)).show());
  update();
 }

 private void toggle(String expected,boolean wasPaused){
  try{
   synchronized(RunStore.LOCK){
    JSONObject active=IndoorState.active(this);
    if(active==null||!expected.equals(active.optString("id")))return;
    // A pause or finish from the notification may already have changed the state.
    if(V103Data.clock(active).paused()==wasPaused&&!active.optBoolean("reviewPending"))IndoorState.toggle(this);
   }
   show();
   if(phase!=null)phase.announceForAccessibility(phase.getText());
  }catch(Exception e){status(UserErrors.message(e));}
 }

 private void discard(String expected){
  try{
   synchronized(RunStore.LOCK){
    if(!retireSavedCheckpoint(expected)){
     JSONObject active=IndoorState.active(this);
     if(active!=null&&expected.equals(active.optString("id"))){
      IndoorState.clear(this);
      resetReviewDraft();
     }
    }
   }
   show();
  }catch(Exception e){status(UserErrors.message(e));}
 }

 private final Runnable tick=new Runnable(){
  @Override public void run(){
   if(IndoorState.active(IndoorActivity.this)!=null){
    try{
     if(SystemClock.elapsedRealtime()-lastSave>=5000){
      IndoorState.snapshot(IndoorActivity.this);
      lastSave=SystemClock.elapsedRealtime();
     }
     update();
    }catch(Exception e){status(UserErrors.message(e));}
   }
   handler.postDelayed(this,1000);
  }
 };

 private void update()throws Exception{
  JSONObject a=IndoorState.active(this);
  if(a==null||phase==null)return;
  IndoorCoaching.catchUp(this);
  a=IndoorState.active(this);
  if(a==null)return;
  IndoorClock clock=V103Data.clock(a);
  if(clock.paused()!=renderedPaused){show();return;}
  long seconds=clock.value(SystemClock.elapsedRealtime(),IndoorState.boot(this));
  long count=a.optLong("phoneStepCount");
  double estimate=StepEstimate.km(count,a.optDouble("length"));
  setChanged(distanceValue,estimate>0?String.format(Locale.ROOT,"~%.2f km",estimate):"—");
  setChanged(timer,duration(seconds));
  int beginner=BeginnerProgramme.stageFromId(a.optString("planned"));
  String goal=beginner>=0?BeginnerProgramme.duration(BeginnerProgramme.totalSeconds(beginner))+" session"
      :a.optInt("goal")==0?"Open-ended":a.getInt("goal")+" minute goal"+(seconds>=a.getInt("goal")*60L?" reached":"");
  String instruction=(clock.paused()?"Paused":"Recording time")+" · "+goal;
  if(stepStatus!=null){
   String warning=IndoorState.trackingWarning(this,a);
   stepStatus.setTextColor(!warning.isEmpty()||a.optBoolean("partialSteps")?p.danger:p.muted);
   setChanged(stepStatus,warning.isEmpty()?a.optString("stepStatus","Waiting for steps"):warning);
   setChanged(stepCount,count+" detected steps · "+(a.optBoolean("stepLengthCalibrated")?"personal calibration"
       :a.optDouble("length")>0?"starter estimate · 0.70 m per step":"calibration needed")
       +(a.optBoolean("partialSteps")?" · may be partial":""));
  }
  WorkoutFactory.Workout workout=definition(a);
  int step=a.optInt("step");
  boolean manual=false;
  if(workout!=null){
   if(step>=workout.steps().size())instruction+="\nWorkout steps complete. Finish and review when ready.";
   else{
    var current=workout.steps().get(step);
    instruction+="\n"+(step+1)+" / "+workout.steps().size()+" · "+current.title()+" · "+current.target();
    manual=current.seconds()==0&&!clock.paused();
   }
  }
  setChanged(phase,instruction);
  if(distanceStep!=null)distanceStep.setVisibility(manual?View.VISIBLE:View.GONE);
 }

 private static String duration(long seconds){
  return String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
 }
 private static void setChanged(TextView view,String value){
  if(!value.contentEquals(view.getText()))view.setText(value);
 }

 private WorkoutFactory.Workout definition(JSONObject a){return IndoorCoaching.definition(store,a);}
 private void advanceDistanceStep(){
  try{
   synchronized(RunStore.LOCK){
    JSONObject data=store.v103(),a=data.optJSONObject("activeIndoor");
    if(a==null||V103Data.clock(a).paused())return;
    var workout=definition(a);
    int step=a.optInt("step");
    if(workout==null||step>=workout.steps().size()||workout.steps().get(step).seconds()>0)return;
    a.put("step",step+1).put("stepStart",IndoorState.seconds(this));
    store.v103(data);
    IndoorStepService.sync(this);
   }
   update();
  }catch(Exception e){status(UserErrors.message(e));}
 }
 private EditText entry(LinearLayout form,String label,String value){TextView name=UiKit.label(this,label,14,p.ink,true);form.addView(name);EditText input=new EditText(this);input.setTextColor(p.ink);input.setInputType(8194);input.setText(value);input.setContentDescription(label);form.addView(input);return input;}
 private android.text.TextWatcher watch(Runnable r){return new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){r.run();}public void afterTextChanged(android.text.Editable e){}};}
 private Spinner reviewChoice(LinearLayout form,String label,int selected){form.addView(UiKit.label(this,label,15,p.ink,true));Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,List.of("Not answered","Yes","No")));s.setSelection(selected);form.addView(s);return s;}
 private AdapterView.OnItemSelectedListener answerListener(java.util.function.IntConsumer task){return new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int pos,long id){task.accept(pos);}public void onNothingSelected(AdapterView<?> a){}};}
 private JSONObject savedActivity(String id){
  if(id.isEmpty())return null;
  JSONArray rows=store.v103().optJSONArray("indoor");
  if(rows==null)return null;
  for(int i=rows.length()-1;i>=0;i--){
   JSONObject row=rows.optJSONObject(i);
   if(row!=null&&id.equals(row.optString("id")))return row;
  }
  return null;
 }

 private boolean retireSavedCheckpoint(String id){
  synchronized(RunStore.LOCK){
   if(savedActivity(id)==null)return false;
   JSONObject active=IndoorState.active(this);
   if(active!=null&&id.equals(active.optString("id")))IndoorState.clear(this);
   receiptId=id;
   return true;
  }
 }

 private void receipt(JSONObject row)throws Exception{
  String kind=row.getString("kind");
  text("Indoor "+kind.toLowerCase(Locale.ROOT)+" saved",24);
  LinearLayout summary=card();
  cardText(summary,row.isNull("km")?"Time only":String.format(Locale.ROOT,"%.2f km · %s",
      row.getDouble("km"),row.optString("distanceSource","Machine entered")),20,p.ink,true);
  long active=row.getLong("seconds"),start=row.optLong("startedAtWall"),end=row.optLong("endedAtWall");
  cardText(summary,"Active time · "+duration(active),16,p.ink,false);
  cardText(summary,start>0&&end>start?"Elapsed time · "+duration((end-start)/1000)
      :"Elapsed time unavailable",16,p.ink,false);
  String planned=row.optString("planned");
  if(!planned.isEmpty()){
   JSONObject matches=store.v103().optJSONObject("matches");
   boolean completed=matches!=null&&planned.equals(matches.optString("indoor:"+row.getString("id")));
   cardText(summary,"Linked workout · "+workoutName(planned),16,p.ink,true);
   if(BeginnerProgramme.stageFromId(planned)<0){
    cardText(summary,completed?"Planned workout completed":"No plan completion recorded for this activity",14,p.muted,false);
   }
  }
  controls.addView(button("View saved activity",()->openSavedActivity(row)));
  if(BeginnerProgramme.stageFromId(planned)>=0)quietAction("Return to voice coach",false,()->{
   startActivity(new Intent(this,VoiceCoachActivity.class));
   finish();
  });
 }

 private void openSavedActivity(JSONObject row){
  String id="indoor:"+row.optString("id");
  Intent history=new Intent(this,TrainingActivity.class);
  if(store.runs().stream().anyMatch(run->run.sessionId().equals(id)))history.putExtra("screen","review").putExtra("id",id);
  else history.putExtra("screen","indoorHistory");
  startActivity(history);
 }

 private void saveForm()throws Exception{
  if(reviewDialog!=null&&reviewDialog.isShowing())return;
  JSONObject a=IndoorState.active(this);
  if(a==null)return;
  String expected=a.getString("id");
  long seconds=IndoorState.seconds(this);
  if(seconds<1)throw new IllegalArgumentException("Record at least one second before saving");
  LinearLayout form=new LinearLayout(this);
  form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(dp(20),0,dp(20),0);
  EditText km=entry(form,"Machine distance in km · optional",formKm);
  EditText effort=entry(form,"Effort · 1–10",formEffort);
  EditText fatigue=entry(form,"Fatigue · 1–5",formFatigue);
  long detected=a.optLong("phoneStepCount");
  double estimated=StepEstimate.km(detected,a.optDouble("length"));
  CheckBox useEstimate=checkBox(estimated>0?String.format(Locale.ROOT,
      "Use phone-step estimate · %d steps · ~%.2f km%s",detected,estimated,a.optBoolean("partialSteps")?" · may be partial":"")
      :"Phone-step estimate unavailable",estimated>0&&formEstimate);
  useEstimate.setEnabled(estimated>0);
  useEstimate.setOnCheckedChangeListener((b,on)->formEstimate=on);
  form.addView(useEstimate);
  boolean eligible=detected>=100&&!a.optBoolean("partialSteps");
  CheckBox calibrate=checkBox("Calibrate future sessions from this machine distance and detected steps",eligible&&formCalibration);
  calibrate.setEnabled(eligible);
  calibrate.setOnCheckedChangeListener((b,on)->formCalibration=on);
  form.addView(calibrate);
  Spinner manageable=reviewChoice(form,"Was the session manageable?",formManageable);
  Spinner helpful=reviewChoice(form,"Were the voice cues helpful?",formHelpful);
  manageable.setOnItemSelectedListener(answerListener(v->formManageable=v));
  helpful.setOnItemSelectedListener(answerListener(v->formHelpful=v));
  CheckBox pain=checkBox("Pain or injury symptoms",formPain);
  form.addView(pain);
  km.addTextChangedListener(watch(()->formKm=km.getText().toString()));
  effort.addTextChangedListener(watch(()->formEffort=effort.getText().toString()));
  fatigue.addTextChangedListener(watch(()->formFatigue=fatigue.getText().toString()));
  pain.setOnCheckedChangeListener((b,on)->formPain=on);
  ScrollView scroll=new ScrollView(this);
  scroll.addView(form);
  AlertDialog dialog=new AlertDialog.Builder(this)
      .setTitle("Review your "+a.getString("kind").toLowerCase(Locale.ROOT)).setView(scroll)
      .setNegativeButton("Keep paused",(d,w)->clearReview(expected)).setPositiveButton("Save session",null).create();
  reviewDialog=dialog;
  dialog.setOnDismissListener(d->{if(reviewDialog==dialog)reviewDialog=null;});
  dialog.setOnCancelListener(d->clearReview(expected));
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{
    String entered=km.getText().toString().trim();
    Double machineKm=entered.isEmpty()?null:Double.valueOf(entered);
    boolean saveEstimate=useEstimate.isChecked()&&estimated>0;
    Object distance=machineKm!=null?machineKm:saveEstimate?Double.valueOf(estimated):JSONObject.NULL;
    String source=machineKm!=null?"Machine entered":saveEstimate?"Phone steps estimate":"Time only";
    JSONObject row=new JSONObject().put("id",expected).put("kind",a.getString("kind"))
        .put("date",a.getString("date")).put("seconds",seconds).put("km",distance).put("distanceSource",source)
        .put("phoneSteps",detected).put("stepLength",a.optDouble("length",0))
        .put("stepLengthCalibrated",a.optBoolean("stepLengthCalibrated")).put("partialSteps",a.optBoolean("partialSteps"))
        .put("effort",Integer.parseInt(effort.getText().toString())).put("fatigue",Integer.parseInt(fatigue.getText().toString()))
        .put("pain",pain.isChecked()).put("ended",System.currentTimeMillis()).put("startedAtWall",a.optLong("startedAtWall"))
        .put("endedAtWall",a.optLong("pausedAtWall")).put("planned",a.optString("planned")).put("stepsDone",a.optInt("step"));
    double calibration=calibrate.isChecked()&&machineKm!=null?StepEstimate.length(machineKm,detected,a.getString("kind")):0;
    var workout=definition(a);
    JSONObject reflection=new JSONObject().put("stage",BeginnerProgramme.stageFromId(a.optString("planned")))
        .put("complete",workout!=null&&a.optInt("step")>=workout.steps().size());
    if(manageable.getSelectedItemPosition()>0)reflection.put("manageable",manageable.getSelectedItemPosition()==1);
    if(helpful.getSelectedItemPosition()>0)reflection.put("helpful",helpful.getSelectedItemPosition()==1);
    store.finishIndoor(row,calibration,reflection);
   }catch(Exception e){
    Toast.makeText(this,UserErrors.message(e),Toast.LENGTH_LONG).show();
    return;
   }
   receiptId=expected;
   resetReviewDraft();
   dialog.dismiss();
   show();
   IndoorStepService.sync(this);
   getSystemService(NotificationManager.class).cancel(1030);
   Reminders.schedule(this);
  }));
  dialog.show();
 }

 private void resetReviewDraft(){
  formKm="";
  formEffort="4";
  formFatigue="2";
  formManageable=0;
  formHelpful=0;
  formPain=false;
  formEstimate=true;
  formCalibration=false;
 }

 private CheckBox checkBox(String title,boolean checked){
  CheckBox checkBox=new CheckBox(this);
  checkBox.setText(title);
  checkBox.setTextColor(p.ink);
  checkBox.setChecked(checked);
  return checkBox;
 }
}
