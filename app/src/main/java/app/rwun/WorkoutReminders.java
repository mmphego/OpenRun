package app.rwun;

import android.app.*;
import android.content.*;
import android.net.Uri;
import java.time.*;
import org.json.*;

/** One inexact alarm for the next eligible occurrence. Every action checks its dated key again. */
final class WorkoutReminders {
    static final String LATER = "app.rwun.WORKOUT_LATER";
    static final int POST = 1032;
    private static final String CHANNEL = "workouts";

    static String ticket(RunStore store, PlanEngine.Session session) {
        return store.planId() + ":" + session.id() + "@" + session.date();
    }

    static PlanEngine.Session resolve(Context context, String ticket, LocalDate day) {
        RunStore store = new RunStore(context);
        JSONObject prefs = store.v103().optJSONObject("reminders");
        if (prefs == null || !prefs.optBoolean("workouts") || store.config() == null ||
                store.planPaused() || store.resting() || !store.checkpoint().isEmpty() ||
                store.v103().optJSONObject("activeIndoor") != null || !Reminders.channelAllowed(context, CHANNEL)) return null;
        for (var session : store.plannedSessions()) {
            String key = store.planId() + ":" + session.id();
            if (session.date().equals(day) && ticket(store, session).equals(ticket) &&
                    !store.skipped(key) && !store.completed(key)) return session;
        }
        return null;
    }

