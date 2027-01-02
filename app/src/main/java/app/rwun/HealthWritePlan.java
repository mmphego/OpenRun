package app.rwun;
import android.content.Context;import java.time.*;import java.util.*;import org.json.*;
/** Reviewed original recording; calendar dates never become invented recording timestamps. */
record HealthWritePlan(String id,String title,boolean walking,boolean indoor,Instant start,Instant end,long activeSeconds,Double km,String distanceSource){
 HealthWritePlan {long elapsed=Duration.between(start,end).getSeconds();if(id.isBlank()||id.length()>210||!end.isAfter(start)||start.toEpochMilli()<=0||end.isAfter(Instant.now().plusSeconds(5))||elapsed>7*86400||activeSeconds<1||activeSeconds>180000||activeSeconds>elapsed+1)throw new IllegalArgumentException("This recording has no reliable start/end timestamps for Health Connect.");if(km!=null&&(!Double.isFinite(km)||km<=0||km>250))throw new IllegalArgumentException("This recording has no valid distance for export.");}
 String fingerprint(){return RaceData.digest(id+"|"+title+"|"+walking+"|"+indoor+"|"+start+"|"+end+"|"+activeSeconds+"|"+km+"|"+distanceSource);}
 String summary(){return title+"\n"+start+" to "+end+" (UTC)\n"+activeSeconds/60+"m "+activeSeconds%60+"s active · "+Duration.between(start,end).getSeconds()/60+"m elapsed, including pauses\n"+(km==null?"Time only · no distance record will be written":PlanEngine.distance(km)+" · "+distanceSource)+"\n\nWrites an exercise session"+(km==null?".":" and distance.")+" Routes, heart-rate samples, steps and training feedback are not written. Repeating updates the same records. Removing local history does not delete Health Connect records.";}
 static List<HealthWritePlan> available(Context c,RunStore store){
  List<HealthWritePlan> out=new ArrayList<>();
  JSONObject data=store.v103(),origins=data.optJSONObject("importOrigins");
  for(var run:store.runs())add(out,()->gpsRun(c,origins,run));
  JSONArray walks=WalkData.outdoor(data);
  for(int i=0;i<walks.length();i++){
   JSONObject walk=walks.optJSONObject(i);
   if(walk!=null)add(out,()->gpsWalk(c,origins,walk));
  }
  JSONArray indoor=data.optJSONArray("indoor");
  if(indoor!=null)for(int i=0;i<indoor.length();i++){
   JSONObject row=indoor.optJSONObject(i);
   if(row!=null)add(out,()->indoor(row));
  }
  out.sort(Comparator.comparing(HealthWritePlan::start).reversed());
  return List.copyOf(out);
 }

 static HealthWritePlan find(Context c,RunStore store,String id){
  JSONObject data=store.v103(),origins=data.optJSONObject("importOrigins");
  if(id.startsWith("indoor:")){
   JSONArray rows=data.optJSONArray("indoor");
   if(rows!=null)for(int i=0;i<rows.length();i++){
    JSONObject row=rows.optJSONObject(i);
    if(row!=null&&id.equals("indoor:"+row.optString("id")))return indoor(row);
   }
  }else{
   for(var run:store.runs())if(run.sessionId().equals(id))return gpsRun(c,origins,run);
   JSONArray walks=WalkData.outdoor(data);
   for(int i=0;i<walks.length();i++){
    JSONObject walk=walks.optJSONObject(i);
    if(walk!=null&&id.equals(walk.optString("id")))return gpsWalk(c,origins,walk);
   }
  }
  throw new IllegalArgumentException("This recording is no longer available. Choose another activity.");
 }

 private static HealthWritePlan gpsRun(Context c,JSONObject origins,RunStore.Run run){
  return gps(c,origins,run.sessionId(),false,run.source(),"GPS",run.routeFile(),run.km(),run.seconds());
 }

 private static HealthWritePlan gpsWalk(Context c,JSONObject origins,JSONObject walk){
  String source=walk.optString("source");
  String distanceSource=source.equals("Manual walk distance")?"Manually corrected distance":"GPS";
  return gps(c,origins,walk.optString("id"),true,walk.optString("recordedSource",source),
      distanceSource,walk.optString("route"),walk.optDouble("km"),walk.optLong("seconds"));
 }

 private static HealthWritePlan gps(Context c,JSONObject origins,String id,boolean walking,
     String source,String distanceSource,String route,double km,long seconds){
  JSONObject origin=origins==null?null:origins.optJSONObject(id);
  // Older originals predate origin metadata. An explicit provider takes precedence.
  boolean original=origin==null?source.equals("GPS")||source.equals("Recovered GPS")
      :origin.optString("provider").equals("OpenRun GPS")&&origin.optString("externalId").equals(id);
  if(!original)throw new IllegalArgumentException("Only original OpenRun recordings can be written; imported activities are excluded.");

  long begun=origin==null?0:origin.optLong("started");
  long ended=origin==null?0:origin.optLong("ended");
  if(begun<=0||ended<=begun){
   try{
    var points=TrackingService.readRoute(c,route);
    if(points.size()<2)throw new IllegalArgumentException("This recording has no usable timestamped route.");
    begun=points.get(0).time();
    ended=points.get(points.size()-1).time();
   }catch(IllegalArgumentException e){
    throw e;
   }catch(Exception e){
    throw new IllegalArgumentException("The saved route could not be read. Local history is unchanged.",e);
   }
  }
  return new HealthWritePlan(id,walking?"OpenRun · Outdoor walk":"OpenRun · Outdoor run",walking,false,
      Instant.ofEpochMilli(begun),Instant.ofEpochMilli(ended),seconds,km>0?km:null,distanceSource);
 }
 private static HealthWritePlan indoor(JSONObject r){boolean walk=r.optString("kind").equals("Walk");if(!walk&&!r.optString("kind").equals("Run"))throw new IllegalArgumentException("Unsupported activity type");return new HealthWritePlan("indoor:"+r.optString("id"),walk?"OpenRun · Indoor walk":"OpenRun · Treadmill run",walk,true,Instant.ofEpochMilli(r.optLong("startedAtWall")),Instant.ofEpochMilli(r.optLong("endedAtWall")),r.optLong("seconds"),r.isNull("km")?null:r.optDouble("km"),r.optString("distanceSource","Machine entered"));}
 private interface Loader{HealthWritePlan get();}private static void add(List<HealthWritePlan> out,Loader loader){try{out.add(loader.get());}catch(IllegalArgumentException unusable){/* Keep older records local without fabricating times. */}}
}
