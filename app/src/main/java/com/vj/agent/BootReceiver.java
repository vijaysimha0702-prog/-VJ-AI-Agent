package com.vj.agent;
import android.content.*;
import org.json.*;
public class BootReceiver extends BroadcastReceiver{
    @Override public void onReceive(Context c,Intent x){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(x.getAction()))return;
        JSONArray a=ReminderStore.list(c);
        for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null)try{ReminderStore.schedule(c,o.optInt("id"),o.optLong("when"));}catch(RuntimeException ignored){}}
    }
}
