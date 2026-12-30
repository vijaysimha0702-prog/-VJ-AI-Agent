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
public class ScreenGuide extends Service {
    static volatile boolean active;
    static volatile String status="Ready";
    static volatile Bitmap preview;
    final Handler ui=new Handler(Looper.getMainLooper());
    MediaProjection projection;VirtualDisplay display;ImageReader reader;TextRecognizer ocr;
    boolean paused,processing,ending;long last;int epoch;String target;DiagnosticLog.Trace trace;
    public IBinder onBind(Intent i){return null;}
    PendingIntent action(String name){return PendingIntent.getService(this,0,new Intent(this,ScreenGuide.class).setAction(name),PendingIntent.FLAG_IMMUTABLE);}
    Notification card(){
        return new Notification.Builder(this,"screen_guide").setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("VJ • Screen guide").setContentText(status).setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,GuideActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE))
            .addAction(0,paused?"Resume":"Pause",action("toggle")).addAction(0,"Stop",action("stop")).build();
    }
    void update(String message){if(!ending&&!status.equals(message)){status=message;getSystemService(NotificationManager.class).notify(842,card());}}
    public int onStartCommand(Intent i,int flags,int startId){
        if(i==null||"stop".equals(i.getAction())){end("Stopped");return START_NOT_STICKY;}
        if("toggle".equals(i.getAction())){
            if(display==null){end("Stopped");return START_NOT_STICKY;}
            paused=!paused;epoch++;preview=null;
            try{display.setSurface(paused?null:reader.getSurface());trace.log(paused?"PAUSED":"RESUMED","projection");update(paused?"Paused":"Looking for label");}
            catch(RuntimeException e){trace.fail(e);end("Session ended");}
            return START_NOT_STICKY;
        }
        if(active)return START_NOT_STICKY;
        trace=DiagnosticLog.start(this,DiagnosticLog.id(),"screen_guide");
        try{
            target=i.getStringExtra("label");if(target==null||target.isBlank())throw new IllegalArgumentException();
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("screen_guide","Screen guide",NotificationManager.IMPORTANCE_LOW));
            status="Looking for label";startForeground(842,card());
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,i.getParcelableExtra("consent",Intent.class));
            projection.registerCallback(new MediaProjection.Callback(){public void onStop(){end("Sharing ended");}},ui);
            Rect bounds=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
            float scale=Math.min(1f,1440f/Math.max(bounds.width(),bounds.height()));
            int w=(int)(bounds.width()*scale),h=(int)(bounds.height()*scale);
            ocr=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
            reader.setOnImageAvailableListener(this::frame,ui);
            display=projection.createVirtualDisplay("VJ Guide",w,h,getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,ui);
            active=true;ui.postDelayed(()->end("Two-minute session finished"),120000);
        }catch(RuntimeException e){trace.fail(e);end("Screen sharing unavailable");}
        return START_NOT_STICKY;
    }
    public static String checkRecognition() throws Exception {
        Bitmap fixture=Bitmap.createBitmap(800,400,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(fixture);canvas.drawColor(Color.WHITE);
        Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);pen.setColor(Color.BLACK);pen.setTextSize(80);
        canvas.drawText("Settings",30,120,pen);
        TextRecognizer engine=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try{return com.google.android.gms.tasks.Tasks.await(engine.process(InputImage.fromBitmap(fixture,0)),30,java.util.concurrent.TimeUnit.SECONDS).getText();}
        finally{engine.close();fixture.recycle();}
    }
    void frame(ImageReader source){
        if(ending)return;
        try(Image image=source.acquireLatestImage()){
            if(image==null||paused||processing||SystemClock.elapsedRealtime()-last<1200)return;
            last=SystemClock.elapsedRealtime();int generation=epoch;
            Image.Plane plane=image.getPlanes()[0];
            Bitmap padded=Bitmap.createBitmap(plane.getRowStride()/plane.getPixelStride(),image.getHeight(),Bitmap.Config.ARGB_8888);
            padded.copyPixelsFromBuffer(plane.getBuffer());
            Bitmap shot=Bitmap.createBitmap(padded,0,0,image.getWidth(),image.getHeight());
            if(shot!=padded)padded.recycle();
            processing=true;
            ocr.process(InputImage.fromBitmap(shot,0)).addOnCompleteListener(task->{
                processing=false;
                if(ending||paused||epoch!=generation)return;
                if(!task.isSuccessful()){trace.log("ERROR","ocr");end("Could not read screen");return;}
                Rect match=null;int count=0;
                for(Text.TextBlock block:task.getResult().getTextBlocks())for(Text.Line line:block.getLines()){
                    if(target.equalsIgnoreCase(line.getText().trim())){match=line.getBoundingBox();count++;}
                    else for(Text.Element word:line.getElements())if(target.equalsIgnoreCase(word.getText())){match=word.getBoundingBox();count++;}
                }
                if(count!=1||match==null){preview=null;update(count>1?"Multiple matches • choose a longer label":"Label not found on current screen");return;}
                Bitmap marked=shot.copy(Bitmap.Config.ARGB_8888,true);
                Paint paint=new Paint();paint.setColor(0xff40ffbb);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(6);
                new Canvas(marked).drawRect(match,paint);preview=marked;
                update("Match • "+Plan.position(match.centerX(),match.centerY(),shot.getWidth(),shot.getHeight()));
            });
        }catch(RuntimeException e){trace.fail(e);end("Screen unavailable");}
    }
    void end(String reason){if(ending)return;ending=true;active=false;status=reason;preview=null;stopSelf();}
    public void onDestroy(){
        if(!ending)status="Stopped";ending=true;active=false;preview=null;target=null;ui.removeCallbacksAndMessages(null);
        if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(ocr!=null)ocr.close();
        if(trace!=null)trace.log("ENDED","released");super.onDestroy();
    }
}
