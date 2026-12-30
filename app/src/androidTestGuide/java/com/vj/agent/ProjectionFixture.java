package com.vj.agent;
import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

/** A separate activity installed only inside the test APK. No access to VJ's private data. */
public class ProjectionFixture extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout panel=new LinearLayout(this);panel.setBackgroundColor(Color.WHITE);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        for(String s:new String[]{"Battery","Storage","Display"}){
            TextView label=new TextView(this);label.setText(s);label.setTextSize(33);label.setTextColor(Color.BLACK);
            label.setGravity(Gravity.CENTER);panel.addView(label,new LinearLayout.LayoutParams(-1,0,1f));
        }
        setContentView(panel);
    }
}
