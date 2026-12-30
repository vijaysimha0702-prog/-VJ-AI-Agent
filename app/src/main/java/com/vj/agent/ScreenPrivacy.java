package com.vj.agent;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Build;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.WeakHashMap;

/** Changes VJ's own windows only. Applies immediately to any open chat or Guide window. */
final class ScreenPrivacy {
    private static final String KEY="screenshots.enabled";
    private static final int SECURE=WindowManager.LayoutParams.FLAG_SECURE;
    private static final WeakHashMap<Window,Boolean> windows=new WeakHashMap<>();
    private ScreenPrivacy(){}

    static boolean adjustable(){
        return (BuildConfig.GUIDE && "personal".equals(BuildConfig.BUILD_TYPE))
            || ("offline".equals(BuildConfig.FLAVOR) && "release".equals(BuildConfig.BUILD_TYPE));
    }
    static boolean allowed(Context context){
        if(!adjustable())return false;
        if(!context.getSharedPreferences(PrivateStore.FILE,0).contains(KEY))return true;
        // If an existing preference cannot be decrypted, do not expose content.
        return "yes".equals(PrivateStore.get(context,KEY,"no"));
    }
    private static void apply(Window window,boolean allow){
        if(allow)window.clearFlags(SECURE);
        else window.addFlags(SECURE);
    }
    static void attach(Activity activity){
        if(adjustable() && Build.VERSION.SDK_INT>=33)activity.setRecentsScreenshotEnabled(false);
        Window window=activity.getWindow();
        if(adjustable())windows.put(window,Boolean.TRUE);
        apply(window,allowed(activity));
    }
    static void refresh(Context context){
        if(!adjustable())return;
        boolean allow=allowed(context);
        for(Window window:windows.keySet())if(window!=null)apply(window,allow);
    }
    static String action(Context context){
        return allowed(context)?"Block screenshots":"Allow screenshots";
    }
    static void toggle(Activity activity){
        if(!adjustable())return;
        boolean next=!allowed(activity);
        if(!PrivateStore.put(activity,KEY,next?"yes":"no")){
            Toast.makeText(activity,"Could not save screenshot setting",Toast.LENGTH_LONG).show();
            return;
        }
        refresh(activity);
        DiagnosticLog.record(activity,DiagnosticLog.id(),"privacy","CHANGED",
                next?"screenshots_allowed":"screenshots_blocked",0);
        Toast.makeText(activity,next?"Screenshots allowed in VJ":"Screenshots blocked in VJ",Toast.LENGTH_SHORT).show();
    }
    // Alert dialogs have their own Window. Use the same privacy setting as the activity.
    static AlertDialog.Builder dialog(Activity activity){
        if(!adjustable())return new AlertDialog.Builder(activity);
        return new AlertDialog.Builder(activity){
            @Override public AlertDialog create(){
                AlertDialog dialog=super.create();
                Window window=dialog.getWindow();
                if(window!=null){
                    windows.put(window,Boolean.TRUE);
                    apply(window,allowed(activity));
                }
                return dialog;
            }
        };
    }
}
