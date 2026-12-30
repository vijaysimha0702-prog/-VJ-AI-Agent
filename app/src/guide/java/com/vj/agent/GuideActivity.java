package com.vj.agent;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.media.projection.*;
import android.view.*;
import android.widget.*;
public class GuideActivity extends Activity {
    EditText label;TextView status;ImageView preview;
    final Handler ui=new Handler(Looper.getMainLooper());
    final Runnable refresh=new Runnable(){public void run(){
        status.setText(ScreenGuide.status);
        preview.setImageBitmap(ScreenGuide.preview);
        ui.postDelayed(this,650);
    }};
    protected void onCreate(Bundle b){
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(42,55,42,32);panel.setBackgroundColor(0xff0c1321);setContentView(panel);
        TextView title=new TextView(this);title.setText("Find a label on screen");title.setTextSize(24);panel.addView(title);
        TextView hint=new TextView(this);hint.setText("Enter an English label such as Settings. Choose one app in Android’s sharing dialog. VJ checks visible text locally for up to 2 minutes. Avoid sensitive screens. Return here to see the highlight. No automatic taps.");hint.setPadding(0,24,0,24);panel.addView(hint);
        label=new EditText(this);label.setSingleLine();label.setSaveEnabled(false);label.setHint("Label to find");panel.addView(label);
        LinearLayout bar=new LinearLayout(this);panel.addView(bar);
        button(bar,"Start",()->{
            if(ScreenGuide.active){status.setText("Stop the current session first");return;}
            if(label.getText().toString().trim().isEmpty()){label.setError("Enter a label");return;}
            if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},9);return;}
            startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),81);
        });
        button(bar,"Pause / resume",()->{if(ScreenGuide.active)startService(new Intent(this,ScreenGuide.class).setAction("toggle"));});
        button(bar,"Stop",()->stopService(new Intent(this,ScreenGuide.class)));
        status=new TextView(this);status.setTextSize(17);status.setTextColor(0xff63e3be);panel.addView(status);
        preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);panel.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
    }
    void button(LinearLayout row,String name,Runnable r){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setOnClickListener(v->r.run());row.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
    public void onRequestPermissionsResult(int code,String[] p,int[] grants){super.onRequestPermissionsResult(code,p,grants);Toast.makeText(this,getSystemService(NotificationManager.class).areNotificationsEnabled()?"Tap Start to choose an app":"Enable notifications for visible Stop controls",1).show();}
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==81&&result==RESULT_OK&&data!=null)startForegroundService(new Intent(this,ScreenGuide.class).putExtra("consent",data).putExtra("label",label.getText().toString().trim()));
    }
    protected void onResume(){super.onResume();ui.post(refresh);}
    protected void onPause(){ui.removeCallbacks(refresh);preview.setImageDrawable(null);super.onPause();}
}
