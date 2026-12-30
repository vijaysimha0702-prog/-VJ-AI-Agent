package com.vj.agent;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.*;
import android.content.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;

/** Explicit, bounded, local-only cart session; no screen collection when idle. */
public class CartAccessibilityService extends AccessibilityService {
    static volatile CartAccessibilityService connected;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private CartWorkflow workflow;
    private CartWorkflow.Request request;
    private long started; private boolean sawTarget; private String diagnosticRun="",lastWait="";
    private boolean paused;
    boolean active(){return workflow!=null;}
    private LinearLayout overlay; private TextView progress;
    private final Runnable tick=this::advance;
    @Override protected void onServiceConnected(){connected=this;DiagnosticLog.record(this,DiagnosticLog.id(),"cart_service","CONNECTED","android_service",0);}
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { /* Poll only during explicit sessions. */ }
    @Override public void onInterrupt(){finish("Cart session interrupted");}
    @Override public void onDestroy(){DiagnosticLog.record(this,DiagnosticLog.id(),"cart_service","DISCONNECTED","android_service",0);finish("Cart session stopped");if(connected==this)connected=null;super.onDestroy();}
    boolean begin(CartWorkflow.Request r,String run){
        if(!BuildConfig.CART_ENABLED)return false;
        if(getSystemService(android.app.KeyguardManager.class).isDeviceLocked())return false;
        if(workflow!=null){Toast.makeText(this,"Stop the active cart task first.",Toast.LENGTH_LONG).show();return false;}
        paused=false;request=r;workflow=new CartWorkflow(r);started=SystemClock.elapsedRealtime();sawTarget=false;diagnosticRun=run;lastWait="";
        DiagnosticLog.record(this,diagnosticRun,"cart","STARTED","local_session",0);
        try{
            overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setPadding(18,12,18,12);overlay.setBackgroundColor(0xff173246);
            progress=new TextView(this);progress.setMaxWidth((int)(170*getResources().getDisplayMetrics().density));progress.setTextColor(0xffffffff);progress.setText("VJ • Finding restaurant");progress.setTextSize(13);overlay.addView(progress);
            Button pause=new Button(this);pause.setText("PAUSE");pause.setOnClickListener(v->{
                if(workflow==null)return;
                paused=!paused;pause.setText(paused?"RESUME":"PAUSE");
                progress.setText(paused?"VJ • Paused":"VJ • Checking app");
                DiagnosticLog.record(this,diagnosticRun,"cart",paused?"PAUSED":"RESUMED","user",SystemClock.elapsedRealtime()-started);
            });overlay.addView(pause);
            Button stop=new Button(this);stop.setText("STOP VJ");stop.setContentDescription("Stop VJ cart task");stop.setOnClickListener(v->finish("Stopped by you"));overlay.addView(stop);
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,android.graphics.PixelFormat.TRANSLUCENT);p.gravity=Gravity.BOTTOM|Gravity.START;
            getSystemService(WindowManager.class).addView(overlay,p);
        }catch(RuntimeException ex){finish("Could not show session controls");return false;}
        handler.postDelayed(tick,1200);return true;
    }
    private void finish(String message){
        boolean wasActive=workflow!=null;workflow=null;handler.removeCallbacks(tick);
        if(overlay!=null){try{getSystemService(WindowManager.class).removeView(overlay);}catch(RuntimeException ignored){}overlay=null;progress=null;}
        if(wasActive){String reason=DiagnosticLog.cartReason(message);DiagnosticLog.record(this,diagnosticRun,"cart",reason.equals("quantity_verified")?"VERIFIED":reason.equals("cart_indicator_changed")?"SIGNAL_CHANGED":"STOPPED",reason,SystemClock.elapsedRealtime()-started);PrivateStore.put(this,"cart_result",message);Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    }
    private void advance(){
        try{advanceOnScreen();}catch(RuntimeException error){
            DiagnosticLog.record(this,diagnosticRun,"cart","ERROR",DiagnosticLog.failureCode(error),SystemClock.elapsedRealtime()-started);
            finish("Screen could not be interpreted safely.");
        }
    }
    private void advanceOnScreen(){
        if(workflow==null)return;
        if(getSystemService(android.app.KeyguardManager.class).isDeviceLocked()){finish("Device locked. Cart task stopped.");return;}
        if(SystemClock.elapsedRealtime()-started>90000){finish("Cart session timed out. Check Zomato manually.");return;}
        if(paused){handler.postDelayed(tick,500);return;}
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null){if(!lastWait.equals("no_root")){DiagnosticLog.record(this,diagnosticRun,"cart","WAIT","no_root",SystemClock.elapsedRealtime()-started);lastWait="no_root";}handler.postDelayed(tick,800);return;}
        String pkg=String.valueOf(root.getPackageName());
        if(!CartWorkflow.TARGET.equals(pkg)){
            root.recycle();
            if(sawTarget){finish("You left Zomato. Agent stopped.");return;}
            handler.postDelayed(tick,900);return;
        }
        sawTarget=true;
        try(CartControls controls=new CartControls(CartWorkflow.TARGET)){
            controls.read(root);
            List<CartWorkflow.Node> nodes=controls.nodes;
            String stage=workflow.stateName();CartWorkflow.Step step=workflow.next(new CartWorkflow.Screen(pkg,nodes));
            String detail=stage+"."+step.kind().name();
            if(step.kind()==CartWorkflow.Kind.WAIT)detail+="."+DiagnosticLog.cartReason(step.value());
            if(step.kind()!=CartWorkflow.Kind.WAIT||!detail.equals(lastWait)){DiagnosticLog.record(this,diagnosticRun,"cart","STEP",detail,SystemClock.elapsedRealtime()-started);lastWait=detail;}
            if(step.kind()==CartWorkflow.Kind.DONE||step.kind()==CartWorkflow.Kind.STOP){finish(step.value());return;}
            if(progress!=null)progress.setText("VJ • "+switch(step.kind()){case TYPE->"Searching";case CLICK->step.value();case SCROLL->"Looking through menu";default->"Checking app";});
            if(step.kind()!=CartWorkflow.Kind.WAIT){
                String failure=controls.perform(step,request);
                boolean ok=failure==null;
                DiagnosticLog.record(this,diagnosticRun,"cart",ok?"ACTION_ACCEPTED":"ACTION_REJECTED",detail,SystemClock.elapsedRealtime()-started);
                if(!ok){finish(failure);return;}
            }
            handler.postDelayed(tick,step.kind()==CartWorkflow.Kind.WAIT?1000:1500);
        }
    }
}
