package com.vj.agent;

import android.content.Context;

final class GuidePace {
    static final String[] OPTIONS={"Deliberate","Balanced","Fast"};
    static int selection(Context c){
        return switch(PrivateStore.get(c,"guide.pace","1")){case "0"->0;case "2"->2;default->1;};
    }
    static boolean save(Context c,int value){return value>=0&&value<3&&PrivateStore.put(c,"guide.pace",Integer.toString(value));}
    static int delay(Context c){return switch(selection(c)){case 0->2200;case 2->650;default->1200;};}
}
