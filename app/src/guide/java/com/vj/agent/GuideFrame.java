package com.vj.agent;

import android.graphics.*;
import com.google.mlkit.vision.text.Text;
import java.util.*;

/** One volatile snapshot. Neither text nor pixels are persisted, logged or treated as commands. */
public final class GuideFrame {
    final Bitmap image;
    final Text labels;
    public final Rect match;
    public final int count;
    public final String message;
    final String target;

    public GuideFrame(Bitmap image,Text labels,String target){
        this.image=image;this.labels=labels;this.target=target;
        List<Rect> hits=new ArrayList<>();
        for(Text.TextBlock block:labels.getTextBlocks()){
            for(Text.Line line:block.getLines()){
                if(target.equalsIgnoreCase(line.getText().trim()))hits.add(line.getBoundingBox());
                else for(Text.Element word:line.getElements()){
                    if(target.equalsIgnoreCase(word.getText()))hits.add(word.getBoundingBox());
                }
            }
        }
        count=hits.size();match=count==1?hits.get(0):null;
        message=match==null?(count>1?"Multiple matches • use a longer label":"Label not found on last screen")
            :"Match • "+Plan.position(match.centerX(),match.centerY(),image.getWidth(),image.getHeight());
    }
    GuideFrame find(String label){return new GuideFrame(image,labels,label);}
    public Bitmap annotated(){
        Bitmap out=image.copy(Bitmap.Config.ARGB_8888,true);
        if(match==null)return out;
        Canvas canvas=new Canvas(out);
        Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);pen.setStyle(Paint.Style.STROKE);
        pen.setColor(0xff081725);pen.setStrokeWidth(10);canvas.drawRect(match,pen);
        pen.setColor(0xff40ffbb);pen.setStrokeWidth(6);canvas.drawRect(match,pen);
        int dir=match.centerX()>image.getWidth()/2?-1:1;
        float x=(dir==1?match.right:match.left)+dir*6,y=match.centerY();
        Path arrow=new Path();arrow.moveTo(x,y);arrow.lineTo(x+dir*24,y-15);arrow.lineTo(x+dir*24,y+15);arrow.close();
        pen.setStyle(Paint.Style.FILL);canvas.drawPath(arrow,pen);canvas.drawLine(x+dir*20,y,x+dir*72,y,pen);
        return out;
    }
}
