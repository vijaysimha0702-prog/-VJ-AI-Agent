package com.vj.agent;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.view.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

/** A single user-approved capture. Every control, callback and frame transition runs on main. */
public class ScreenGuide extends Service {
    static volatile boolean active,paused,viewing;
    static volatile String status="Ready";
    static volatile GuideFrame current;
    static volatile long deadline;
    final Handler ui=new Handler(Looper.getMainLooper());
    MediaProjection projection;VirtualDisplay display;ImageReader reader;TextRecognizer ocr;
    int scans,hits;
    String lastOutcome="",endCode="system_stopped";
    boolean processing,ending,queued;long last;int epoch;String target;DiagnosticLog.Trace trace;
    public IBinder onBind(Intent i){return null;}
    PendingIntent action(String name){
        return PendingIntent.getService(this,0,new Intent(this,ScreenGuide.class).setAction(name),PendingIntent.FLAG_IMMUTABLE);
    }
    Notification card(){
        return new Notification.Builder(this,"screen_guide").setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("VJ • Screen guide").setContentText(status).setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,GuideActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE))
            .addAction(0,paused?"Resume":"Pause",action("toggle")).addAction(0,"Stop",action("stop")).build();
    }
    void update(String message){
        if(!ending&&!status.equals(message)){
            status=message;
            getSystemService(NotificationManager.class).notify(842,card());
        }
    }
    private void toggle(boolean budget){
        if(display==null){end("Stopped");return;}
        paused=!paused;epoch++;current=null;
        display.setSurface(paused?null:reader.getSurface());
        if(paused)drain();
        trace.log(paused?"PAUSED":"RESUMED",budget?"halfway":"projection");
        update(budget?"One minute left • resume to continue":paused?"Paused":"Looking for label");
    }
    public int onStartCommand(Intent i,int flags,int startId){
        try{
            if(i==null||"stop".equals(i.getAction())){end("Stopped");return START_NOT_STICKY;}
            if("toggle".equals(i.getAction())){toggle(false);return START_NOT_STICKY;}
            if("target".equals(i.getAction())){
                if(!active){end("Start a new session");return START_NOT_STICKY;}
                String value=i.getStringExtra("label");
                if(value!=null&&!value.isBlank()&&value.length()<=120){
                    target=value;epoch++;trace.log("UPDATED","label");
                    if(current!=null){current=current.find(target);trace.log("FIND",current.outcome);}
                    update(paused?"Paused":current==null?"Looking for label":current.message);
                }
                return START_NOT_STICKY;
            }
            if(active)return START_NOT_STICKY;
            String session=i.getStringExtra("run");
            trace=DiagnosticLog.start(this,session==null?DiagnosticLog.id():session,"screen_guide");
            target=i.getStringExtra("label");if(target==null||target.isBlank())throw new IllegalArgumentException();
            NotificationManager manager=getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel("screen_guide","Screen guide",NotificationManager.IMPORTANCE_LOW));
            if(!manager.areNotificationsEnabled()||manager.getNotificationChannel("screen_guide").getImportance()==NotificationManager.IMPORTANCE_NONE){
                trace.log("BLOCKED","notification_channel");end("Enable screen guide notifications");return START_NOT_STICKY;
            }
            paused=false;current=null;status="Looking for label";startForeground(842,card());
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,i.getParcelableExtra("consent",Intent.class));
            projection.registerCallback(new MediaProjection.Callback(){public void onStop(){end("Sharing ended");}},ui);
            Rect bounds=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
            float scale=Math.min(1f,1440f/Math.max(bounds.width(),bounds.height()));
            int w=(int)(bounds.width()*scale),h=(int)(bounds.height()*scale);
            ocr=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
            reader.setOnImageAvailableListener(source->queue(),ui);
            display=projection.createVirtualDisplay("VJ Guide",w,h,getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,ui);
            if(display==null)throw new IllegalStateException();
            active=true;deadline=SystemClock.elapsedRealtime()+120000;
            trace.log("SHARING","started");
            ui.postDelayed(()->{
                try{if(active&&!paused)toggle(true);}catch(RuntimeException e){trace.fail(e);end("Session ended");}
            },60000);
            ui.postDelayed(()->end("Two-minute session finished"),120000);
        }catch(RuntimeException e){if(trace!=null)trace.fail(e);end("Screen sharing unavailable");}
        return START_NOT_STICKY;
    }
    void drain(){
        if(reader!=null)try(Image ignored=reader.acquireLatestImage()){}catch(IllegalStateException ignored){}
    }
    void queue(){
        if(ending)return;
        if(paused||viewing){drain();return;}
        if(queued)return;
        queued=true;
        int interval=GuidePace.delay(this);
        ui.postDelayed(this::frame,Math.max(processing?100:0,last+interval-SystemClock.elapsedRealtime()));
    }
    // Small Android windows can render row labels at barely 10 pixels per glyph.
    // Keep bounding boxes and preview in the same pixel space as the OCR input.
    static Bitmap prepare(Bitmap source){
        int w=source.getWidth(),h=source.getHeight();
        int longest=Math.max(w,h);
        if(longest>=1200)return source;
        float factor=Math.min(3f,1600f/longest);
        Bitmap enlarged=Bitmap.createScaledBitmap(source,Math.round(factor*w),Math.round(factor*h),true);
        if(enlarged!=source)source.recycle();
        return enlarged;
    }
    void frame(){
        queued=false;
        if(ending)return;
        if(paused||viewing){drain();return;}
        if(processing){queue();return;}
        if(SystemClock.elapsedRealtime()>=deadline){end("Session finished");return;}
        try(Image image=reader.acquireLatestImage()){
            if(image==null)return;
            last=SystemClock.elapsedRealtime();int generation=epoch;
            Image.Plane plane=image.getPlanes()[0];
            Bitmap padded=Bitmap.createBitmap(plane.getRowStride()/plane.getPixelStride(),image.getHeight(),Bitmap.Config.ARGB_8888);
            padded.copyPixelsFromBuffer(plane.getBuffer());
            Bitmap full=Bitmap.createBitmap(padded,0,0,image.getWidth(),image.getHeight());
            if(full!=padded)padded.recycle();
            Bitmap shot=prepare(full);
            processing=true;
            ocr.process(InputImage.fromBitmap(shot,0)).addOnCompleteListener(task->{
                processing=false;
                if(ending||paused||viewing||epoch!=generation)return;
                if(!task.isSuccessful()){trace.log("ERROR","ocr");end("Could not read screen");return;}
                try{
                    GuideFrame next=new GuideFrame(shot,task.getResult(),target);
                    scans++;
                    if(next.match!=null)hits++;
                    if(!next.outcome.equals(lastOutcome)||scans%12==0){
                        trace.log("FRAME",next.outcome);lastOutcome=next.outcome;
                    }
                    current=next;update(next.message);
                }catch(RuntimeException e){trace.fail(e);end("Screen unavailable");}
            });
        }catch(RuntimeException e){trace.fail(e);end("Screen unavailable");}
    }
    void end(String reason){
        if(ending)return;
        endCode=switch(reason){
            case "Stopped" -> "user_stop";
            case "Two-minute session finished","Session finished" -> "time_limit";
            case "Sharing ended" -> "projection_revoked";
            case "Enable screen guide notifications" -> "notifications_disabled";
            default -> "session_error";
        };
        ending=true;active=false;paused=false;status=reason;current=null;stopSelf();
    }
    public void onDestroy(){
        if(!ending)status="Stopped";
        ending=true;active=false;paused=false;current=null;target=null;ui.removeCallbacksAndMessages(null);
        if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(ocr!=null)ocr.close();
        if(trace!=null){
            trace.log("SUMMARY","frames_"+scans+".matches_"+hits);
            trace.log("ENDED",endCode);
        }
        super.onDestroy();
    }
}
