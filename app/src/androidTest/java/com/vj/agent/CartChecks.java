package com.vj.agent;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.speech.SpeechRecognizer;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** No store account or service enabled. Instrumentation operates a local, disposable test menu. */
final class CartChecks {
    static void speak(AgentInstrumentation t,MainActivity a,String words)throws Exception{
        t.until(a::hasWindowFocus,"Speech target is not visible");
        Bundle b=new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,new ArrayList<>(Arrays.asList(words)));
        t.runOnMainSync(()->{
            a.input.setText("");a.lastVoiceDraft="";
            int id=++a.voiceSession;
            a.acceptVoice(id,b);
            a.acceptVoice(id,b); // duplicate result from a closed session
        });t.idle();
    }
    static void voice(AgentInstrumentation t,MainActivity a)throws Exception{
        speak(t,a,"Open Wi-Fi settings");
        t.until(()->t.foreground().equals("com.android.settings"),"Voice result did not open Wi-Fi settings");
        t.returnTo(a);t.mark("Simulated final voice result opens actual Android Wi-Fi settings without Send");
        speak(t,a,"Scroll down");t.clickButton("Close");
        t.mark("A spoken cross-app command opens Voice Access instructions");
        speak(t,a,"Zomato, add Chicken Biryani from Paradise to cart.");
        t.until(()->{
            AccessibilityNodeInfo root=t.getUiAutomation().getRootInActiveWindow();
            return root!=null&&!root.findAccessibilityNodeInfosByText("Chicken Biryani").isEmpty()&&
                !root.findAccessibilityNodeInfosByText("Paradise").isEmpty();
        },"Voice restaurant or dish missing in review");
        t.clickButton("Cancel");
        t.until(a::hasWindowFocus,"Cart review still visible");
        t.assertTrue(!DiagnosticLog.report(a).contains("Chicken Biryani"),"Voice text leaked to test log");
        t.mark("Simulated speech fills exact dish and restaurant, waits for review and cancels without acting");
        speak(t,a,"Send a message to my friend");
        t.runOnMainSync(()->{
            t.assertTrue(a.input.getText().toString().equals("Send a message to my friend"),"Non-navigation speech auto-sent");
            a.input.setText("");
        });
        t.mark("Ordinary dictation stays in the composer");
    }

    final MainActivity a;
    final AgentInstrumentation t;
    final CartWorkflow.Request request=new CartWorkflow.Request("Paradise","Chicken Biryani");
    final CartWorkflow flow=new CartWorkflow(request);
    final AtomicInteger selected=new AtomicInteger(),other=new AtomicInteger();
    LinearLayout page;
    EditText field;
    CartChecks(AgentInstrumentation t,MainActivity a){this.a=a;this.t=t;}
    TextView text(LinearLayout p,String s){
        TextView v=new TextView(a);v.setTextSize(18);v.setText(s);p.addView(v);return v;
    }
    Button button(LinearLayout p,String s,Runnable action){
        Button b=new Button(a);b.setAllCaps(false);b.setText(s);b.setOnClickListener(v->action.run());p.addView(b);return b;
    }
    void search(String hint){
        field=new EditText(a);field.setHint(hint);field.setSingleLine(true);
        field.setShowSoftInputOnFocus(false);page.addView(field);field.requestFocus();
    }
    void dish(String name,boolean target){
        LinearLayout row=new LinearLayout(a);row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        row.setOrientation(LinearLayout.HORIZONTAL);page.addView(row);
        text(row,name);
        button(row,"ADD",()->{
            if(!target){other.incrementAndGet();return;}
            selected.incrementAndGet();row.removeViewAt(1);text(row,"1");button(row,"+",other::incrementAndGet);
        });
    }
    void step(CartWorkflow.Kind expected)throws Exception{
        t.idle();SystemClock.sleep(300);
        t.until(()->t.foreground().equals(a.getPackageName()),"Fixture not visible");
        try(CartControls nodes=new CartControls(a.getPackageName())){
            nodes.read(t.getUiAutomation().getRootInActiveWindow());
            CartWorkflow.Step s=flow.next(new CartWorkflow.Screen(CartWorkflow.TARGET,nodes.nodes));
            t.assertTrue(s.kind()==expected,"Fixture expected "+expected+" got "+s+" at "+flow.stateName()+" controls "+nodes.nodes.size());
            if(expected==CartWorkflow.Kind.DONE||expected==CartWorkflow.Kind.STOP)return;
            String err=nodes.perform(s,request);
            t.assertTrue(err==null,"Android rejected test menu action "+expected+" "+err);
        }
        t.idle();
    }
    static void exercise(AgentInstrumentation t,MainActivity a)throws Exception{
        t.assertTrue(CartAccessibilityService.connected==null,"Accessibility must be opt-in");
        ServiceInfo service=a.getPackageManager().getServiceInfo(new ComponentName(a,CartAccessibilityService.class),0);
        t.assertTrue(android.Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(service.permission),"Service not OS protected");
        t.assertTrue((a.getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)==0,"Debug automation build");
        t.mark("Offline release uses a system-protected, disconnected-by-default accessibility service");
        new CartChecks(t,a).run();
    }
    void run()throws Exception{
        t.runOnMainSync(()->{
            page=new LinearLayout(a);page.setOrientation(LinearLayout.VERTICAL);
            a.setContentView(page);search("Search restaurants");
        });
        try(CartControls c=new CartControls(CartWorkflow.TARGET)){
            t.idle();c.read(t.getUiAutomation().getRootInActiveWindow());
            t.assertTrue(c.nodes.isEmpty(),"Production filter accepted a different package");
        }
        t.mark("Zomato package guard rejects all views of the test app");
        step(CartWorkflow.Kind.TYPE);
        t.runOnMainSync(()->{
            t.assertTrue(field.getText().toString().equals(request.restaurant()),"Failed to enter restaurant");
            button(page,"Paradise Express",other::incrementAndGet);
            button(page,"Paradise",()->{
                page.removeAllViews();text(page,"Paradise");text(page,"Menu");search("Search dishes");
            });
        });
        step(CartWorkflow.Kind.CLICK);step(CartWorkflow.Kind.TYPE);
        t.runOnMainSync(()->{
            t.assertTrue(field.getText().toString().equals(request.item()),"Dish search failed");
            dish("Chicken Biryani Special",false);dish("Chicken Biryani",true);
        });
        step(CartWorkflow.Kind.CLICK);step(CartWorkflow.Kind.DONE);step(CartWorkflow.Kind.STOP);
        t.assertTrue(selected.get()==1&&other.get()==0,"Wrong or repeated Add");
        t.mark("Android test menu uses real text entry, selects exact restaurant, searches exact dish and taps its own ADD exactly once");
        t.mark("Quantity one verified in test menu. Similar restaurant, similar dish and repeat ADD untouched");
    }
}