    static PendingIntent action(Context context, String ticket, String action) {
        Uri data = new Uri.Builder().scheme("openrun").authority("workout").appendPath(ticket).appendPath(action).build();
        boolean later = LATER.equals(action);
        Intent intent = new Intent(context, later ? Reminders.class : MainActivity.class)
                .setAction(action).setData(data).putExtra("workoutTicket", ticket);
        if (later) return PendingIntent.getBroadcast(context, POST, intent, PendingIntent.FLAG_IMMUTABLE);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, POST, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private static boolean delivered(JSONObject prefs,String ticket){
        JSONObject sent=prefs.optJSONObject("delivered");
        return ticket.equals(prefs.optString("postedTicket")) || sent!=null && sent.has(ticket);
    }

    static void schedule(Context c, ZonedDateTime now) throws Exception {
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        PendingIntent alarm = Reminders.alarm(c, Reminders.WORKOUT, POST);
        alarms.cancel(alarm);
        RunStore store = new RunStore(c);
        JSONObject prefs = store.v103().optJSONObject("reminders");
        if (prefs == null){c.getSystemService(NotificationManager.class).cancel(POST);return;}
        if (resolve(c, prefs.optString("postedTicket"), now.toLocalDate()) == null)
            c.getSystemService(NotificationManager.class).cancel(POST);
        if (store.config() == null || !prefs.optBoolean("workouts") || store.resting() || store.planPaused() || store.indoorPending() || !store.checkpoint().isEmpty() ||
                !Reminders.channelAllowed(c, CHANNEL)) return;
        int minute = V103Data.plan(prefs).workoutMinute();
        long next = Long.MAX_VALUE;
        String nextTicket=null;
        long nowMs=now.toInstant().toEpochMilli();
        for (var session : store.plannedSessions()) {
            String key = store.planId()+":"+session.id();
            if (store.completed(key) || store.skipped(key)) continue;
            String ticket = ticket(store,session);
            long at = session.date().atTime(minute/60,minute%60).atZone(now.getZone()).toInstant().toEpochMilli();
            if (delivered(prefs,ticket)){
                if(!ticket.equals(prefs.optString("postedTicket")) || !session.date().equals(now.toLocalDate()) || prefs.optLong("laterAt")==0)continue;
                at=Math.max(nowMs+1000,prefs.optLong("laterAt"));
            }else if(at<=nowMs){
                if(!session.date().equals(now.toLocalDate()) || nowMs-at>120*60_000L)continue;
                at=nowMs+1000;
            }
            if(at<next){next=at;nextTicket=ticket;}
        }
        if (nextTicket!=null){
            Intent intent=new Intent(c,Reminders.class).setAction(Reminders.WORKOUT).putExtra("expectedWorkout",nextTicket);
            alarm=PendingIntent.getBroadcast(c,POST,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm);
        }
    }

    static void receive(Context c, Intent intent, ZonedDateTime now) throws Exception {
        synchronized (RunStore.LOCK) {
            RunStore store = new RunStore(c);
            JSONObject data = store.v103(), prefs = data.optJSONObject("reminders");
            if (prefs == null || store.config() == null) return;
            LocalDate day = now.toLocalDate();
            if (LATER.equals(intent.getAction())) {
                String ticket = intent.getStringExtra("workoutTicket");
                if (resolve(c,ticket,day) == null || !ticket.equals(prefs.optString("postedTicket")) ||
                        prefs.optBoolean("laterUsed") || !now.plusMinutes(30).toLocalDate().equals(day)) return;
                prefs.put("laterUsed",true).put("laterAt",now.plusMinutes(30).toInstant().toEpochMilli());
                store.v103(data);
                c.getSystemService(NotificationManager.class).cancel(POST);
                return;
            }
            for (var session : store.plannedSessions()) {
                String ticket = ticket(store,session);
                if (!session.date().equals(day) || resolve(c,ticket,day) == null) continue;
                if(intent.hasExtra("expectedWorkout") && !ticket.equals(intent.getStringExtra("expectedWorkout")))continue;
                boolean repeat = ticket.equals(prefs.optString("postedTicket"));
                if(!repeat && delivered(prefs,ticket))continue;
                long later = prefs.optLong("laterAt");
                int delay = now.getHour()*60+now.getMinute()-V103Data.plan(prefs).workoutMinute();
                if (repeat ? later == 0 || now.toInstant().toEpochMilli()<later : delay<0 || delay>120) continue;
                var view = action(c,ticket,"view");
                Notification.Builder b = new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_directions_run)
                        .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentTitle(session.title())
                        .setContentText("Today · "+plannedTarget(session,store.profile())).setContentIntent(view)
                        .addAction(new Notification.Action.Builder(null,"View workout",view).build())
                        .addAction(new Notification.Action.Builder(null,"Reschedule workout",action(c,ticket,"move")).build());
                if (!repeat && now.plusMinutes(30).toLocalDate().equals(day))
                    b.addAction(new Notification.Action.Builder(null,"Remind me later",action(c,ticket,LATER)).build());
                c.getSystemService(NotificationManager.class).notify(POST,b.build());
                JSONObject sent=prefs.optJSONObject("delivered");
                if(sent==null || !store.planId().equals(prefs.optString("deliveryPlan")))sent=new JSONObject();
                // Only dates that can still be the local day after a zone change need deduplication.
                for(String old:V1State.keys(sent))if(sent.optLong(old)<day.minusDays(2).toEpochDay())sent.remove(old);
                sent.put(ticket,day.toEpochDay());
                prefs.put("deliveryPlan",store.planId()).put("delivered",sent);
                prefs.put("postedTicket",ticket).put("laterUsed",repeat).remove("laterAt");
                store.v103(data);
                return;
            }
        }
    }

    private static String plannedTarget(PlanEngine.Session session,PaceProfile profile){
        double seconds=0;
        for(var step:WorkoutFactory.create(session,profile).steps()){
            if(step.metres()>0 && !step.pace().defined())return PlanEngine.distance(session.km())+" planned";
            seconds+=step.seconds()+step.metres()/1000*step.pace().middle();
        }
        return "~"+Math.round(seconds/60)+" min planned";
    }

    static String test(Context c) {
        Reminders.channels(c);
        if (!Reminders.channelAllowed(c,CHANNEL)) return Reminders.notificationStatus(c,CHANNEL);
        c.getSystemService(NotificationManager.class).notify(1045,new Notification.Builder(c,CHANNEL)
                .setSmallIcon(R.drawable.ic_directions_run).setContentTitle("OpenRun · test workout reminder")
                .setContentText("Test the planned workouts channel.").setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true).setContentIntent(Reminders.open(c,"Today",1045)).build());
        return "Test workout reminder posted. Check the notification shade.";
    }
}
