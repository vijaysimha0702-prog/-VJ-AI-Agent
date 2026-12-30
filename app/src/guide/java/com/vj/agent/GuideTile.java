package com.vj.agent;
import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.TileService;

/** Android Quick Settings entry point. Opening the tile grants no capture or microphone access. */
public class GuideTile extends TileService {
    @Override public void onClick(){
        super.onClick();
        Runnable open=()->startActivityAndCollapse(PendingIntent.getActivity(this,14,
            new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        if(isLocked())unlockAndRun(open);else open.run();
    }
}
