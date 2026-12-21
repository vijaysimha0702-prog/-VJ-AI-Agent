package com.vj.agent;
import android.app.*;
import android.content.*;
import org.json.*;
public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        int id=intent.getIntExtra("id",-1); JSONArray a=ReminderStore.list(c);
        for(int i=0;i<a.length();i++){
            JSONObject o=a.optJSONObject(i);if(o==null||o.optInt("id")!=id)continue;
            ReminderStore.channel(c);
            PendingIntent launch=PendingIntent.getActivity(c,id,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(c,ReminderStore.CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("VJ • Reminder").setContentText(o.optString("label")).setStyle(new Notification.BigTextStyle().bigText(o.optString("label"))).setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(launch).setAutoCancel(true).build();
            try{c.getSystemService(NotificationManager.class).notify(id,n);DiagnosticLog.record(c,DiagnosticLog.id(),"reminder","NOTIFICATION_POSTED","local_reminder",-1);ReminderStore.remove(c,id);}catch(SecurityException e){/* Keep reminder visible in list. */}
            break;
        }
    }
}
