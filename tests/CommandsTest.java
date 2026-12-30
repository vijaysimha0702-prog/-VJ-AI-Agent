package com.vj.agent;
import java.time.*;
public class CommandsTest{
  static void verify(String s,String type,String arg,long time){
    Commands.Tool result=Commands.parse(s,ZonedDateTime.parse("2026-12-21T18:00:00+05:30[Asia/Kolkata]"));
    if(result==null||!result.type().equals(type)||!result.arg().equals(arg)||result.time()!=time)throw new AssertionError(s+" -> "+result);
  }
  public static void main(String[] args){
    long start=ZonedDateTime.parse("2026-12-21T18:00:00+05:30[Asia/Kolkata]").toInstant().toEpochMilli();
    verify("Open WhatsApp","open","WhatsApp",0);
    verify("Search for Java interview questions","search","Java interview questions",0);
    verify("Set a timer for 5 minutes","timer","",300);
    verify("Timer for 0 minutes","error","Choose a timer between 1 second and 24 hours.",0);
    verify("Alarm at 7:30 pm","alarm","",1170);
    verify("Alarm at 12 am","alarm","",0);
    verify("Remind me in 5 minutes to fill timesheet","reminder","fill timesheet",start+300000);
    verify("Remind me to call my mom in 2 hours","reminder","call my mom",start+7200000);
    verify("Remind me to call my mom","pick","call my mom",0);
    verify("Show reminders","list","",0);
    if(Commands.parse("What is Java?",ZonedDateTime.now())!=null)throw new AssertionError("not a command");
    verify("Set a 5-minute timer","timer","",300);
    verify("Can you please open WhatsApp?","open","WhatsApp",0);
    verify("Hey VJ, set a timer for 2 mins","timer","",120);
    verify("Set a reminder in 10 mins to call Mom","reminder","call Mom",start+600000);
    verify("What time is it?","clock","",0);
    verify("Hello","help","",0);
    verify("Please set an alarm for 7 am.","alarm","",420);
    verify("Could you launch settings?","open","settings",0);
    verify("Open Wi Fi settings.","settings","wifi",0);
    verify("Open Wi‑Fi","settings","wifi",0);
    verify("go to Bluetooth","settings","bluetooth",0);
    verify("Please open the Whats App application","open","Whats App",0);
    verify("Open You Tube and search for Java streams","youtube","Java streams",0);
    verify("Open Google Maps then search for Banjara Hills.","map","Banjara Hills",0);
    verify("Open Chrome and search for phone cases","search","phone cases",0);
    if(!Commands.appKey("Whats App").equals(Commands.appKey("WhatsApp")))throw new AssertionError("spaces");
    if(!"Mobile data".equals(Commands.spokenLabel("Where is Mobile data?")))throw new AssertionError("where");
    if(!"Wi-Fi".equals(Commands.spokenLabel("Tap on Wi-Fi.")))throw new AssertionError("tap");
    if(!"Paradise".equals(CartWorkflow.restaurantOnly("Open Zomato and search for restaurant Paradise.")))throw new AssertionError("restaurant search");
    if(!CartWorkflow.restaurantOnly("Zomato search Paradise and add rice to cart").isEmpty())throw new AssertionError("compound order");
    if(!Commands.voiceRoute("Point to battery")||!Commands.voiceRoute("Remind me in 5 minutes to walk")||Commands.voiceRoute("Send an email"))throw new AssertionError("voice safety");
    System.out.println("32 command parsing and routing checks passed.");
  }
}
