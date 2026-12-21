package com.vj.agent;
import android.content.*;
import org.json.*;
public class BootReceiver extends BroadcastReceiver{
    @Override public void onReceive(Context c,Intent x){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(x.getAction()))return;
        DiagnosticLog.Trace boot=DiagnosticLog.start(c,DiagnosticLog.id(),"boot_restore");
        JSONArray a=ReminderStore.list(c);
        int failed=0;
        for(int i=0;i<a.length();i++){
            JSONObject o=a.optJSONObject(i);if(o==null){failed++;continue;}
            DiagnosticLog.Trace action=DiagnosticLog.start(c,o.optString("run",boot.run),"reminder_restore");
            try{ReminderStore.schedule(c,o.optInt("id"),o.optLong("when"));action.log("REGISTERED","after_boot");}
            catch(RuntimeException error){failed++;action.fail(error);}
        }
        boot.log(failed==0?"COMPLETED":"PARTIAL","failed_"+failed);
    }
}
