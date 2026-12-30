package com.vj.agent;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.concurrent.TimeUnit;

public final class GuideChecks {
    public static void exercise(AgentInstrumentation t,MainActivity main)throws Exception {
        Context c=t.getTargetContext();
        t.runOnMainSync(()->{
            main.bar.field.setText("kept draft");main.bar.handle.performClick();
            t.assertTrue(main.bar.compact&&main.bar.field.getVisibility()==View.GONE&&main.bar.stop.isShown(),"Minimize hid Stop");
            main.bar.handle.performClick();
            t.assertTrue(!main.bar.compact&&main.input.getText().toString().equals("kept draft"),"Expand lost draft");
        });
        t.submit(main,"change background to black");
        t.assertTrue(main.responseInk==Color.WHITE&&main.responsePaper==0xff0c172a,"Night answer theme missing");
        t.submit(main,"white background");
        t.assertTrue(main.responsePaper==0xfaffffff,"Light answer theme missing");
        t.mark("Compact command bar preserves draft and Stop, typed color commands change answers");
        t.assertTrue(GuidePace.save(c,2)&&GuidePace.delay(c)==650&&GuidePace.save(c,0)&&GuidePace.delay(c)==2200&&GuidePace.save(c,1),"Guide speed settings");
        t.mark("All three local reading speeds survive encrypted storage");
        Bitmap sample=Bitmap.createBitmap(800,640,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(sample);canvas.drawColor(Color.WHITE);Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setColor(Color.BLACK);pen.setTextSize(76);canvas.drawText("Settings",40,120,pen);canvas.drawText("Add",40,325,pen);canvas.drawText("Add",40,560,pen);
        TextRecognizer reader=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try{
            Text labels=Tasks.await(reader.process(InputImage.fromBitmap(sample,0)),30,TimeUnit.SECONDS);
            GuideFrame match=new GuideFrame(sample,labels,"Settings");
            t.assertTrue(match.match!=null&&match.message.contains("top left"),"OCR did not locate Settings");
            Bitmap result=match.annotated();
            t.assertTrue(result.getPixel(match.match.left,match.match.top)==0xff40ffbb,"Highlight not drawn");
            t.assertTrue(match.find("Add").count==2&&match.find("Add").match==null,"Duplicate target highlighted");
            t.assertTrue(match.find("Missing").match==null,"Nonexistent target highlighted");
            t.mark("On-device OCR finds unique label, draws highlight and rejects duplicates and missing labels");
        }finally{reader.close();}
        Instrumentation.ActivityMonitor monitor=t.addMonitor(GuideActivity.class.getName(),null,false);
        t.submit(main,"Point to Battery");
        GuideActivity guide=(GuideActivity)t.waitForMonitorWithTimeout(monitor,8000);t.removeMonitor(monitor);
        t.assertTrue(guide!=null,"Point to did not open the Guide");
        t.until(()->guide.hasWindowFocus(),"Screen guide not ready");
        t.runOnMainSync(()->t.assertTrue(guide.bar.field.getText().toString().equals("Battery")&&
            (guide.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"Guide target or protected window missing"));
        t.mark("Point to opens secure Guide activity with requested label");
        if(t.ci){
            t.clickButton("Start");
            t.until(()->"com.android.systemui".equals(t.foreground()),"No Android screen consent prompt");
            t.back();
            t.until(()->guide.hasWindowFocus()&&"Sharing cancelled".equals(ScreenGuide.status),"Sharing cancellation not reported");
            t.assertTrue(!ScreenGuide.active&&ScreenGuide.current==null,"Capture active after cancellation");
            t.mark("Android screen sharing cancelled through the system dialog, no capture retained");
            project(t,guide,c);t.returnTo(main);
        }
        t.runOnMainSync(guide::finish);
        t.until(()->main.hasWindowFocus(),"Guide did not return to chat");
        t.mark("Guide returns to chat");
    }
    static Notification controls(Context c){
        for(android.service.notification.StatusBarNotification sbn:c.getSystemService(NotificationManager.class).getActiveNotifications())
            if(sbn.getId()==842)return sbn.getNotification();
        return null;
    }
    static boolean clickSystem(AgentInstrumentation t,String text){
        AccessibilityNodeInfo root=t.getUiAutomation().getRootInActiveWindow();
        if(root==null||!"com.android.systemui".contentEquals(root.getPackageName()))return false;
        for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(text)){
            if(n.getText()==null||!text.equalsIgnoreCase(n.getText().toString()))continue;
            for(AccessibilityNodeInfo b=n;b!=null;b=b.getParent())if(b.isClickable()&&b.isEnabled())return b.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        return false;
    }
    // Only the disposable CI emulator runs this. No external account, outside data or hardware.
    static void project(AgentInstrumentation t,GuideActivity guide,Context c)throws Exception{
        t.clickButton("Start");
        t.until(()->"com.android.systemui".equals(t.foreground()),"Permission prompt absent");
        SystemClock.sleep(500);
        if(clickSystem(t,"A single app"))t.until(()->clickSystem(t,"Entire screen"),"Cannot select emulator screen");
        t.until(()->clickSystem(t,"Start now"),"Android did not show Start now");
        t.until(()->ScreenGuide.active&&controls(c)!=null,"Capture service or visible controls missing");
        t.mark("Screen sharing starts with Android consent and visible notification");
        t.runOnMainSync(()->guide.startActivity(new Intent(Settings.ACTION_SETTINGS)));
        t.until(()->t.foreground().equals("com.android.settings"),"Settings fixture unavailable");
        t.until(()->ScreenGuide.current!=null&&ScreenGuide.current.match!=null,"No live Battery match from emulator Settings");
        t.mark("Live MediaProjection locates Battery on the Android Settings screen");
        t.runOnMainSync(()->guide.startActivity(new Intent(guide,GuideActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        t.until(()->guide.hasWindowFocus()&&guide.shown!=null,"Preview lost on return");
        t.runOnMainSync(()->{guide.bar.field.setText("VJMissingTestLabel");guide.search();});
        t.until(()->ScreenGuide.current!=null&&ScreenGuide.current.count==0&&guide.shown==ScreenGuide.current,"Live target did not update");
        t.assertTrue(!DiagnosticLog.report(c).contains("VJMissingTestLabel"),"Screen label logged");
        t.mark("Mid-session target change uses the existing preview without logging the new label");
        t.clickButton("Note");
        t.clickButton("Cancel");t.clickButton("Clear");
        t.until(()->guide.note.getVisibility()==View.GONE,"Note clear failed");
        controls(c).actions[0].actionIntent.send();
        t.until(()->ScreenGuide.paused&&ScreenGuide.current==null&&guide.shown==null,"Pause retained screen");
        controls(c).actions[0].actionIntent.send();
        t.until(()->!ScreenGuide.paused&&ScreenGuide.active,"Resume failed");
        controls(c).actions[1].actionIntent.send();
        t.until(()->!ScreenGuide.active&&ScreenGuide.current==null&&controls(c)==null,"Stop retained screen");
        t.mark("Notification Pause clears preview, Resume reconnects, Stop releases capture");
    }
}
