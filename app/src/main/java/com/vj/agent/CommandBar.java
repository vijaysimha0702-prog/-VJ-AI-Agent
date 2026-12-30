package com.vj.agent;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

/** Movable compact command bar shared by the assistant and screen guide. */
final class CommandBar extends LinearLayout {
    final TextView handle,mic,send,stop;
    final EditText field;
    boolean compact;
    private float down;
    final int ink=0xff071523;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    CommandBar(Context c,String hint,Runnable speak,Runnable submit,Runnable halt){
        super(c);setGravity(Gravity.CENTER_VERTICAL);setOrientation(HORIZONTAL);
        setPadding(dp(4),dp(3),dp(5),dp(3));
        GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xe0acf0ff,0xf0d2efff});
        glass.setCornerRadius(dp(32));glass.setStroke(dp(1),0x99ffffff);setBackground(glass);setElevation(dp(7));
        handle=action("⌄","Minimize command bar",()->collapse(!compact));
        handle.setTextSize(23);
        handle.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){down=e.getRawX();return true;}
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&compact){float x=e.getRawX()-getWidth()/2f;move(x);return true;}
            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                if(Math.abs(e.getRawX()-down)<dp(9))v.performClick();else if(compact)move(e.getRawX()-getWidth()/2f);
            }
            return true;
        });
        field=new EditText(c);field.setSingleLine();field.setTextSize(16);field.setHint(hint);
        field.setTextColor(ink);field.setHintTextColor(0xff2b4c61);field.setBackground(null);field.setPadding(0,0,0,0);
        field.setSaveEnabled(false);field.setImeOptions(EditorInfo.IME_ACTION_SEND|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEND){submit.run();return true;}return false;});
        addView(field,new LayoutParams(0,dp(46),1));
        mic=action("","Speak a command",()->{if(compact)collapse(false);speak.run();});
        microphone(false);
        send=action("↑","Send",submit);send.setVisibility(GONE);send.setTextSize(23);
        stop=action("■","Stop task",halt);stop.setTextColor(Color.WHITE);stop.setTextSize(17);
        GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(0xff080c13);
        stop.setBackground(new InsetDrawable(circle,dp(4)));stop.setMinHeight(dp(44));
        field.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable text){send.setVisibility(!compact&&text.length()>0?VISIBLE:GONE);}
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
        });
    }
    TextView action(String text,String name,Runnable run){
        TextView button=new TextView(getContext());button.setText(text);button.setTextColor(ink);button.setTextSize(15);
        button.setGravity(Gravity.CENTER);button.setContentDescription(name);button.setFocusable(true);
        button.setOnClickListener(v->run.run());addView(button,new LayoutParams(dp(44),dp(46)));return button;
    }
    void microphone(boolean live){
        mic.setCompoundDrawables(null,null,null,null);
        mic.setText(live?"Mute":"");
        if(!live){
            Drawable icon=getContext().getDrawable(android.R.drawable.ic_btn_speak_now).mutate();
            icon.setTint(ink);icon.setBounds(0,0,dp(23),dp(23));
            mic.setPadding(dp(10),0,0,0);mic.setCompoundDrawables(icon,null,null,null);
        }else mic.setPadding(0,0,0,0);
        mic.setContentDescription(live?"Mute microphone":"Speak a command");
    }
    void move(float x){
        if(!(getParent() instanceof View p))return;
        float limit=Math.max(0,(p.getWidth()-getWidth())/2f-p.getPaddingLeft());
        setTranslationX(Math.max(-limit,Math.min(limit,x-getLeft())));
    }
    void collapse(boolean small){
        compact=small;
        handle.setText(small?"VJ":"⌄");handle.setTextSize(small?15:23);
        handle.setContentDescription(small?"Expand command bar":"Minimize command bar");
        field.setVisibility(small?GONE:VISIBLE);send.setVisibility(!small&&field.length()>0?VISIBLE:GONE);
        if(small)getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
        setTranslationX(0);
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)getLayoutParams();
        p.width=small?LayoutParams.WRAP_CONTENT:LayoutParams.MATCH_PARENT;p.gravity=Gravity.CENTER_HORIZONTAL;
        setLayoutParams(p);
        DiagnosticLog.record(getContext(),DiagnosticLog.id(),"command_bar",small?"MINIMIZED":"EXPANDED","button",0);
    }
}
