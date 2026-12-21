package com.vj.agent;
import java.util.regex.*;
import java.util.Locale;
import java.time.*;
final class Commands {
    record Tool(String type,String arg,long time) {}
    static Tool parse(String input, ZonedDateTime now){
        String s=input.trim();Matcher m;
        m=Pattern.compile("(?i)^(?:open|launch)\\s+(.+)$").matcher(s);if(m.matches())return new Tool("open",m.group(1).trim(),0);
        m=Pattern.compile("(?i)^(?:search(?: for)?|google|look up)\\s+(.+)$").matcher(s);if(m.matches())return new Tool("search",m.group(1).trim(),0);
        if(s.equalsIgnoreCase("show reminders")||s.equalsIgnoreCase("my reminders"))return new Tool("list","",0);
        m=Pattern.compile("(?i)^(?:set (?:a )?)?timer(?: for)? (\\d{1,5})\\s*(seconds?|minutes?|hours?)$").matcher(s);
        if(m.matches()){long v=Long.parseLong(m.group(1));String unit=m.group(2).toLowerCase(Locale.ROOT);v*=unit.startsWith("hour")?3600:unit.startsWith("min")?60:1;if(v>0&&v<=86400)return new Tool("timer","",v);return new Tool("error","Choose a timer between 1 second and 24 hours.",0);}
        m=Pattern.compile("(?i)^remind me in (\\d{1,5})\\s*(seconds?|minutes?|hours?|days?)\\s+(?:to |about )?(.+)$").matcher(s);
        if(!m.matches())m=Pattern.compile("(?i)^remind me (?:to |about )?(.+?) in (\\d{1,5})\\s*(seconds?|minutes?|hours?|days?)$").matcher(s);
        if(m.matches()){
            boolean first=s.toLowerCase(Locale.ROOT).startsWith("remind me in ");
            long n=Long.parseLong(m.group(first?1:2));String u=m.group(first?2:3).toLowerCase(Locale.ROOT);
            long sec=n*(u.startsWith("day")?86400L:u.startsWith("hour")?3600:u.startsWith("min")?60:1);
            if(sec<=0||sec>31536000)return new Tool("error","Choose a reminder within the next year.",0);
            return new Tool("reminder",m.group(first?3:1),now.toInstant().toEpochMilli()+sec*1000);
        }
        m=Pattern.compile("(?i)^(?:set (?:an? )?)?alarm(?: for| at)?\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$").matcher(s);
        if(m.matches()){
            int h=Integer.parseInt(m.group(1)),min=m.group(2)==null?0:Integer.parseInt(m.group(2));String part=m.group(3);
            if(part!=null){if(h<1||h>12)return new Tool("error","Use a valid 12-hour time.",0);h=h%12+(part.equalsIgnoreCase("pm")?12:0);}
            if(h>23||min>59)return new Tool("error","Use a valid clock time.",0);return new Tool("alarm","",h*60+min);
        }
        if(s.toLowerCase(Locale.ROOT).startsWith("remind me"))return new Tool("pick",s.replaceFirst("(?i)^remind me\\s*(?:to |about )?",""),0);
        return null;
    }
}
