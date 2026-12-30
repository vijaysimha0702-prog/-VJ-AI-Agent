package com.vj.agent;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.AlarmClock;
import android.speech.RecognizerIntent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.graphics.Bitmap;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Device/emulator smoke and integration tests. No paid APIs or external accounts. */
public class AgentInstrumentation extends Instrumentation {
    private final List<String> passed = new ArrayList<>();
    boolean ci;
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments);ci=arguments!=null&&"emulator".equals(arguments.getString("vj_ci")); start(); }

    void assertTrue(boolean value, String description) {
        if (!value) throw new AssertionError(description);
    }
    void mark(String text) {
        passed.add(text);
        Bundle status = new Bundle();
        status.putString("stream", "\nPASS: " + text);
        sendStatus(0, status);
    }
    void idle() { waitForIdleSync(); }
    void until(BooleanSupplier condition, String message) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 12000;
        while (SystemClock.elapsedRealtime() < deadline) {
            idle();
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(message);
    }
    String response(MainActivity a) {
        AtomicReference<String> last = new AtomicReference<>("");
        runOnMainSync(() -> last.set(a.lastReply));
        return last.get();
    }
    void submit(MainActivity a, String text) {
        runOnMainSync(() -> { a.input.setText(text); a.send.performClick(); });
        idle();
    }
    void clickButton(String text) throws Exception {
        until(() -> {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            if (root == null) return false;
            for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(text)) {
                if (node.getText() != null && text.equalsIgnoreCase(node.getText().toString()) && node.isEnabled() && node.isClickable()) {
                    return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
            }
            return false;
        }, "Dialog button not clickable: "+text);
    }
    private Intent capture(MainActivity a, Runnable action, String label) throws Exception {
        AtomicReference<Intent> seen = new AtomicReference<>();
        ActivityMonitor monitor = new ActivityMonitor() {
            @Override public ActivityResult onStartActivity(Intent intent) {
                seen.set(new Intent(intent));
                return new ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        addMonitor(monitor);
        try {
            runOnMainSync(action);
            idle();
            assertTrue(seen.get()!=null, "No intent for "+label);
            return seen.get();
        } finally { removeMonitor(monitor); }
    }
    private MainActivity launch() {
        return (MainActivity) startActivitySync(new Intent(getTargetContext(), MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    String foreground(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        return root==null?"":String.valueOf(root.getPackageName());
    }
    void back(){
        getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
    }
    void returnTo(MainActivity main) throws Exception {
        runOnMainSync(()->main.startActivity(new Intent(main,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        until(()->foreground().equals(main.getPackageName())&&main.hasWindowFocus(),"Return to VJ failed");
    }
    private void guideActions(MainActivity main,Context c)throws Exception{
        submit(main,"Open WhatsApp then open YouTube");
        clickButton("Start plan");
        until(()->main.plan!=null,"App plan not started");
        assertTrue(main.plan.steps.equals(Arrays.asList("Open WhatsApp","open YouTube")),"App targets changed");
        clickButton("Run step");
        until(()->response(main).contains("couldn't find")&&!main.plan.waiting,"Missing WhatsApp incorrectly marked successful");
        submit(main,"Change step to Open Wi-Fi settings");
        until(()->main.plan.current().equals("Open Wi-Fi settings"),"New instruction not applied");
        clickButton("Run step");
        until(()->foreground().equals("com.android.settings"),"Android Wi-Fi settings did not come to foreground");
        returnTo(main);
        clickButton("Done");until(()->main.plan.index==1,"Step 2 not offered");
        clickButton("Stop");until(()->main.plan==null,"Stop didn't cancel YouTube");
        mark("Missing WhatsApp blocks progress, revision opens real Wi-Fi settings, Stop cancels YouTube");

        submit(main,"Remind me in 10 minutes to fill my timesheet then open Camera");
        clickButton("Start plan");until(()->main.plan!=null,"Reminder plan not ready");
        clickButton("Run step");clickButton("Cancel");
        until(()->!main.plan.waiting&&response(main).contains("cancelled"),"Cancelled step was confirmable");
        assertTrue(ReminderStore.list(c).length()==0,"Cancelled reminder was stored");
        clickButton("Stop");until(()->main.plan==null,"Plan not stopped");
        mark("Cancelling a reminder keeps the plan on the same step");

        submit(main,"Draft a message This is a test");
        clickButton("Cancel");idle();
        assertTrue(foreground().equals(c.getPackageName()),"Cancelled draft left app");
        submit(main,"Dial 1234567890");clickButton("Cancel");idle();
        submit(main,"Create a calendar event for Review");clickButton("Cancel");idle();
        assertTrue(foreground().equals(c.getPackageName()),"Draft left app without approval");
        mark("Message, dialer and calendar drafts offer cancellation before handoff");
        Intent maps=capture(main,()->{main.input.setText("Directions to Hyderabad");main.submitInput();},"maps");
        Intent videos=capture(main,()->{main.input.setText("Search YouTube for Java & Spring");main.submitInput();},"youtube");
        assertTrue(maps.getDataString().equals("geo:0,0?q=Hyderabad")&&videos.getData().getQueryParameter("search_query").equals("Java & Spring"),"Search arguments changed");
        mark("Maps and YouTube handoff intents encode the query");
        runOnMainSync(()->main.onRequestPermissionsResult(61,new String[]{Manifest.permission.RECORD_AUDIO},new int[]{PackageManager.PERMISSION_DENIED}));
        assertTrue(response(main).contains("Microphone permission denied")&&main.localRecognizer==null,"Mic denial missing");
        mark("Simulated microphone denial leaves typing available");
        String prompt="PRIVATE_TEST_INSTRUCTION";
        AtomicReference<String> generated=new AtomicReference<>();
        AiEngine saved=main.nano;
        int oldStatus=main.modelStatus;
        CountDownLatch entered=new CountDownLatch(1),released=new CountDownLatch(1);
        runOnMainSync(()->{
            main.privateWrite("instructions",prompt);
            main.nano=new AiEngine(){
                public int status(){return AVAILABLE;}
                public void download(Progress p){}
                public String generate(String text,String image)throws Exception{
                    generated.set(text);
                    if(text.contains("Cancel my next answer")){
                        entered.countDown();
                        try{released.await(12,TimeUnit.SECONDS);}catch(InterruptedException ex){}
                        return "STALE_RESPONSE";
                    }
                    return "Fixture on device";
                }
            };main.modelStatus=AiEngine.AVAILABLE;
        });
        submit(main,"Explain my lesson");
        until(()->response(main).equals("Fixture on device"),"Local engine integration failed");
        assertTrue(generated.get().contains(prompt)&&!DiagnosticLog.report(c).contains(prompt),"Preferences missing or logged");
        submit(main,"Cancel my next answer");
        assertTrue(entered.await(12,TimeUnit.SECONDS),"Fake model didn't start");
        runOnMainSync(()->main.bar.stop.performClick());released.countDown();
        main.worker.submit(()->{}).get(12,TimeUnit.SECONDS);idle();
        assertTrue(!main.busy&&!response(main).contains("STALE_RESPONSE"),"Stale model output rendered");
        runOnMainSync(()->{main.nano=saved;main.modelStatus=oldStatus;main.privateRemove("instructions");main.checkModel(false);});
        mark("Mock on-device AI applies private instructions and discards replies after Stop");
    }
    private void liveAlarm(MainActivity main,Context c)throws Exception{
        submit(main,"Remind me in 8 seconds to check delivery");
        clickButton("Schedule");
        until(()->ReminderStore.list(c).length()==1,"Short alarm not registered");
        int expected=ReminderStore.list(c).getJSONObject(0).getInt("id");
        // Android can batch this inexact alarm. Do not invoke the receiver or grant
        // exact-alarm permission in tests. Record the real delivery latency.
        long started=SystemClock.elapsedRealtime();
        long deadline=started+45_000;
        while(SystemClock.elapsedRealtime()<deadline){
            for(android.service.notification.StatusBarNotification event:c.getSystemService(NotificationManager.class).getActiveNotifications()){
                if(event.getId()==expected&&"check delivery".equals(event.getNotification().extras.getString(Notification.EXTRA_TEXT))){
                    until(()->ReminderStore.list(c).length()==0,"Delivered alarm still pending");
                    c.getSystemService(NotificationManager.class).cancel(expected);
                    mark("Real scheduled notification delivered without invoking receiver in test, elapsed "+(SystemClock.elapsedRealtime()-started)+" ms");
                    return;
                }
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("Scheduled reminder missed the test window. Pending="+
            ReminderStore.contains(ReminderStore.list(c),expected)+" notifications="+
            c.getSystemService(NotificationManager.class).areNotificationsEnabled());
    }

    // Render only the empty layout of the disposable CI device, never a shared screen.
    private void renderWelcome(MainActivity main){
        if(!ci||!BuildConfig.GUIDE||main.history.length()!=0)return;
        AtomicReference<Bitmap> preview=new AtomicReference<>();
        runOnMainSync(()->{
            if(main.history.length()!=0||main.input.length()>0)return;
            int w=main.root.getWidth(),h=main.root.getHeight();if(w<=0||h<=0)return;
            Bitmap b=Bitmap.createBitmap(390,390*h/w,Bitmap.Config.ARGB_8888);
            android.graphics.Canvas view=new android.graphics.Canvas(b);view.scale(390f/w,390f/w);
            main.root.draw(view);preview.set(b);
        });
        if(preview.get()==null)return;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        preview.get().compress(Bitmap.CompressFormat.PNG,100,out);preview.get().recycle();
        String data=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
        for(int i=0;i<data.length();i+=850){
            Bundle status=new Bundle();
            status.putString("stream","\nVJ_WELCOME="+data.substring(i,Math.min(data.length(),i+850))+"\n");
            sendStatus(0,status);
        }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        MainActivity a=null;
        try {
            Context c = getTargetContext();
            if(Build.VERSION.SDK_INT>=33) getUiAutomation().grantRuntimePermission(c.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
            ReminderStore.clear(c);PrivateStore.clear(c);DiagnosticLog.setEnabled(c,true);
            a=launch(); idle();
            MainActivity main=a;
            assertTrue(main.input!=null && main.send!=null, "Missing input or send");
            mark("App launches; chat composer is present");
            renderWelcome(main);

            submit(main,"What is VJ?");
            assertTrue(response(main).contains("Connect a model")||response(main).contains("On-device AI is not ready"),"Disconnected model guidance missing");
            mark("Disconnected chat provides setup guidance");

            if(BuildConfig.OFFLINE_ONLY){
                runOnMainSync(()->assertTrue(main.input.getText().toString().equals("What is VJ?"),"Draft lost"));
                mark("Unavailable offline model preserves draft");
            }
            submit(main,"Hello");
            assertTrue(response(main).contains("Open Camera"),"Offline help missing");
            submit(main,"What time is it?");
            assertTrue(response(main).contains("•"),"Local time unavailable");
            mark("Help and time work without an AI provider");
            assertTrue(Plan.parse("Open Camera then pay now")==null,"Unsafe partial plan accepted");
            assertTrue(Plan.position(10,90,100,100).equals("bottom left"),"Screen region incorrect");
            submit(main,"What time is it then open Camera");
            clickButton("Start plan");
            until(()->main.plan!=null,"Plan not started");
            clickButton("Run step");until(()->main.plan.waiting,"Missing confirmation");
            clickButton("Pause");until(()->main.plan.paused,"Pause failed");
            clickButton("Resume");until(()->!main.plan.paused,"Resume failed");
            clickButton("Done");until(()->main.plan.index==1,"Step failed");
            if(BuildConfig.GUIDE){
                clickButton("Run step");
                until(()->foreground().toLowerCase(Locale.ROOT).contains("camera"),"Camera did not reach foreground");
                mark("Camera package reached foreground");
                returnTo(main);
                clickButton("Done");until(()->main.plan==null,"Camera plan not finished");
                assertTrue(response(main).contains("confirmed all steps"),"Missing plan completion");
                mark("Time plan opens real Camera, returns to VJ and waits for Done");
                guideActions(main,c);
            }else {clickButton("Stop");until(()->main.plan==null,"Stop failed");}
            mark("Reviewed plan, manual verification, pause, resume and stop");
            Intent search=capture(main,()->{main.input.setText("Search for Java");main.send.performClick();},"search");
            assertTrue(Intent.ACTION_VIEW.equals(search.getAction()) && search.getDataString().contains("q=Java"),"Wrong browser intent");
            mark("Web search creates correct browser intent");

            Intent timer=capture(main,()->{main.input.setText("Can you set a 5-minute timer?");main.send.performClick();},"timer");
            assertTrue(AlarmClock.ACTION_SET_TIMER.equals(timer.getAction()) && timer.getIntExtra(AlarmClock.EXTRA_LENGTH,0)==300&&!timer.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI,true),"Wrong timer intent");
            mark("Timer intent targets Clock with confirmation and correct duration");

            Intent alarm=capture(main,()->{main.input.setText("Alarm at 7:30 pm");main.send.performClick();},"alarm");
            assertTrue(AlarmClock.ACTION_SET_ALARM.equals(alarm.getAction())&&alarm.getIntExtra(AlarmClock.EXTRA_HOUR,0)==19&&alarm.getIntExtra(AlarmClock.EXTRA_MINUTES,0)==30,"Wrong alarm time");
            mark("Alarm intent targets Clock with correct hour and minute");

            List<ResolveInfo> installed=c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
            ResolveInfo other=null;
            for(ResolveInfo r:installed)if(!r.activityInfo.packageName.equals(c.getPackageName())&&!r.activityInfo.packageName.endsWith(".test")&&installed.stream().filter(x->x.activityInfo.packageName.equals(r.activityInfo.packageName)).count()==1){other=r;break;}
            assertTrue(other!=null,"No installed launcher for app test");
            final String packageName=other.activityInfo.packageName;
            Intent open=capture(main,()->{main.input.setText("Open "+packageName);main.send.performClick();},"app open");
            assertTrue(open.getComponent()!=null&&packageName.equals(open.getComponent().getPackageName()),"Wrong app component");
            mark("Installed app command resolves target intent");

            if(!BuildConfig.OFFLINE_ONLY){
            Intent speech=capture(main,main::externalVoice,"voice");
            assertTrue(RecognizerIntent.ACTION_RECOGNIZE_SPEECH.equals(speech.getAction()),"Voice provider intent wrong");
            runOnMainSync(()->{ArrayList<String> words=new ArrayList<>();words.add("Open Camera");main.onActivityResult(40,Activity.RESULT_OK,new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,words));});
            AtomicReference<String> voiceText=new AtomicReference<>();
            runOnMainSync(()->voiceText.set(main.input.getText().toString()));
            assertTrue("Open Camera".equals(voiceText.get()),"Voice transcript not inserted");
            mark("Voice intent and simulated transcript handoff");
            }

            Intent attach=capture(main,main::attach,"attach");
            assertTrue(Intent.ACTION_OPEN_DOCUMENT.equals(attach.getAction()),"Document picker action incorrect");
            mark("Attachment picker intent");
            Intent camera=capture(main,main::camera,"camera");
            assertTrue(android.provider.MediaStore.ACTION_IMAGE_CAPTURE.equals(camera.getAction()),"Camera intent wrong");
            mark("Camera capture intent");
            String office=OfficeText.extract(new ByteArrayInputStream(zipFixture("word/document.xml","<w:document xmlns:w=\"urn:test\"><w:body><w:p><w:r><w:t>VJ office fixture</w:t></w:r></w:p></w:body></w:document>")),"sample.docx");
            assertTrue(office.contains("VJ office fixture"),"Word text extraction incorrect");
            mark("DOCX extraction from test document");
            ByteArrayOutputStream docx=new ByteArrayOutputStream();DocumentExport.word(docx,"Original VJ report < & >");
            assertTrue(OfficeText.extract(new ByteArrayInputStream(docx.toByteArray()),"output.docx").contains("Original VJ report < & >"),"DOCX round trip failed");
            mark("Creates editable Word document and reads it back");
            ByteArrayOutputStream pdf=new ByteArrayOutputStream();DocumentExport.pdf(pdf,"Original VJ report");
            assertTrue(new String(pdf.toByteArray(),0,5,StandardCharsets.UTF_8).equals("%PDF-"),"PDF output invalid");
            mark("Creates PDF document");
            String extracted=ResearchTool.parse("{\"query\":{\"pages\":[{\"index\":1,\"title\":\"Fixture article\",\"fullurl\":\"https://en.wikipedia.org/wiki/Fixture\",\"extract\":\"Source text\"}]}}");
            assertTrue(extracted.contains("Source text")&&extracted.contains("https://en.wikipedia.org/wiki/Fixture"),"Research link missing");
            mark("Research response parsing preserves source URLs (fixture)");
            submit(main,"Remember that I like short answers");
            clickButton("Save");
            until(()->response(main).contains("Preference saved"),"Preference not saved");
            submit(main,"Show my preferences");
            assertTrue(response(main).contains("I like short answers"),"Memory not shown");
            submit(main,"Forget my preferences");
            assertTrue(response(main).contains("removed"),"Memory not deleted");
            mark("Explicit preference save, recall and forget");
            submit(main,"Open Zomato and search for restaurant Paradise and add Chicken Biryani to cart");
            if(BuildConfig.GUIDE){clickButton("Cancel");mark("Reviewed Zomato guidance can be cancelled without actions");}
            else if(BuildConfig.CART_ENABLED){clickButton("Cancel");mark("Cart task presents user review before opening Zomato");}
            else {assertTrue(response(main).contains("not included"),"Starter did not block cart automation");mark("Starter explicitly blocks accessibility automation");}
            Intent export=capture(main,main::exportReply,"export");
            assertTrue(Intent.ACTION_CREATE_DOCUMENT.equals(export.getAction())&&"text/plain".equals(export.getType()),"Export intent incorrect");
            mark("Text export chooser intent");

            JSONArray old=ReminderStore.list(c);
            long beforeReminder=System.currentTimeMillis();submit(main,"Remind me in 10 minutes to fill my timesheet");
            clickButton("Schedule");
            until(()->ReminderStore.list(c).length()==old.length()+1,"Reminder not scheduled");
            JSONObject reminder=ReminderStore.list(c).getJSONObject(0);
            assertTrue("fill my timesheet".equals(reminder.getString("label"))&&reminder.getLong("when")>=beforeReminder+600000&&reminder.getLong("when")<=System.currentTimeMillis()+600000,"Reminder values wrong");
            int id=reminder.getInt("id");
            PendingIntent existing=PendingIntent.getBroadcast(c,id,new Intent(c,ReminderReceiver.class).putExtra("id",id),PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);
            assertTrue(existing!=null,"Alarm PendingIntent absent");
            mark("Timesheet reminder saves correct 10-minute deadline and alarm pending intent");

            ReminderStore.remove(c,id);assertTrue(ReminderStore.list(c).length()==0,"Reminder cancellation failed");
            mark("Reminder cancellation clears storage");
            int notificationId=ReminderStore.add(c,"CI notification fixture",System.currentTimeMillis()+60_000);
            String linked=ReminderStore.list(c).getJSONObject(0).getString("run");
            runOnMainSync(()->new BootReceiver().onReceive(c,new Intent(Intent.ACTION_BOOT_COMPLETED)));
            runOnMainSync(()->new ReminderReceiver().onReceive(c,new Intent(c,ReminderReceiver.class).putExtra("id",notificationId)));
            until(()->Arrays.stream(c.getSystemService(NotificationManager.class).getActiveNotifications()).anyMatch(n->n.getId()==notificationId),"Notification not delivered");
            assertTrue(ReminderStore.list(c).length()==0,"Fired reminder still saved");
            c.getSystemService(NotificationManager.class).cancel(notificationId);
            mark("Manually invoked reminder receiver posts a real Android notification and clears completed entry");

            JSONArray logs=DiagnosticLog.entries(c);
            Set<String> phases=new HashSet<>();
            for(int k=0;k<logs.length();k++){
                JSONObject event=logs.getJSONObject(k);
                if(linked.equals(event.optString("run")))phases.add(event.optString("feature")+"."+event.optString("event"));
            }
            assertTrue(phases.contains("alarm_manager.REGISTERED")&&phases.contains("reminder_restore.REGISTERED")&&phases.contains("reminder_delivery.NOTIFICATION_POSTED"),"Reminder trace lost across services");
            mark("Correlated reminder registration, reboot restore and notification dispatch");
            DiagnosticLog.Trace probe=DiagnosticLog.start(c,DiagnosticLog.id(),"failure_test");
            probe.fail(new IOException("SECRET_DIAGNOSTIC_PAYLOAD"));
            JSONObject parsed=new JSONObject(DiagnosticLog.report(c));
            assertTrue(parsed.getJSONObject("event_counts").optInt("ERROR")>0&&!parsed.toString().contains("SECRET_DIAGNOSTIC_PAYLOAD"),"Failure summary or redaction failed");
            mark("Error summary and exception message redaction");
            String secret="unique-private-fixture-2026";
            assertTrue(PrivateStore.put(c,"privacy.test",secret),"Private encryption write failed");
            String stored=c.getSharedPreferences(PrivateStore.FILE,0).getString("privacy.test","");
            assertTrue(stored.startsWith("v1:")&&!stored.contains(secret)&&secret.equals(PrivateStore.get(c,"privacy.test","")),"Private vault round trip failed");
            assertTrue(PrivateStore.put(c,"privacy.test",secret)&&!stored.equals(c.getSharedPreferences(PrivateStore.FILE,0).getString("privacy.test","")),"Encryption IV reused");
            c.getSharedPreferences(PrivateStore.FILE,0).edit().putString("privacy.swapped",stored).commit();
            assertTrue("blocked".equals(PrivateStore.get(c,"privacy.swapped","blocked")),"AAD did not block ciphertext swap");
            mark("Android Keystore encryption, randomized ciphertext and authenticated key binding");
            c.getSharedPreferences("privacy_legacy",0).edit().putString("legacy",secret).commit();
            assertTrue(secret.equals(PrivateStore.migrate(c,c.getSharedPreferences("privacy_legacy",0),"legacy","privacy.migrated",""))&&!c.getSharedPreferences("privacy_legacy",0).contains("legacy"),"Legacy migration failed");
            assertTrue(!main.getPreferences(0).contains("history")&&c.getSharedPreferences(PrivateStore.FILE,0).getString("activity.history","").startsWith("v1:"),"History is not encrypted");
            mark("Legacy plaintext migration and encrypted chat history");
            assertTrue((c.getApplicationInfo().flags&ApplicationInfo.FLAG_ALLOW_BACKUP)==0,"Backup enabled");
            boolean local=ScreenPrivacy.adjustable();
            boolean secure=(main.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0;
            assertTrue(secure!=local,"Unexpected default screenshot policy");
            mark(local?"Backup disabled and local screenshots enabled":"App backup disabled and chat screen protected");
            String report=DiagnosticLog.report(c);
            assertTrue(report.contains("TOOL_SELECTED")&&report.contains("HANDOFF")&&report.contains("SCHEDULED")&&!report.contains("Chicken Biryani")&&!report.contains("test VJ")&&!report.contains("Java"),"Diagnostic report contains private text or lacks meaningful test events");
            assertTrue(c.getSharedPreferences(PrivateStore.FILE,0).getString(DiagnosticLog.KEY,"").startsWith("v1:"),"Test report stored in plaintext");
            mark("Local test diagnostics capture structured action outcomes without prompt, reminder or shopping text");
            int priorEvents=DiagnosticLog.entries(c).length();DiagnosticLog.setEnabled(c,false);
            DiagnosticLog.record(c,DiagnosticLog.id(),"fixture","PAUSED_TEST","metadata",1);
            assertTrue(DiagnosticLog.entries(c).length()==priorEvents,"Paused test logging still recorded");
            DiagnosticLog.setEnabled(c,true);
            assertTrue(DiagnosticLog.note(c,DiagnosticLog.id(),"Expected result vs actual result")&&DiagnosticLog.report(c).contains("Expected result vs actual result"),"Manual test note not stored");
            mark("Test logging pause and explicit manual notes");
            Intent reportExport=capture(main,()->main.saveDiagnosticReport(DiagnosticLog.report(c)),"diagnostic report export");
            assertTrue(Intent.ACTION_CREATE_DOCUMENT.equals(reportExport.getAction())&&"application/json".equals(reportExport.getType())&&"VJ-test-report.json".equals(reportExport.getStringExtra(Intent.EXTRA_TITLE)),"Test report export chooser incorrect");
            mark("User-controlled JSON report export");
            if(!BuildConfig.CART_ENABLED){
                PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SERVICES|PackageManager.GET_PERMISSIONS);
                assertTrue(info.services==null||Arrays.stream(info.services).noneMatch(x->x.name.endsWith("CartAccessibilityService")||Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(x.permission)),"Starter contains AccessibilityService");
                if(BuildConfig.GUIDE){
                    assertTrue(Arrays.asList(info.requestedPermissions).contains(Manifest.permission.RECORD_AUDIO),"Voice permission missing");
                    assertTrue(Arrays.stream(info.services).anyMatch(x->x.name.endsWith(".ScreenGuide")&&!x.exported),"Guide service absent or exported");
                    Intent intent=capture(main,main::screenGuide,"screen guide");
                    assertTrue(intent.getComponent().getClassName().endsWith(".GuideActivity"),"Guide screen missing");
                    mark("Guide voice permission, internal screen service and launch intent");
                    Class.forName("com.vj.agent.GuideChecks").getMethod("exercise",AgentInstrumentation.class,MainActivity.class).invoke(null,this,main);
                }else assertTrue(info.requestedPermissions==null||!Arrays.asList(info.requestedPermissions).contains(Manifest.permission.RECORD_AUDIO),"Starter requests microphone access");
                submit(main,"Open Zomato and search for restaurant Test restaurant and add Test item to cart");
                if(BuildConfig.GUIDE)clickButton("Cancel");else assertTrue(response(main).contains("not included"),"Starter exposes automation");
                mark("Accessibility service absent and automated cart blocked");
            }
            if(BuildConfig.OFFLINE_ONLY){
                assertTrue(c.checkSelfPermission(Manifest.permission.INTERNET)==PackageManager.PERMISSION_DENIED,"Offline APK has internet permission");
                boolean blocked=false;try{new RemoteAi("https://example.com/v1","model","").validate();}catch(IOException e){blocked=true;}
                assertTrue(blocked,"Offline APK allows a remote model");
                mark("Offline package has no Internet permission and rejects model servers");
                submit(main,"Research private fixture");
                assertTrue(response(main).contains("disabled"),"Offline research not blocked");
                mark("Offline direct research blocked");
            }
            if(!BuildConfig.OFFLINE_ONLY){
            for(RemoteAi bad:List.of(new RemoteAi("http://example.com/v1","model",""),new RemoteAi("http://127.0.0.1:1234/v1","model","secret"),new RemoteAi("https://user:pass@example.com/v1","model",""))){
                boolean rejected=false;try{bad.validate();}catch(IOException e){rejected=true;}assertTrue(rejected,"Insecure model connection accepted");
            }
            mark("Model endpoint rejects public HTTP, unencrypted keys and credentials in URLs");
            try(MockServer mock=new MockServer()){
                runOnMainSync(()->{main.remote=new RemoteAi("http://127.0.0.1:"+mock.port()+"/v1","ci-model","");main.checkModel(false);});
                submit(main,"Private text should stay local");
                clickButton("Cancel");
                until(()->response(main).equals("Request not sent."),"Remote consent cancellation not shown");
                assertTrue(mock.requests.isEmpty(),"Cancelled remote request reached provider");
                mark("Remote chat requires explicit per-request consent");
                mock.respond("Fixture AI says hello");
                submit(main,"Explain AI simply");
                clickButton("Send once");
                until(()->response(main).equals("Fixture AI says hello"),"Chat response not displayed");
                JSONObject req=mock.request();
                assertTrue("ci-model".equals(req.getString("model"))&&req.getJSONArray("messages").getJSONObject(0).getString("content").contains("Explain AI simply"),"Wrong model request");
                assertTrue(!req.toString().contains("Private text should stay local"),"Default remote request leaked chat history");
                mark("End-to-end approved chat request, with historical context excluded by default (mock model)");

                mock.respond("Fixture document answer");
                runOnMainSync(()->{main.attachmentName="notes.txt";main.attachmentText="VJ_DOCUMENT_FIXTURE";});
                submit(main,"Summarize notes");
                clickButton("Send once");
                until(()->response(main).equals("Fixture document answer"),"Document reply missing");
                assertTrue(mock.request().getJSONArray("messages").getJSONObject(0).getString("content").contains("VJ_DOCUMENT_FIXTURE"),"Attached document lost");
                mark("Text attachment reaches model and response renders (mock model)");

                Bitmap image=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888);ByteArrayOutputStream data=new ByteArrayOutputStream();image.compress(Bitmap.CompressFormat.JPEG,85,data);image.recycle();
                mock.respond("Fixture image answer");
                runOnMainSync(()->{main.attachmentName="image.jpg";main.attachmentImage=Base64.encodeToString(data.toByteArray(),Base64.NO_WRAP);});
                submit(main,"Describe this image");
                clickButton("Send once");
                until(()->response(main).equals("Fixture image answer"),"Image reply missing");
                JSONArray content=mock.request().getJSONArray("messages").getJSONObject(0).getJSONArray("content");
                assertTrue(content.getJSONObject(1).getJSONObject("image_url").getString("url").startsWith("data:image/jpeg;base64,"),"Image data not included");
                mark("Multimodal image payload and model reply (mock model)");

                mock.respond("ACTION: open Settings");
                submit(main,"I would like to go to my settings");
                clickButton("Send once");
                clickButton("Cancel");
                until(()->response(main).equals("Action cancelled."),"Model action did not require confirmation");
                mark("Model-proposed action prompts for user confirmation and can be cancelled");
                mock.request();

                RemoteAi mediaProvider=new RemoteAi("http://127.0.0.1:"+mock.port()+"/v1","ci-model","");
                byte[] fixtureImage=data.toByteArray();
                String encoded=Base64.encodeToString(fixtureImage,Base64.NO_WRAP);
                mock.respondRaw(new JSONObject().put("data",new JSONArray().put(new JSONObject().put("b64_json",encoded))).toString());
                assertTrue(Arrays.equals(fixtureImage,MediaTools.generateImage(mediaProvider,"fixture-image-model","Paint a garden")),"Image generation result invalid");
                assertTrue(mock.request().getString("model").equals("fixture-image-model"),"Image model ID missing");
                mark("Image generation route returns model image bytes (mock server)");

                mock.respondRaw(new JSONObject().put("data",new JSONArray().put(new JSONObject().put("b64_json",encoded))).toString());
                assertTrue(Arrays.equals(fixtureImage,MediaTools.editImage(mediaProvider,"fixture-image-model","Make sky blue",fixtureImage)),"Image edit response invalid");
                assertTrue(mock.request().getString("_multipart").contains("Make sky blue"),"Image edit prompt missing");
                mark("Image edit multipart input and output (mock server)");

                mock.respondRaw("{\"text\":\"Fixture transcript\"}");
                assertTrue("Fixture transcript".equals(MediaTools.transcribe(mediaProvider,"fixture-audio-model","record.wav","audio/wav",new byte[]{1,2,3})),"Audio transcript invalid");
                assertTrue(mock.request().getString("_multipart").contains("fixture-audio-model"),"Audio model ID missing");
                mark("Audio transcription multipart input and response (mock server)");

                mock.fail();
                submit(main,"Please try another response");
                clickButton("Send once");
                until(()->response(main).contains("HTTP 503"),"Model failure not reported");
                mark("Model HTTP failure results in recoverable error");
            }
            }
            if(local){
                CartChecks.voice(this,main);
                liveAlarm(main,c);
            }
            if(local&&ci)runOnMainSync(()->ScreenPrivacy.toggle(main));
            ActivityMonitor recreation=addMonitor(MainActivity.class.getName(),null,false);
            runOnMainSync(main::recreate);
            MainActivity reopened=(MainActivity)waitForMonitorWithTimeout(recreation,12000);
            removeMonitor(recreation);
            assertTrue(reopened!=null&&reopened!=main,"Missing recreated activity");
            until(reopened::hasWindowFocus,"Recreated activity did not gain focus");
            AtomicReference<Integer> count=new AtomicReference<>(0);runOnMainSync(()->count.set(reopened.history.length()));
            assertTrue(count.get()>0,"Chat history lost after activity recreation");
            mark("Encrypted chat history survives activity recreation");
            if(local&&ci){
                assertTrue((reopened.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"Block preference lost");
                mark("Screenshot blocking survives activity recreation");
            }
            runOnMainSync(reopened::wipePrivateData);clickButton("Delete all");
            until(()->c.getSharedPreferences(PrivateStore.FILE,0).getAll().isEmpty(),"Private vault not cleared");
            assertTrue(ReminderStore.list(c).length()==0,"Reminders not cleared");assertTrue(DiagnosticLog.entries(c).length()==0,"Test log not cleared");
            if(local&&ci)assertTrue((reopened.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)==0,"Screenshot setting did not reset");
            mark("Delete all wipes encrypted vault and reminders");
            if(BuildConfig.CART_ENABLED&&local)CartChecks.exercise(this,reopened);
            result.putString("stream","\nVJ_TESTS_PASSED: "+passed.size()+" Android checks\n"+String.join("\n",passed)+"\n");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable e){
            if(e.getCause()!=null)e=e.getCause();
            result.putString("stream","\nVJ_TESTS_FAILED after "+passed.size()+" checks: "+e+"\n"+android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED,result);
        }
    }

    static byte[] zipFixture(String path,String contents)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(bytes)){
            zip.putNextEntry(new java.util.zip.ZipEntry(path));zip.write(contents.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }return bytes.toByteArray();
    }
    /** A deliberately deterministic local HTTP fixture, never a real AI model. */
    static class MockServer implements AutoCloseable {
        final ServerSocket server;
        final ExecutorService executor=Executors.newSingleThreadExecutor();
        final BlockingQueue<String> responses=new LinkedBlockingQueue<>();
        final BlockingQueue<JSONObject> requests=new LinkedBlockingQueue<>();
        MockServer() throws IOException{
            server=new ServerSocket(0,10,InetAddress.getByName("127.0.0.1"));
            executor.execute(()->{while(!server.isClosed())try(Socket socket=server.accept()){
                socket.setSoTimeout(10000);BufferedInputStream in=new BufferedInputStream(socket.getInputStream());
                int length=0;String line;
                while(!(line=readLine(in)).isEmpty())if(line.toLowerCase(Locale.ROOT).startsWith("content-length:"))length=Integer.parseInt(line.substring(15).trim());
                byte[] body=new byte[length];int pos=0;while(pos<length){int n=in.read(body,pos,length-pos);if(n<0)throw new EOFException();pos+=n;}
                String raw=new String(body,StandardCharsets.UTF_8);requests.put(raw.trim().startsWith("{")?new JSONObject(raw):new JSONObject().put("_multipart",raw));
                String answer=responses.poll(10,TimeUnit.SECONDS);boolean failure=answer==null||answer.equals("__FAIL__");
                byte[] payload=(failure?"{}":answer.startsWith("__RAW__")?answer.substring(7):new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",answer)))).toString()).getBytes(StandardCharsets.UTF_8);
                OutputStream out=socket.getOutputStream();out.write(("HTTP/1.1 "+(failure?"503 Service Unavailable":"200 OK")+"\r\nContent-Type: application/json\r\nContent-Length: "+payload.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(payload);out.flush();
            }catch(Exception e){if(!server.isClosed())android.util.Log.e("VJTest","Mock HTTP error",e);}});
        }
        static String readLine(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();int n;while((n=in.read())!=-1&&n!='\n'){if(n!='\r')b.write(n);}if(n==-1&&b.size()==0)throw new EOFException();return b.toString("UTF-8");}
        int port(){return server.getLocalPort();}
        void respond(String value){responses.add(value);}
        void fail(){responses.add("__FAIL__");}
        void respondRaw(String json){responses.add("__RAW__"+json);}
        JSONObject request()throws Exception{JSONObject obj=requests.poll(10,TimeUnit.SECONDS);if(obj==null)throw new AssertionError("Mock server did not receive request");return obj;}
        public void close()throws IOException{server.close();executor.shutdownNow();}
    }
}
