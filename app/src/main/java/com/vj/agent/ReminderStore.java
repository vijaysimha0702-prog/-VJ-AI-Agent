package com.vj.agent;
import android.app.*;
import android.content.*;
import android.os.Handler;
import android.os.Looper;
import org.json.*;
import java.util.*;

final class ReminderStore {
    static final String CHANNEL="vj_reminders";
    static synchronized JSONArray list(Context c) {
        try { return new JSONArray(PrivateStore.migrate(c,c.getSharedPreferences("reminders",0),"entries","reminders","[]")); }
        catch(JSONException e) { return new JSONArray(); }
    }
    static synchronized void save(Context c, JSONArray a) { if(!PrivateStore.put(c,"reminders",a.toString()))throw new IllegalStateException("Private reminder storage is unavailable"); }
    static synchronized int add(Context c,String label,long when) throws JSONException {
        return add(c,label,when,DiagnosticLog.id());
    }
    static synchronized int add(Context c,String label,long when,String run) throws JSONException {
        int id=(int)(System.currentTimeMillis()&0x7fffffff);
        JSONArray a=list(c);
        while (contains(a,id)) id=(id+1)&0x7fffffff;
        JSONObject o=new JSONObject(); o.put("run",run);o.put("id",id);o.put("label",label);o.put("when",when);a.put(o);save(c,a);
        try { schedule(c,id,when); DiagnosticLog.record(c,run,"alarm_manager","REGISTERED","inexact_alarm",-1); } catch(RuntimeException e) { DiagnosticLog.record(c,run,"alarm_manager","ERROR",DiagnosticLog.failureCode(e),-1);remove(c,id); throw e; }
        return id;
    }
    static boolean contains(JSONArray a,int id){for(int i=0;i<a.length();i++)if(a.optJSONObject(i)!=null&&a.optJSONObject(i).optInt("id")==id)return true;return false;}
    static PendingIntent pending(Context c,int id){return PendingIntent.getBroadcast(c,id,new Intent(c,ReminderReceiver.class).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    // Inexact alarms can be delayed even while the user has the app open.
    // Also post a timer while this process is alive. The same receiver handles
    // both paths on the main thread and removes the entry after one notification.
    private static final Handler timer=new Handler(Looper.getMainLooper());
    private static final Map<Integer,Runnable> callbacks=new HashMap<>();
    private static void cancelTimer(int id){
        Runnable old=callbacks.remove(id);
        if(old!=null)timer.removeCallbacks(old);
    }
    private static synchronized void armTimer(Context c,int id,long when){
        cancelTimer(id);
        Runnable task=new Runnable(){
            @Override public void run(){
                synchronized(ReminderStore.class){
                    if(callbacks.get(id)!=this)return;
                    callbacks.remove(id);
                    JSONArray entries=list(c);
                    for(int i=0;i<entries.length();i++){
                        JSONObject item=entries.optJSONObject(i);
                        if(item==null||item.optInt("id")!=id||item.optLong("when")!=when)continue;
                        if(System.currentTimeMillis()<when){armTimer(c,id,when);return;}
                        DiagnosticLog.record(c,item.optString("run"),"reminder_timer","DUE","process_alive",0);
                        try{pending(c,id).send();}catch(PendingIntent.CanceledException ex){
                            DiagnosticLog.record(c,item.optString("run"),"reminder_timer","SKIPPED","cancelled",0);
                        }
                        return;
                    }
                }
            }
        };
        callbacks.put(id,task);
        timer.postDelayed(task,Math.max(0,when-System.currentTimeMillis()));
    }
    static synchronized void schedule(Context c,int id,long when){
        AlarmManager a=c.getSystemService(AlarmManager.class);
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(when,System.currentTimeMillis()+1000),pending(c,id));
        armTimer(c.getApplicationContext(),id,when);
    }
    static synchronized void remove(Context c,int id){
        JSONArray old=list(c),next=new JSONArray();
        for(int i=0;i<old.length();i++){JSONObject j=old.optJSONObject(i);if(j!=null&&j.optInt("id")!=id)next.put(j);}
        save(c,next);cancelTimer(id); c.getSystemService(AlarmManager.class).cancel(pending(c,id));
    }
    static synchronized void clear(Context c){
        for(Runnable task:callbacks.values())timer.removeCallbacks(task);
        callbacks.clear();
        JSONArray a=list(c);for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null)c.getSystemService(AlarmManager.class).cancel(pending(c,o.optInt("id")));}
        c.getSharedPreferences("reminders",0).edit().clear().commit();PrivateStore.remove(c,"reminders");c.getSystemService(NotificationManager.class).cancelAll();
    }
    static void channel(Context c){
        c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"VJ reminders",NotificationManager.IMPORTANCE_HIGH));
    }
}
