package com.vj.agent;
import java.time.ZonedDateTime;
import java.util.*;
final class Plan {
    final List<String> steps = new ArrayList<>();
    int index;
    boolean paused,waiting;
    static Plan parse(String raw){
        String[] chunks=raw.split("(?i)\\s+(?:and\\s+)?then\\s+|\\s*;\\s*",-1);
        if(chunks.length<2||chunks.length>6)return null;
        Plan plan=new Plan();
        for(String chunk:chunks){
            Commands.Tool t=Commands.parse(chunk,ZonedDateTime.now());
            if(t==null||!Arrays.asList("clock","open","search","timer","alarm","reminder","list","pick").contains(t.type()))return null;
            plan.steps.add(chunk.trim());
        }
        return plan;
    }
    String current(){return steps.get(index);}
    boolean confirm(){if(paused||!waiting)return false;waiting=false;return ++index==steps.size();}
    static String position(int x,int y,int width,int height){
        return (y<height/3?"top":y>height*2/3?"bottom":"middle")+" "+(x<width/3?"left":x>width*2/3?"right":"center");
    }
}
