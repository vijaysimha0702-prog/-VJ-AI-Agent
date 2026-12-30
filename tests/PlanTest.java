package com.vj.agent;
import java.time.ZonedDateTime;

public class PlanTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("Failed check "+(count+1));count++;}
    static void command(String raw,String type,String arg){
        Commands.Tool tool=Commands.parse(raw,ZonedDateTime.now());
        check(tool!=null&&tool.type().equals(type)&&tool.arg().equals(arg));
    }
    public static void main(String[] args){
        check(Plan.parse("Open WhatsApp then open YouTube").steps.size()==2);
        check(Plan.parse("Open Zomato then pay now")==null);
        check(Plan.parse("Open Camera then send a message")==null);
        check(Plan.parse("open ?; time")==null);
        check(Plan.parse("time;")==null);
        check(Plan.parse("time;time;time;time;time;time;time")==null);
        check(Plan.parse("time;time;time;time;time;time")!=null);
        Plan p=Plan.parse("What time is it AND  THEN\topen Camera");
        check(!p.confirm()&&p.index==0);
        p.paused=true;p.waiting=true;check(!p.confirm()&&p.index==0);
        p.paused=false;check(!p.confirm()&&p.current().equals("open Camera"));
        check(!p.revise("send now"));
        check(!p.revise("open Settings then delete contacts"));
        check(p.revise("Open Wi-Fi settings"));
        p.waiting=true;check(!p.revise("open alarm"));
        check(p.confirm()&&p.current().isEmpty()&&!p.confirm());
        command("open   Wi-Fi settings","settings","wifi");
        command("show Bluetooth settings","settings","bluetooth");
        command("Directions to Jubilee Hills","map","Jubilee Hills");
        command("Search YouTube for Spring Boot","youtube","Spring Boot");
        command("Dial +91 1234 567890","dial","+911234567890");
        command("draft a message I am running late","message","I am running late");
        command("Create a calendar event for Review","calendar","Review");
        check(Commands.parse("call *123#",ZonedDateTime.now())==null);
        check(Plan.position(1,99,100,100).equals("bottom left"));
        System.out.println(count+" plan and phone command checks passed.");
    }
}
