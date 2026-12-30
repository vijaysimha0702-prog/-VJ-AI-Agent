package com.vj.agent;
import java.util.regex.*;
import java.util.Locale;
import java.time.*;
final class Commands {
    static boolean voiceHelp(String s){
        return s.matches("(?i)(?:start |enable |open |show )?(?:voice (?:access|control|navigation)|hands[ -]?free navigation)[.?!]*")||
            s.matches("(?i)(?:tap .+|scroll (?:up|down|left|right)|go back|show numbers|swipe (?:up|down|left|right))[.?!]*");
    }
    static String clean(String input){
        return input.trim().replaceAll("\\s+"," ")
                .replaceFirst("(?i)^(?:(?:hey |hi )?v\\.? ?j\\.?[, ]+)?(?:(?:can|could|would) you )?(?:please )?","").trim();
    }
    static String searchLabel(String input){
        String s=clean(input).replaceFirst("[?!.,]+$","").trim();
        Matcher m=Pattern.compile("(?i)^(?:show me where(?: is)?|point (?:me )?to|find on (?:the )?screen|locate|where(?: is|'s))\\s+(.+)$").matcher(s);
        return m.matches()?m.group(1).trim():null;
    }
    static String spokenLabel(String input){
        String target=searchLabel(input);
        return (target!=null?target:clean(input).replaceFirst("(?i)^(?:find|look for|tap(?: on)?|click(?: on)?|highlight|show me)\\s+",""))
            .replaceFirst("[?.!,]+$","").trim();
    }
    // Classify only a user's input. OCR labels and remembered targets bypass this method.
    static boolean guideHandoff(String input){
        if(input==null||input.isBlank()||input.length()>400)return false;
        String s=clean(input);
        if(searchLabel(s)!=null||s.matches("(?i)^(?:find|tap|click|highlight|look for|show me)\\s+.*"))return false;
        return CartWorkflow.guideShopping(s)||voiceRoute(s)||s.matches("(?i)^ask (?:v\\.? ?j\\.?|offline)[:, ]+.+");
    }
    static String appKey(String s){
        return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replaceAll("[\\s._\\p{Pd}’']+","");
    }
    static String appName(String s){
        return s.replaceFirst("[?!.]+$","").replaceFirst("(?i)^(?:the )?app\\s+","")
            .replaceFirst("(?i)\\s+(?:app|application)(?: please)?$","").replaceFirst("(?i)^the ","").trim();
    }
    static String planVoice(String input){
        String s=clean(input).toLowerCase(Locale.ROOT).replaceFirst("[.!?]+$","");
        return switch(s){
            case "run step","run this step","start step" -> "run";
            case "done","step done","mark done" -> "done";
            case "pause","pause plan" -> "pause";
            case "resume","resume plan" -> "resume";
            case "retry","retry step" -> "retry";
            case "stop","stop plan","stop task" -> "stop";
            default -> "";
        };
    }
    // Resolve a search with an explicit destination before the generic Open command.
    static Tool directSearch(String input){
        String s=clean(input).replaceFirst("[.!?]+$","");
        Matcher m=Pattern.compile("(?i)^(?:open|launch|go to) (you ?tube|(?:google )?maps|google|chrome)(?: app)?(?:,? (?:and then|then|and))?[, ]+(?:search(?: for)?|find|look up|navigate to) (.+)$").matcher(s);
        if(!m.matches()){
            m=Pattern.compile("(?i)^(?:search|find)(?: on| in)? (you ?tube|(?:google )?maps|google|chrome)(?: for)? (.+)$").matcher(s);
            if(!m.matches())return null;
        }
        String q=m.group(2).trim();
        if(q.isEmpty()||Plan.multiple(q))return null;
        return switch(appKey(m.group(1))){
            case "youtube" -> new Tool("youtube",q,0);
            case "maps","googlemaps" -> new Tool("map",q,0);
            default -> new Tool("search",q,0);
        };
    }
    static boolean voiceRoute(String text){
        if(text==null||text.isBlank()||text.length()>400)return false;
        if(voiceHelp(clean(text))||CartWorkflow.isCart(text)||searchLabel(text)!=null||directSearch(text)!=null)return true;
        if(Plan.multiple(text))return Plan.parse(text)!=null;
        Tool t=parse(text,ZonedDateTime.now());
        return t!=null&&switch(t.type()){
            case "settings","clock","list","youtube","map","reminder","pick" -> true;
            case "open" -> !t.arg().matches("(?i).*\\b(and|pay|checkout|purchase|buy|order|send|delete|call)\\b.*");
            default -> false;
        };
    }
    record Tool(String type,String arg,long time) {}
    static Tool parse(String input, ZonedDateTime now){
        String s=clean(input);
        Tool directed=directSearch(s);if(directed!=null)return directed;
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
        s=s.replaceFirst("(?i)^((?:(?:go to|show|open) )?)wi[\\s\\p{Pd}]*fi(?= settings|[?!.]*$)","$1wifi");
        m=Pattern.compile("(?i)^(?:go to |open |show )(wifi|bluetooth)[.!?]*$").matcher(s);
        if(m.matches())return new Tool("settings",m.group(1).toLowerCase(Locale.ROOT),0);
        m=Pattern.compile("(?i)^(?:go to |show |open )?(wifi|bluetooth|display|notification|sound|battery|app) settings[.!?]?$").matcher(s);
        if(m.matches())return new Tool("settings",m.group(1).toLowerCase(Locale.ROOT).replace("-",""),0);
        m=Pattern.compile("(?i)^(?:open|launch)\\s+(.+)$").matcher(s);
        if(m.matches()){
            String name=appName(m.group(1));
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
