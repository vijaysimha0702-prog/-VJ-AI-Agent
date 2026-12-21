package com.vj.agent;
import android.app.*;
import android.content.*;
import org.json.*;
public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        int id=intent.getIntExtra("id",-1); JSONArray a=ReminderStore.list(c);
        for(int i=0;i<a.length();i++){
            JSONObject o=a.optJSONObject(i);if(o==null||o.optInt("id")!=id)continue;
            DiagnosticLog.Trace trace=DiagnosticLog.start(c,o.optString("run",DiagnosticLog.id()),"reminder_delivery");
            try{
            ReminderStore.channel(c);
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            if(!manager.areNotificationsEnabled()||manager.getNotificationChannel(ReminderStore.CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){
                trace.log("BLOCKED","notifications_disabled");return;
            }
            PendingIntent launch=PendingIntent.getActivity(c,id,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(c,ReminderStore.CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("VJ • Reminder").setContentText(o.optString("label")).setStyle(new Notification.BigTextStyle().bigText(o.optString("label"))).setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(launch).setAutoCancel(true).build();
            manager.notify(id,n);
            trace.log("NOTIFICATION_POSTED","submitted_to_android");ReminderStore.remove(c,id);
            trace.log("COMPLETED","entry_removed");
            }catch(RuntimeException e){trace.fail(e);}
            return;
        }
        DiagnosticLog.record(c,DiagnosticLog.id(),"reminder_delivery","SKIPPED","no_matching_reminder",-1);
    }
}
