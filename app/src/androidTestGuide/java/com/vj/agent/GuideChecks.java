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
    // Only runs on the synthetic CI emulator. Discard pixels without saving or logging them.
    static boolean screenshotHasVjUi(AgentInstrumentation t){
        Bitmap capture=t.getUiAutomation().takeScreenshot();
        if(capture==null)return false;
        Bitmap b=capture;
        try{
            if(capture.getConfig()==Bitmap.Config.HARDWARE)b=capture.copy(Bitmap.Config.ARGB_8888,false);
            int n=0,light=0;
            for(int y=b.getHeight()/6;y<b.getHeight()*3/4;y+=5){
                for(int x=b.getWidth()/8;x<b.getWidth()*7/8;x+=5){
                    int rgb=b.getPixel(x,y);n++;
                    if(Color.green(rgb)>130 && Color.blue(rgb)>160)light++;
                }
            }
            return light>n/4;
        }finally{
            if(b!=capture)b.recycle();
            capture.recycle();
        }
    }
    static boolean isBlocked(Activity a){
        return (a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;
    }
    static void changeScreenshotSetting(AgentInstrumentation t,MainActivity main,boolean block)throws Exception{
        t.clickButton("Menu");
        String text=block?"Block screenshots":"Allow screenshots";
        t.until(()->{
            AccessibilityNodeInfo root=t.getUiAutomation().getRootInActiveWindow();
            if(root==null||!main.getPackageName().contentEquals(root.getPackageName()))return false;
            for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(text)){
                if(text.contentEquals(String.valueOf(node.getText()))&&node.isEnabled()
                        &&node.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
            }
            return false;
        },"Menu option unavailable: "+text);
        t.until(()->main.hasWindowFocus()&&isBlocked(main)==block,"Screenshot option failed");
        t.assertTrue(ScreenPrivacy.allowed(main)!=block,"Screenshot preference not saved");
    }
    static void testScreenshots(AgentInstrumentation t,MainActivity main)throws Exception{
        t.until(()->main.hasWindowFocus()&&screenshotHasVjUi(t),"Chat screenshot blank");
        t.mark("Android screenshot shows the VJ Guide Local chat by default");
        changeScreenshotSetting(t,main,true);
        SystemClock.sleep(350);
        t.until(()->!screenshotHasVjUi(t),"Chat visible after Block screenshots");
        t.mark("Block screenshots hides VJ chat pixels from Android capture");
        changeScreenshotSetting(t,main,false);
        t.until(()->screenshotHasVjUi(t),"Allow screenshots left chat blank");
        t.mark("Allow screenshots restores Android capture in the same session");
    }
    public static void exercise(AgentInstrumentation t,MainActivity main)throws Exception {
        Context c=t.getTargetContext();
        boolean local="personal".equals(BuildConfig.BUILD_TYPE);
        if(t.ci&&local)testScreenshots(t,main);
        t.assertTrue(!VoiceShortcut.posted(main),"Shortcut must start off");
        t.assertTrue(!c.getPackageManager().getActivityInfo(new ComponentName(c,VoiceShortcut.class),0).exported,"Voice entry exported");
        t.assertTrue(VoiceShortcut.take(new Intent().putExtra("vj.shortcut.ticket","forged"))==null,"Rejected external request");
        t.clickButton("Voice");t.clickButton("Turn on");
        t.until(()->VoiceShortcut.posted(main),"No tap to speak notification");
        for(android.service.notification.StatusBarNotification row:c.getSystemService(NotificationManager.class).getActiveNotifications()){
            if(row.getId()!=VoiceShortcut.ID)continue;
            Notification note=row.getNotification();
            t.assertTrue(note.getTimeoutAfter()==900000L&&note.contentIntent!=null&&note.contentIntent.isImmutable()&&note.visibility==Notification.VISIBILITY_SECRET,"Shortcut privacy or expiry");
        }
        t.assertTrue(main.localRecognizer==null,"Mic started without tapping shortcut");
        t.clickButton("Voice");t.clickButton("Turn off");
        t.until(()->!VoiceShortcut.posted(main),"Shortcut not removed");
        t.mark("Opt-in notification is private, time-limited and removable, without starting a microphone");
        CartChecks.speak(t,main,"Open You Tube and search for TestTopicVJ");
        t.clickButton("Cancel");
        t.until(main::hasWindowFocus,"Voice search not cancelled");
        t.assertTrue(!DiagnosticLog.report(c).contains("TestTopicVJ"),"Query in logs");
        t.mark("Spoken app search waits for confirmation, supports cancellation and omits query from logs");
        t.submit(main,"What time is it then open Camera");t.clickButton("Start plan");
        t.until(()->main.plan!=null,"Plan missing");
        CartChecks.speak(t,main,"Run step");t.until(()->main.plan.waiting,"Voice step not run");
        CartChecks.speak(t,main,"Done");t.until(()->main.plan.index==1,"Spoken Done ignored");
        CartChecks.speak(t,main,"Pause");t.until(()->main.plan.paused,"Voice pause ignored");
        CartChecks.speak(t,main,"Stop");t.until(()->main.plan==null,"Spoken Stop ignored");
        t.mark("A reviewed plan can run, confirm, pause and stop using simulated final speech results");
        CartChecks.speak(t,main,"Open Zomato and search for restaurant Paradise.");
        t.until(()->{
            AccessibilityNodeInfo root=t.getUiAutomation().getRootInActiveWindow();
            return root!=null&&!root.findAccessibilityNodeInfosByText("Paradise").isEmpty();
        },"Lost restaurant from search request");
        t.clickButton("Cancel");t.until(main::hasWindowFocus,"Zomato search not cancelled");
        t.mark("Zomato restaurant-only voice request pre-fills review and cancels without leaving VJ");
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
        pen.setTextSize(42);canvas.drawText("Search for mobile data now",40,435,pen);
        TextRecognizer reader=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try{
            Text labels=Tasks.await(reader.process(InputImage.fromBitmap(sample,0)),30,TimeUnit.SECONDS);
            GuideFrame match=new GuideFrame(sample,labels,"Settings");
            t.assertTrue(match.match!=null&&match.message.contains("top left"),"OCR did not locate Settings");
            Bitmap result=match.annotated();
            t.assertTrue(result.getPixel(match.match.left,match.match.top)==0xff40ffbb,"Highlight not drawn");
            t.assertTrue(match.find("Add").count==2&&match.find("Add").match==null,"Duplicate target highlighted");
            t.assertTrue(match.find("Missing").match==null,"Nonexistent target highlighted");
            t.assertTrue(match.find("Mobile-data").match!=null&&match.find("mobile data").match!=null,"Multiword phrase inside line");
            t.assertTrue(match.find("mobile data").readable.size()>=3,"No OCR label list");
            t.assertTrue("label_absent".equals(match.find("random missing").outcome)&&"multiple_labels".equals(match.find("Add").outcome),"Missing and multiple distinction");
            Bitmap blank=Bitmap.createBitmap(780,480,Bitmap.Config.ARGB_8888);blank.eraseColor(Color.WHITE);
            Text empty=Tasks.await(reader.process(InputImage.fromBitmap(blank,0)),30,TimeUnit.SECONDS);
            t.assertTrue("no_readable_text".equals(new GuideFrame(blank,empty,"Storage").outcome),"Blank frame mistaken for missing label");
            t.mark("Real OCR handles embedded phrases and punctuation, distinguishing blank screens, missing text and duplicates");
            t.mark("On-device OCR finds unique label, draws highlight and rejects duplicates and missing labels");
        }finally{reader.close();}
        Instrumentation.ActivityMonitor monitor=t.addMonitor(GuideActivity.class.getName(),null,false);
        t.submit(main,"Point to Battery");
        GuideActivity guide=(GuideActivity)t.waitForMonitorWithTimeout(monitor,8000);t.removeMonitor(monitor);
        t.assertTrue(guide!=null,"Point to did not open the Guide");
        t.until(()->guide.hasWindowFocus(),"Screen guide not ready");
        t.runOnMainSync(()->t.assertTrue(guide.bar.field.getText().toString().equals("Battery")&&
            isBlocked(guide)!=local,"Guide target or screenshot policy incorrect"));
        if(t.ci&&local){
            t.until(()->screenshotHasVjUi(t),"Screen Guide screenshot blank");
            t.mark("Android screenshot shows the Screen Guide controls");
        }
        t.mark("Point to opens Guide with the requested label");
        if(t.ci){
            t.clickButton("Start");
            t.until(()->"com.android.systemui".equals(t.foreground()),"No Android screen consent prompt");
            t.back();
            t.until(()->guide.hasWindowFocus()&&"Sharing cancelled".equals(ScreenGuide.status),"Sharing cancellation not reported");
            t.assertTrue(!ScreenGuide.active&&ScreenGuide.current==null,"Capture active after cancellation");
            t.mark("Android screen sharing cancelled through the system dialog, no capture retained");
            project(t,guide,c);
        }
        t.runOnMainSync(()->guide.voiceResult("Open Wi Fi settings."));
        t.until(()->t.foreground().equals("com.android.settings"),"Screen mic handoff to Wi-Fi settings failed");
        t.returnTo(main);
        t.mark("Screen Guide mic routes simulated app command via private handoff to real Android Wi-Fi settings");
        t.until(()->main.hasWindowFocus(),"Guide did not return to chat");
        t.mark("Guide returns to chat");
        if(t.ci)guideOrder(t,main,c);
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
    static void info(AgentInstrumentation t,String step){
        GuideFrame f=ScreenGuide.current;
        Bundle data=new Bundle();data.putString("stream","\nOBSERVE "+step+" status="+ScreenGuide.status
            +" active="+ScreenGuide.active+" preview="+ScreenGuide.viewing+" blocks="+(f==null?-1:f.labels.getTextBlocks().size())+"\n");
        t.sendStatus(0,data);
    }
    static boolean scroll(AccessibilityNodeInfo node){
        if(node.isScrollable()&&node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;
        for(int k=0;k<node.getChildCount();k++){
            AccessibilityNodeInfo child=node.getChild(k);if(child!=null&&scroll(child))return true;
        }
        return false;
    }
    static boolean visibleText(AgentInstrumentation t,String value){
        AccessibilityNodeInfo root=t.getUiAutomation().getRootInActiveWindow();
        return root!=null&&!root.findAccessibilityNodeInfosByText(value).isEmpty();
    }
    static void guideOrder(AgentInstrumentation t,MainActivity main,Context c)throws Exception{
        Instrumentation.ActivityMonitor m=t.addMonitor(GuideActivity.class.getName(),null,false);
        t.submit(main,"Point to Storage");
        GuideActivity g=(GuideActivity)t.waitForMonitorWithTimeout(m,8000);t.removeMonitor(m);
        t.assertTrue(g!=null,"Second screen session missing");
        t.until(g::hasWindowFocus,"Screen Guide not in foreground");
        consent(t,c);
        t.until(g::hasWindowFocus,"No focus after starting the second capture");
        String command="Open Zomato and place an order for Chicken Biryani from Paradise";
        t.runOnMainSync(()->{
            g.bar.field.setText("");g.primary.performClick();
            t.assertTrue(g.bar.field.getError()!=null,"Empty input was not explained");
            g.bar.field.setText(command);
            t.assertTrue(g.bar.field.getError()==null&&g.primary.getText().toString().equals("Review"),"Stale error or incorrect action");
            g.bar.send.performClick();
        });
        t.until(()->visibleText(t,"Stop sharing and continue?"),"Typed order became a label");
        t.clickButton("Cancel");
        t.until(()->g.hasWindowFocus()&&ScreenGuide.active,"Cancel must keep sharing intact");
        t.assertTrue(ScreenGuide.current==null||!command.equals(ScreenGuide.current.target),"Order string became OCR target");
        t.mark("Empty input error clears, Send recognizes typed Zomato command and Cancel keeps the capture");
        t.runOnMainSync(()->g.voiceResult(command));
        t.until(()->visibleText(t,"Stop sharing and continue?"),"Speech did not route to the same prompt");
        t.clickButton("Cancel");t.until(g::hasWindowFocus,"Speech cancellation failed");
        t.mark("Simulated final Zomato speech uses the same review during a capture");
        t.runOnMainSync(()->{g.showLabel("Open Zomato");g.primary.performClick();});
        t.until(()->g.hasWindowFocus()&&g.commandReview==null&&ScreenGuide.active,"Literal label executed a command");
        t.runOnMainSync(()->{g.bar.field.setText("Find Open Zomato");g.bar.send.performClick();});
        t.assertTrue(g.literalLabel&&g.commandReview==null,"Explicit Find command was forwarded to an app");
        t.mark("OCR picker values and explicit Find stay literal even when the text looks like a command");
        t.runOnMainSync(()->{
            main.input.setText("Saved draft");
            g.bar.field.setText(command);
            g.bar.field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        });
        t.until(()->visibleText(t,"Stop sharing and continue?"),"Keyboard Send did not request review");
        t.clickButton("Continue");
        t.until(()->!ScreenGuide.active&&controls(c)==null&&visibleText(t,"Review Zomato search"),"Did not stop sharing and show the shopping form");
        t.until(()->visibleText(t,"Chicken Biryani")&&visibleText(t,"Paradise"),"Review fields are missing");
        t.assertTrue(t.foreground().equals(c.getPackageName())&&!DiagnosticLog.report(c).contains("Chicken Biryani"),"Leaked private request");
        t.clickButton("Cancel");t.until(main::hasWindowFocus,"No return to Chat after review");
        t.runOnMainSync(()->{
            t.assertTrue(main.input.getText().toString().equals("Saved draft"),"Command replaced chat draft");
            main.input.setText("");
        });
        t.mark("Keyboard Send stops capture before Zomato review, pre-fills both fields and preserves chat draft");
    }
    static void consent(AgentInstrumentation t,Context c)throws Exception{
        t.clickButton("Start");
        t.until(()->"com.android.systemui".equals(t.foreground()),"Permission prompt absent");
        SystemClock.sleep(500);
        if(clickSystem(t,"A single app"))t.until(()->clickSystem(t,"Entire screen"),"Cannot select emulator screen");
        t.until(()->clickSystem(t,"Start now"),"Android did not show Start now");
        t.until(()->ScreenGuide.active&&controls(c)!=null,"Capture service or visible controls missing");
    }
    static void project(AgentInstrumentation t,GuideActivity guide,Context c)throws Exception{
        consent(t,c);
        t.mark("Screen sharing starts with Android consent and visible notification");
        t.runOnMainSync(()->guide.startActivity(new Intent(Settings.ACTION_SETTINGS)));
        t.until(()->t.foreground().equals("com.android.settings"),"Settings unavailable");
        SystemClock.sleep(1300);
        boolean visible=false;Rect row=new Rect();
        for(int i=0;i<4;i++){
            AccessibilityNodeInfo root=t.getUiAutomation().getRootInActiveWindow();
            if(root==null||!"com.android.settings".contentEquals(root.getPackageName()))break;
            for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText("Battery")){
                if("Battery".contentEquals(String.valueOf(n.getText()))&&n.isVisibleToUser()){
                    n.getBoundsInScreen(row);
                    if(row.top>45&&row.bottom<guide.getWindowManager().getMaximumWindowMetrics().getBounds().height()-42)visible=true;
                    else n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());
                }
            }
            if(visible)break;
            if(!scroll(root))break;
            SystemClock.sleep(650);
        }
        long limit=SystemClock.elapsedRealtime()+11500;
        while(visible&&SystemClock.elapsedRealtime()<limit&&(ScreenGuide.current==null||ScreenGuide.current.match==null))SystemClock.sleep(140);
        if(visible&&ScreenGuide.current!=null&&ScreenGuide.current.match!=null){
            t.mark("Live Settings app has a visible Battery row and VJ locates it");
        }else {
            info(t,"Settings observation, label visible="+visible+" row="+row);
            throw new AssertionError("Live Settings label recognition failed");
        }
        t.back();
        t.until(()->guide.hasWindowFocus(),"Settings did not return to VJ");
        t.runOnMainSync(()->guide.startActivity(new Intent().setClassName(t.getContext().getPackageName(),"com.vj.agent.ProjectionFixture")));
        t.until(()->t.getContext().getPackageName().equals(t.foreground()),"Test activity not foreground");
        SystemClock.sleep(1800);
        try{
            t.until(()->ScreenGuide.current!=null&&ScreenGuide.current.match!=null&&ScreenGuide.current.message.contains("top center")
                &&ScreenGuide.current.labels.getText().contains("Storage"),"No unique Battery label in live test screen");
        }catch(AssertionError e){info(t,"Live test screen");throw e;}
        t.mark("Live MediaProjection locates Battery in a separate Android test app");
        t.back();
        t.until(()->guide.hasWindowFocus()&&guide.shown!=null,"Preview lost on return");
        t.runOnMainSync(()->{guide.bar.field.setText("VJMissingTestLabel");guide.search();});
        t.until(()->ScreenGuide.current!=null&&ScreenGuide.current.count==0&&guide.shown==ScreenGuide.current,"Live target did not update");
        t.assertTrue(!DiagnosticLog.report(c).contains("VJMissingTestLabel"),"Screen label logged");
        t.mark("Mid-session target change uses the existing preview without logging the new label");
        t.runOnMainSync(()->guide.voiceResult("Find Storage."));
        t.until(()->ScreenGuide.current!=null&&ScreenGuide.current.match!=null&&ScreenGuide.current.target.equals("Storage")&&guide.shown==ScreenGuide.current,"Spoken Find did not search the last frame");
        t.clickButton("Labels");
        t.until(()->guide.labelsDialog!=null&&guide.labelsDialog.isShowing(),"Labels list missing");
        t.runOnMainSync(()->{
            android.widget.ListView list=guide.labelsDialog.getListView();int pos=-1;
            for(int j=0;j<list.getCount();j++)if("Battery".equalsIgnoreCase(list.getItemAtPosition(j).toString()))pos=j;
            t.assertTrue(pos>=0,"Battery missing from OCR picker");
            list.performItemClick(list.getChildAt(pos),pos,list.getItemIdAtPosition(pos));
        });
        t.until(()->guide.hasWindowFocus()&&ScreenGuide.current!=null&&ScreenGuide.current.target.equalsIgnoreCase("Battery")&&guide.shown==ScreenGuide.current,"Label picker did not retarget preview");
        t.assertTrue(DiagnosticLog.report(c).contains("label_absent")&&!DiagnosticLog.report(c).contains("Storage"),"OCR diagnostics missing or private");
        t.mark("Spoken Find highlights a label in a live screen capture, and tapping Labels retargets it");
        t.runOnMainSync(()->{
            guide.card("VJ_NOTE_TEST");
            guide.preview.ink.moveTo(12,12);guide.preview.ink.lineTo(100,100);guide.preview.invalidate();
        });
        t.assertTrue(!guide.preview.ink.isEmpty()&&guide.note.getVisibility()==View.VISIBLE,"Note or drawing unavailable");
        t.clickButton("Clear");
        t.until(()->guide.note.getVisibility()==View.GONE&&guide.preview.ink.isEmpty(),"Annotations failed to clear");
        t.assertTrue(!DiagnosticLog.report(c).contains("VJ_NOTE_TEST"),"Note in diagnostic report");
        t.mark("Preview note and drawing clear together and stay out of the log");
        t.runOnMainSync(()->{
            guide.read(new Intent().putExtra("shop",new String[]{"Fixture restaurant","Fixture dish"}));
            t.assertTrue(guide.bar.field.getText().toString().equals("Fixture restaurant"),"Restaurant not set");
            guide.shop.performClick();
            t.assertTrue(guide.bar.field.getText().toString().equals("Fixture dish"),"Dish not set");
        });
        t.mark("User advances from restaurant to dish in a guided shopping fixture");
        t.runOnMainSync(()->t.assertTrue(guide.miniParams().getActions().size()==2,"Floating controls missing"));
        t.mark("Floating mode configures Android Pause and Stop actions");

        controls(c).actions[0].actionIntent.send();
        t.until(()->ScreenGuide.paused&&ScreenGuide.current==null&&guide.shown==null,"Pause retained screen");
        controls(c).actions[0].actionIntent.send();
        t.until(()->!ScreenGuide.paused&&ScreenGuide.active,"Resume failed");
        controls(c).actions[1].actionIntent.send();
        t.until(()->!ScreenGuide.active&&ScreenGuide.current==null&&controls(c)==null,"Stop retained screen");
        t.mark("Notification Pause clears preview, Resume reconnects, Stop releases capture");
    }
}
