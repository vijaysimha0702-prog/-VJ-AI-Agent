package com.vj.agent;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.UUID;

/** A visible, time-limited shortcut. Only an explicit tap can bring the microphone to the foreground. */
public final class VoiceShortcut extends Activity {
    static final String CHANNEL="vj_voice_shortcut";
    static final int ID=845;
    static final int REQUEST=67;
    private static final String TOKEN="vj.shortcut.ticket";
    private static String issued;
    private static String pending;
    private static long expires;
    static boolean posted(Context c){
        if(!BuildConfig.GUIDE)return false;
        for(android.service.notification.StatusBarNotification n:c.getSystemService(NotificationManager.class).getActiveNotifications())
            if(n.getId()==ID)return true;
        return false;
    }
    static void cancel(Context c){
        c.getSystemService(NotificationManager.class).cancel(ID);
        clear();
    }
    static void show(MainActivity a){
        if(!BuildConfig.GUIDE)return;
        if(posted(a)){
            ScreenPrivacy.dialog(a).setTitle("Speak from other apps")
                .setMessage("Tap Speak to VJ in your notifications for one command. The shortcut disappears after 15 minutes. It never listens in the background.")
                .setPositiveButton("Turn off",(d,w)->{cancel(a);a.diagnostic("STOPPED","shortcut");})
                .setNeutralButton("Voice Access",(d,w)->a.voiceNavigation()).setNegativeButton("Close",null).show();
            return;
        }
        ScreenPrivacy.dialog(a).setTitle("Speak from other apps")
            .setMessage("For 15 minutes, show a Speak to VJ notification. Tap it to return to VJ for one spoken command. Your mic stays off until you tap. Swipe away the notification to remove it.\n\nTry “Open Wi-Fi settings” or “Search YouTube for Java”. For taps and scrolling inside another app, use Google Voice Access.")
            .setNegativeButton("Cancel",null).setNeutralButton("Voice Access",(d,w)->a.voiceNavigation())
            .setPositiveButton("Turn on",(d,w)->{
                if(a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                    a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},REQUEST);
                else post(a);
            }).show();
    }
    static void post(MainActivity a){
        if(!BuildConfig.GUIDE)return;
        NotificationManager mgr=a.getSystemService(NotificationManager.class);
        mgr.createNotificationChannel(new NotificationChannel(CHANNEL,"Tap to speak",NotificationManager.IMPORTANCE_LOW));
        if(!mgr.areNotificationsEnabled()||mgr.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){
            a.diagnostic("BLOCKED","shortcut_notifications");a.append("Allow Tap to speak notifications in Android settings.",false);return;
        }
        PendingIntent tap=PendingIntent.getActivity(a,ID,new Intent(a,VoiceShortcut.class)
            .addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(a,CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Speak to VJ").setContentText("Tap for one command • Swipe to turn off")
            .setVisibility(Notification.VISIBILITY_SECRET).setTimeoutAfter(15*60*1000L)
            .setLocalOnly(true).setOnlyAlertOnce(true).setContentIntent(tap).build();
        mgr.notify(ID,n);
        a.diagnostic("ENABLED","shortcut_15min");
        a.append("Speak to VJ is in your notifications for 15 minutes. Tap it for each new command.",false);
    }
    // The launcher activity is exported. Never accept a microphone request or command from its extras.
    // A random one-use ticket references an action kept in this process for at most five seconds.
    static boolean bringChat(Activity a,String command){
        if(!BuildConfig.GUIDE||a.getSystemService(KeyguardManager.class).isDeviceLocked())return false;
        pending=command;issued=UUID.randomUUID().toString();expires=SystemClock.elapsedRealtime()+5000;
        try{
            a.startActivity(new Intent(a,MainActivity.class).putExtra(TOKEN,issued)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP));
            return true;
        }catch(ActivityNotFoundException|SecurityException ex){clear();return false;}
    }
    static String take(Intent i){
        if(issued==null||i==null||!issued.equals(i.getStringExtra(TOKEN)))return null;
        String request=SystemClock.elapsedRealtime()<=expires?pending:null;
        clear();return request;
    }
    static void clear(){issued=null;pending=null;expires=0;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(state==null&&posted(this))bringChat(this,"");
        finish();
    }
}
