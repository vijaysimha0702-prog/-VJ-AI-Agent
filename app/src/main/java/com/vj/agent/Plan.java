package com.vj.agent;

import java.time.ZonedDateTime;
import java.util.*;
import java.util.regex.Pattern;

/** Only explicit commands can form a plan. No model output or OCR text is executed. */
final class Plan {
    static final Pattern SEPARATOR=Pattern.compile("(?i)\\s+(?:and\\s+)?then\\s+|\\s*;\\s*");
    private static final List<String> ALLOWED=Arrays.asList("clock","open","search","timer","alarm","reminder",
            "list","pick","map","youtube","dial","message","calendar","settings");
    final List<String> steps=new ArrayList<>();
    int index;
    boolean paused,waiting;

    static boolean multiple(String text){return SEPARATOR.matcher(text).find();}
    static boolean supported(String text){
        if(text==null||text.isBlank()||text.length()>4000||multiple(text))return false;
        Commands.Tool t=Commands.parse(text,ZonedDateTime.now());
        return t!=null&&ALLOWED.contains(t.type());
    }
    static Plan parse(String raw){
        if(raw==null||raw.length()>4000)return null;
        String[] chunks=SEPARATOR.split(raw,-1);
        if(chunks.length<2||chunks.length>6)return null;
        Plan plan=new Plan();
        for(String chunk:chunks){
            if(!supported(chunk))return null;
            plan.steps.add(chunk.trim());
        }
        return plan;
    }
    String current(){return index<steps.size()?steps.get(index):"";}
    boolean revise(String replacement){
        if(waiting||index>=steps.size()||!supported(replacement))return false;
        steps.set(index,replacement.trim());
        return true;
    }
    boolean confirm(){
        if(paused||!waiting||index>=steps.size())return false;
        waiting=false;
        return ++index==steps.size();
    }
    static String position(int x,int y,int width,int height){
        return (y<height/3?"top":y>height*2/3?"bottom":"middle")+" "+(x<width/3?"left":x>width*2/3?"right":"center");
    }
}
