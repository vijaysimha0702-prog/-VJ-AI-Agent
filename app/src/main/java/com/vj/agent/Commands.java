package com.vj.agent;
import java.util.regex.*;
import java.util.Locale;
import java.time.*;
final class Commands {
    static boolean voiceHelp(String s){
        return s.matches("(?i)(?:start |enable |open |show )?(?:voice (?:access|control|navigation)|hands[ -]?free navigation)[.?!]*")||
            s.matches("(?i)(?:tap .+|scroll (?:up|down|left|right)|go back|show numbers|swipe (?:up|down|left|right))[.?!]*");
    }
    static boolean voiceRoute(String text){
        if(text==null||text.isBlank()||text.length()>400)return false;
        if(voiceHelp(text)||CartWorkflow.isCart(text))return true;
        if(Plan.multiple(text))return Plan.parse(text)!=null;
        Tool t=parse(text,ZonedDateTime.now());
        return t!=null&&switch(t.type()){
            case "settings","clock","list" -> true;
            case "open" -> !t.arg().matches("(?i).*\\b(and|pay|checkout|purchase|buy|order|send|delete|call)\\b.*");
            default -> false;
        };
    }
    record Tool(String type,String arg,long time) {}
    static Tool parse(String input, ZonedDateTime now){
        String s=input.trim().replaceAll("\\s+"," ").replaceFirst("(?i)^(?:(?:hey |hi )?vj[, ]+)?(?:(?:can|could|would) you )?(?:please )?","").trim();
        Matcher m;
        if(s.matches("(?i)(?:hi|hello|hey|help|what can you do)[?!.]*"))return new Tool("help","",0);
        if(s.matches("(?i)(?:what(?:'s| is) (?:the )?(?:current )?(?:time|date)|what time is it|today's date|time|date)[?!.]*"))
            return new Tool("clock","",0);
        s=s.replaceFirst("(?i)^set (?:a )?(\\d+)\\s*[- ]?\\s*(seconds?|minutes?|hours?|mins?|secs?|hrs?) timer[.!?]?$","timer for $1 $2")
            .replaceFirst("(?i)^set (?:a )?reminder (?:for )?","remind me ");
        if(s.matches("(?i)^(?:set |timer |alarm |remind me |show reminders|my reminders).*"))
            s=s.replaceFirst("[.!?]$","").replaceFirst("(?i)(\\d)\\s*mins?\\b","$1 minutes").replaceFirst("(?i)(\\d)\\s*secs?\\b","$1 seconds").replaceFirst("(?i)(\\d)\\s*hrs?\\b","$1 hours");
        m=Pattern.compile("(?i)^(?:find (?:on (?:google )?maps |directions to )|directions to |navigate to |map )(.+)$").matcher(s);
        if(m.matches())return new Tool("map",m.group(1).trim(),0);
        m=Pattern.compile("(?i)^(?:search (?:on )?youtube(?: for)? |youtube )(.+)$").matcher(s);
        if(m.matches())return new Tool("youtube",m.group(1).trim(),0);
        m=Pattern.compile("(?i)^(?:dial|call) (\\+?[0-9][0-9 -]{2,21})$").matcher(s);
        if(m.matches())return new Tool("dial",m.group(1).replaceAll("[- ]",""),0);
        m=Pattern.compile("(?i)^(?:draft (?:a )?(?:text|message)|compose (?:a )?message)\\s+(.+)$").matcher(s);
        if(m.matches())return new Tool("message",m.group(1).trim(),0);
        m=Pattern.compile("(?i)^(?:create |add |draft )(?:a )?calendar event(?: for)?\\s+(.+)$").matcher(s);
        if(m.matches())return new Tool("calendar",m.group(1).trim(),0);
        m=Pattern.compile("(?i)^(?:show |open )?(wi-?fi|bluetooth|display|notification|sound|battery|app) settings[.!?]?$").matcher(s);
        if(m.matches())return new Tool("settings",m.group(1).toLowerCase(Locale.ROOT).replace("-",""),0);
        m=Pattern.compile("(?i)^(?:open|launch)\\s+(.+)$").matcher(s);
        if(m.matches()){
            String name=m.group(1).replaceFirst("[?!.]+$","").trim();
            return name.isEmpty()?new Tool("error","Enter the name of an app.",0):new Tool("open",name,0);
        }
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
