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

    final List<String> readable=new ArrayList<>();
    final String outcome;
    static String key(String s){
        return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\p{M}]+","");
    }
    public GuideFrame(Bitmap image,Text labels,String target){
        this.image=image;this.labels=labels;this.target=target;
        Set<Rect> hits=new LinkedHashSet<>();
        String wanted=key(target);
        boolean any=false;
        for(Text.TextBlock block:labels.getTextBlocks()){
            for(Text.Line line:block.getLines()){
                String lineText=line.getText().trim();
                if(!key(lineText).isEmpty()){
                    any=true;
                    if(lineText.length()<=120&&readable.size()<48&&!readable.contains(lineText))readable.add(lineText);
                }
                if(wanted.isEmpty())continue;
                // Match whole OCR words, including phrases embedded in a longer label.
                // "Add" never matches "Address". Ambiguous labels never point at one result.
                List<Text.Element> words=line.getElements();
                if(words.isEmpty()){
                    if(key(lineText).equals(wanted)&&line.getBoundingBox()!=null)hits.add(line.getBoundingBox());
                    continue;
                }
                List<String> parts=new ArrayList<>(words.size());
                for(Text.Element word:words)parts.add(key(word.getText()));
                for(int i=0;i<words.size();i++){
                    if(parts.get(i).isEmpty())continue;
                    StringBuilder full=new StringBuilder();Rect bounds=new Rect();
                    for(int j=i;j<words.size();j++){
                        full.append(parts.get(j));
                        if(!wanted.startsWith(full.toString()))break;
                        Rect r=words.get(j).getBoundingBox();
                        if(r!=null)bounds.union(r);
                        if(full.length()==wanted.length()){
                            if(!bounds.isEmpty())hits.add(bounds);
                            break;
                        }
                    }
                }
            }
        }
        count=hits.size();match=count==1?hits.iterator().next():null;
        outcome=match!=null?"unique_label":count>1?"multiple_labels":!any?"no_readable_text":"label_absent";
        message=match!=null?"Match • "+Plan.position(match.centerX(),match.centerY(),image.getWidth(),image.getHeight())
            :count>1?"Several matches • try a longer phrase"
            :!any?"No readable text • check the shared app"
            :"No match • try Labels in VJ";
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
