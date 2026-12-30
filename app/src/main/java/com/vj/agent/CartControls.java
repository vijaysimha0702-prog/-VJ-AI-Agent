package com.vj.agent;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

/** One snapshot. The service fixes the app to Zomato and tests use their own isolated UI. */
final class CartControls implements AutoCloseable {
    private final String app;
    private final List<AccessibilityNodeInfo> androidNodes=new ArrayList<>();
    final List<CartWorkflow.Node> nodes=new ArrayList<>();
    CartControls(String app){this.app=app;}
    void read(AccessibilityNodeInfo root){
        if(!nodes.isEmpty())throw new IllegalStateException();
        collect(root,-1,androidNodes,nodes,0);
    }
    public void close(){
        for(AccessibilityNodeInfo n:androidNodes)try{n.recycle();}catch(RuntimeException ignored){}
        androidNodes.clear();nodes.clear();
    }
    String perform(CartWorkflow.Step step,CartWorkflow.Request request){
        AccessibilityNodeInfo n=androidNodes.get(step.node());
        if(!n.refresh()||!n.isEnabled()||!n.isVisibleToUser()||n.isPassword()||!app.equals(str(n.getPackageName()))){return "Screen changed. No further action taken.";}
        CartWorkflow.Node original=nodes.get(step.node());Rect currentBounds=new Rect();n.getBoundsInScreen(currentBounds);
        if(!original.hint().equals(str(n.getHintText()))||!original.text().equals(str(n.getText()))||!original.description().equals(str(n.getContentDescription()))||original.top()!=currentBounds.top||original.bottom()!=currentBounds.bottom){
            return "Control changed since screen inspection. No further action taken.";
        }
        if(step.kind()==CartWorkflow.Kind.CLICK&&step.value().equals("Add one selected item")&&!containsExactItemNear(n,request.item())){
            return "Cannot re-confirm that ADD belongs to the chosen item. No item added.";
        }
        boolean ok=false;
        if(step.kind()==CartWorkflow.Kind.TYPE){Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,step.value());ok=n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b);}
        else if(step.kind()==CartWorkflow.Kind.CLICK)ok=n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        else if(step.kind()==CartWorkflow.Kind.SCROLL)ok=n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        return ok?null:"The app did not accept the action. Please review it.";
    }
    private boolean containsExactItemNear(AccessibilityNodeInfo action,String item){
        AccessibilityNodeInfo current=action.getParent();
        try{
            for(int level=0;level<3&&current!=null;level++){
                if(current.getChildCount()>12)return false;
                List<AccessibilityNodeInfo> matching=current.findAccessibilityNodeInfosByText(item);int count=0;
                try{for(AccessibilityNodeInfo candidate:matching)if(candidate.isVisibleToUser()&&!candidate.isPassword()&&app.equals(str(candidate.getPackageName()))&&(CartWorkflow.normalize(str(candidate.getText())).equals(CartWorkflow.normalize(item))||CartWorkflow.normalize(str(candidate.getContentDescription())).equals(CartWorkflow.normalize(item))))count++;}
                finally{for(AccessibilityNodeInfo candidate:matching)candidate.recycle();}
                if(count==1)return true;if(count>1)return false;
                AccessibilityNodeInfo parent=current.getParent();current.recycle();current=parent;
            }return false;
        }finally{if(current!=null)current.recycle();}
    }
    private void collect(AccessibilityNodeInfo n,int parent,List<AccessibilityNodeInfo> androidNodes,List<CartWorkflow.Node> nodes,int depth){
        if(n==null)return;
        if(depth>32||androidNodes.size()>=900){n.recycle();throw new IllegalStateException("UI exceeds inspection limit");}
        if(!app.equals(str(n.getPackageName()))){n.recycle();return;}
        if(n.isPassword()){boolean visible=n.isVisibleToUser();n.recycle();if(visible)throw new IllegalStateException("Password field");return;}
        int id=androidNodes.size();androidNodes.add(n);
        Rect bounds=new Rect();n.getBoundsInScreen(bounds);
        nodes.add(new CartWorkflow.Node(id,parent,str(n.getText()),str(n.getContentDescription()),str(n.getHintText()),n.isClickable(),n.isEditable(),n.isScrollable(),n.isEnabled()&&n.isVisibleToUser(),bounds.top,bounds.bottom));
        for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),id,androidNodes,nodes,depth+1);
    }
    private static String str(CharSequence c){return c==null?"":c.toString();}
}
