package com.vj.agent;

import android.content.Context;
import android.os.Build;
import org.json.*;
import java.time.Instant;
import java.util.UUID;

/** Encrypted, bounded, local-only test telemetry. Never records prompt, response, file, or screen text.
 * Notes are optional user-authored content, clearly marked in export. */
final class DiagnosticLog {
    static final String KEY="diagnostic.events";
    static final int LIMIT=300;
    static boolean enabled(Context c){return c.getSharedPreferences("diagnostic_options",0).getBoolean("enabled",true);}
    static void setEnabled(Context c,boolean enabled){c.getSharedPreferences("diagnostic_options",0).edit().putBoolean("enabled",enabled).commit();}
    static final class Trace {
        final Context app;
        final String run,feature;
        final long start=android.os.SystemClock.elapsedRealtime();
        Trace(Context c,String id,String feature){
            this.app=c.getApplicationContext();this.run=id;this.feature=feature;
        }
        void log(String event,String reason){
            record(app,run,feature,event,reason,android.os.SystemClock.elapsedRealtime()-start);
        }
        void fail(Throwable t){log("ERROR",failureCode(t));}
    }
    static Trace start(Context c,String id,String feature){
        Trace trace=new Trace(c,id,feature);trace.log("STARTED","service");return trace;
    }
    static String failureCode(Throwable t){
        Throwable cause=t;
        for(int i=0;i<5&&cause.getCause()!=null&&cause.getCause()!=cause;i++)cause=cause.getCause();
        String code=cause.getClass().getSimpleName();
        String message=cause.getMessage();
        if(message!=null&&message.matches("(Model server|Media endpoint) returned HTTP [1-5][0-9]{2}"))
            code+=".HTTP_"+message.substring(message.length()-3);
        for(StackTraceElement f:cause.getStackTrace()){
            if(f.getClassName().startsWith("com.vj.agent.")){
                code+="."+f.getClassName().substring(13).replace('$','_')+"."+f.getLineNumber();break;
            }
        }
        return token(code);
    }
    static String id(){return UUID.randomUUID().toString();}
    private static String token(String s){return s!=null&&s.matches("[A-Za-z0-9_.:-]{1,96}")?s:"redacted";}
    static synchronized JSONArray entries(Context c){
        try{return new JSONArray(PrivateStore.get(c,KEY,"[]"));}catch(JSONException e){return new JSONArray();}
    }
    static synchronized boolean record(Context c,String id,String feature,String event,String detail,long duration){
        if(!enabled(c))return false;
        try{
            JSONObject e=new JSONObject().put("at",Instant.now().toString()).put("run",token(id))
                .put("feature",token(feature)).put("event",token(event)).put("detail",token(detail));
            if(duration>=0)e.put("elapsed_ms",duration);
            return add(c,e);
        }catch(Exception e){return false;}
    }
    static synchronized boolean note(Context c,String id,String note){
        if(note==null||note.isBlank()||note.length()>500)return false;
        try{return add(c,new JSONObject().put("at",Instant.now().toString()).put("run",token(id))
            .put("feature","manual_test").put("event","USER_NOTE").put("note",note));}catch(Exception e){return false;}
    }
    private static boolean add(Context c,JSONObject e){
        try{e.put("build",BuildConfig.VERSION_NAME);}catch(JSONException ignored){}
        JSONArray a=entries(c);a.put(e);while(a.length()>LIMIT)a.remove(0);
        return PrivateStore.put(c,KEY,a.toString());
    }
    static synchronized void clear(Context c){PrivateStore.remove(c,KEY);}
    static String report(Context c){
        try{
            JSONArray events=entries(c);
            JSONObject counts=new JSONObject();
            for(int i=0;i<events.length();i++){
                String name=events.getJSONObject(i).optString("event");
                counts.put(name,counts.optInt(name)+1);
            }
            JSONObject out=new JSONObject().put("schema","vj-test-report-v2").put("exported_at",Instant.now().toString())
              .put("version",c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName)
              .put("edition",BuildConfig.GUIDE?"guide":BuildConfig.OFFLINE_ONLY?"offline":"online-capable")
              .put("cart_automation_available",BuildConfig.CART_ENABLED).put("device_model",Build.MODEL)
              .put("android_sdk",Build.VERSION.SDK_INT).put("event_limit",LIMIT).put("automatic_content","metadata_only")
              .put("logging_enabled",enabled(c)).put("event_counts",counts).put("events",events);return out.toString(2);
        }catch(Exception e){return "{\"error\":\"report_unavailable\"}";}
    }
    /** Convert only known app-authored cart messages to fixed, non-personal reason codes. */
    static String cartReason(String msg){
        if(msg.startsWith("Verified one"))return "quantity_verified";
        if(msg.startsWith("Cart indicator changed"))return "cart_indicator_changed";
        if(msg.startsWith("Stopped by you"))return "user_stopped";
        if(msg.startsWith("Cart session timed out"))return "session_timeout";
        if(msg.startsWith("You left"))return "left_target_app";
        if(msg.startsWith("Screen changed")||msg.startsWith("Control changed"))return "control_changed";
        if(msg.startsWith("Cannot re-confirm"))return "item_recheck_failed";
        if(msg.startsWith("A checkout"))return "sensitive_control_blocked";
        if(msg.startsWith("More than one exact restaurant"))return "ambiguous_restaurant";
        if(msg.startsWith("More than one matching menu"))return "ambiguous_item";
        if(msg.startsWith("Several search"))return "ambiguous_search";
        if(msg.startsWith("Exact restaurant not found"))return "restaurant_not_found";
        if(msg.startsWith("Cannot verify the restaurant"))return "restaurant_page_unverified";
        if(msg.startsWith("Cannot identify an ADD"))return "add_button_unverified";
        if(msg.startsWith("Exact menu item"))return "item_not_found";
        if(msg.startsWith("ADD was attempted"))return "cart_change_unverified";
        if(msg.startsWith("Item appears"))return "already_in_cart";
        if(msg.startsWith("Could not identify")||msg.startsWith("Restaurant search field"))return "search_unavailable";
        if(msg.startsWith("Menu search field"))return "dish_search_unavailable";
        if(msg.startsWith("Device locked"))return "locked_device";
        if(msg.startsWith("The app did not accept"))return "action_rejected";
        if(msg.startsWith("Action limit"))return "action_limit";
        if(msg.startsWith("Could not show"))return "overlay_unavailable";
        if(msg.startsWith("Screen could not"))return "screen_interpretation_failed";
        return "session_ended";
    }
}
