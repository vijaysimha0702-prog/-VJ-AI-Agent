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
    private LinearLayout overlay; private TextView progress;
    private final Runnable tick=this::advance;
    @Override protected void onServiceConnected(){connected=this;DiagnosticLog.record(this,DiagnosticLog.id(),"cart_service","CONNECTED","android_service",0);}
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { /* Poll only during explicit sessions. */ }
    @Override public void onInterrupt(){finish("Cart session interrupted");}
    @Override public void onDestroy(){DiagnosticLog.record(this,DiagnosticLog.id(),"cart_service","DISCONNECTED","android_service",0);finish("Cart session stopped");if(connected==this)connected=null;super.onDestroy();}
    boolean begin(CartWorkflow.Request r,String run){
        if(!BuildConfig.CART_ENABLED)return false;
        if(workflow!=null)finish("Previous session ended");
        paused=false;request=r;workflow=new CartWorkflow(r);started=SystemClock.elapsedRealtime();sawTarget=false;diagnosticRun=run;lastWait="";
        DiagnosticLog.record(this,diagnosticRun,"cart","STARTED","local_session",0);
        try{
            overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setPadding(18,12,18,12);overlay.setBackgroundColor(0xff173246);
            progress=new TextView(this);progress.setTextColor(0xffffffff);progress.setText("VJ • Finding restaurant");progress.setTextSize(13);overlay.addView(progress);
            Button pause=new Button(this);pause.setText("PAUSE");pause.setOnClickListener(v->{
                if(workflow==null)return;
                paused=!paused;pause.setText(paused?"RESUME":"PAUSE");
                progress.setText(paused?"VJ • Paused":"VJ • Checking app");
                DiagnosticLog.record(this,diagnosticRun,"cart",paused?"PAUSED":"RESUMED","user",SystemClock.elapsedRealtime()-started);
            });overlay.addView(pause);
            Button stop=new Button(this);stop.setText("STOP VJ");stop.setContentDescription("Stop VJ cart task");stop.setOnClickListener(v->finish("Stopped by you"));overlay.addView(stop);
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,android.graphics.PixelFormat.TRANSLUCENT);p.gravity=Gravity.TOP|Gravity.END;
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
        if(workflow==null)return;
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
        sawTarget=true;List<AccessibilityNodeInfo> androidNodes=new ArrayList<>();List<CartWorkflow.Node> nodes=new ArrayList<>();
        try{
            collect(root,-1,androidNodes,nodes,0);
            String stage=workflow.stateName();CartWorkflow.Step step=workflow.next(new CartWorkflow.Screen(pkg,nodes));
            String detail=stage+"."+step.kind().name();
            if(step.kind()!=CartWorkflow.Kind.WAIT||!detail.equals(lastWait)){DiagnosticLog.record(this,diagnosticRun,"cart","STEP",detail,SystemClock.elapsedRealtime()-started);lastWait=detail;}
            if(step.kind()==CartWorkflow.Kind.DONE||step.kind()==CartWorkflow.Kind.STOP){finish(step.value());return;}
            if(progress!=null)progress.setText("VJ • "+switch(step.kind()){case TYPE->"Searching";case CLICK->step.value();case SCROLL->"Looking through menu";default->"Checking app";});
            if(step.kind()!=CartWorkflow.Kind.WAIT){
                AccessibilityNodeInfo n=androidNodes.get(step.node());
                if(!n.refresh()||!CartWorkflow.TARGET.contentEquals(n.getPackageName())){finish("Screen changed. No further action taken.");return;}
                CartWorkflow.Node original=nodes.get(step.node());Rect currentBounds=new Rect();n.getBoundsInScreen(currentBounds);
                if(!original.text().equals(str(n.getText()))||!original.description().equals(str(n.getContentDescription()))||original.top()!=currentBounds.top||original.bottom()!=currentBounds.bottom){
                    finish("Control changed since screen inspection. No further action taken.");return;
                }
                if(step.kind()==CartWorkflow.Kind.CLICK&&step.value().equals("Add one selected item")&&!containsExactItemNear(n,request.item())){
                    finish("Cannot re-confirm that ADD belongs to the chosen item. No item added.");return;
                }
                boolean ok=false;
                if(step.kind()==CartWorkflow.Kind.TYPE){Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,step.value());ok=n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b);}
                else if(step.kind()==CartWorkflow.Kind.CLICK)ok=n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                else if(step.kind()==CartWorkflow.Kind.SCROLL)ok=n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                DiagnosticLog.record(this,diagnosticRun,"cart",ok?"ACTION_ACCEPTED":"ACTION_REJECTED",detail,SystemClock.elapsedRealtime()-started);
                if(!ok){finish("The app did not accept the action. Please review it.");return;}
            }
            handler.postDelayed(tick,step.kind()==CartWorkflow.Kind.WAIT?1000:1500);
        }catch(RuntimeException ex){finish("Screen could not be interpreted safely.");}
        finally{for(AccessibilityNodeInfo n:androidNodes)try{n.recycle();}catch(Exception ignored){}}
    }
    private boolean containsExactItemNear(AccessibilityNodeInfo action,String item){
        AccessibilityNodeInfo current=action.getParent();
        try{
            for(int level=0;level<3&&current!=null;level++){
                if(current.getChildCount()>12)return false;
                List<AccessibilityNodeInfo> matching=current.findAccessibilityNodeInfosByText(item);int count=0;
                try{for(AccessibilityNodeInfo candidate:matching)if(CartWorkflow.normalize(str(candidate.getText())).equals(CartWorkflow.normalize(item))||CartWorkflow.normalize(str(candidate.getContentDescription())).equals(CartWorkflow.normalize(item)))count++;}
                finally{for(AccessibilityNodeInfo candidate:matching)candidate.recycle();}
                if(count==1)return true;if(count>1)return false;
                AccessibilityNodeInfo parent=current.getParent();current.recycle();current=parent;
            }return false;
        }finally{if(current!=null)current.recycle();}
    }
    private void collect(AccessibilityNodeInfo n,int parent,List<AccessibilityNodeInfo> androidNodes,List<CartWorkflow.Node> nodes,int depth){
        if(n==null)return;
        if(depth>25||androidNodes.size()>=600){n.recycle();return;}
        if(!CartWorkflow.TARGET.contentEquals(n.getPackageName())||n.isPassword()){n.recycle();return;}
        int id=androidNodes.size();androidNodes.add(n);
        Rect bounds=new Rect();n.getBoundsInScreen(bounds);
        nodes.add(new CartWorkflow.Node(id,parent,str(n.getText()),str(n.getContentDescription()),str(n.getHintText()),n.isClickable(),n.isEditable(),n.isScrollable(),n.isEnabled()&&n.isVisibleToUser(),bounds.top,bounds.bottom));
        for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),id,androidNodes,nodes,depth+1);
    }
    private static String str(CharSequence c){return c==null?"":c.toString();}
}
