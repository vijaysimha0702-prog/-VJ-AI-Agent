package com.vj.agent;
import java.util.*;
public final class CartWorkflowTest {
 static int tests=0;
 static CartWorkflow.Node n(int id,int parent,String text,boolean click,boolean edit,boolean scroll,int top,int bottom){return new CartWorkflow.Node(id,parent,text,"","",click,edit,scroll,true,top,bottom);}
 static CartWorkflow.Screen screen(CartWorkflow.Node... n){return new CartWorkflow.Screen(CartWorkflow.TARGET,List.of(n));}
 static final CartWorkflow.Request REQUEST=new CartWorkflow.Request("Paradise","Chicken Biryani");
 static final CartWorkflow.Screen SEARCH=screen(n(0,-1,"Search restaurants",true,true,false,0,50));
 static final CartWorkflow.Screen RESULTS=screen(n(0,-1,"Paradise",true,false,false,100,160));
 static final CartWorkflow.Screen MENU=screen(n(0,-1,"Paradise",false,false,false,0,40),n(1,-1,"",false,false,false,80,180),n(2,1,"Chicken Biryani",false,false,false,90,130),n(3,1,"ADD",true,false,false,120,170));
 static final CartWorkflow.Screen CONFIRMED=screen(n(0,-1,"Paradise",false,false,false,0,40),n(1,-1,"",false,false,false,80,180),n(2,1,"Chicken Biryani",false,false,false,90,130),n(3,1,"1",false,false,false,120,140),n(4,1,"+",true,false,false,140,170));
 static void check(boolean b,String msg){tests++;if(!b)throw new AssertionError(msg);}
 static CartWorkflow atMenu(){CartWorkflow w=new CartWorkflow(REQUEST);w.next(SEARCH);w.next(RESULTS);return w;}
 static void kind(CartWorkflow.Step s,CartWorkflow.Kind k,String name){check(s.kind()==k,name+" got "+s);}
 public static void main(String[] args){
  CartWorkflow w=new CartWorkflow(REQUEST);
  CartWorkflow.Step a=w.next(SEARCH);kind(a,CartWorkflow.Kind.TYPE,"search");check(a.value().equals("Paradise"),"exact restaurant text");
  a=w.next(RESULTS);kind(a,CartWorkflow.Kind.CLICK,"restaurant");check(a.node()==0,"exact restaurant node");
  a=w.next(MENU);kind(a,CartWorkflow.Kind.CLICK,"item");check(a.node()==3,"item-scoped Add");
  kind(w.next(CONFIRMED),CartWorkflow.Kind.DONE,"verified cart");
  kind(w.next(CONFIRMED),CartWorkflow.Kind.STOP,"terminal no second add");
  w=new CartWorkflow(REQUEST);kind(w.next(new CartWorkflow.Screen("other.app",List.of())),CartWorkflow.Kind.STOP,"other app rejected");
  w=new CartWorkflow(REQUEST);kind(w.next(screen(n(0,-1,"Search",true,true,false,0,40),n(1,-1,"Pay now",true,false,false,80,100))),CartWorkflow.Kind.STOP,"payment screen blocked");
  w=new CartWorkflow(REQUEST);w.next(SEARCH);kind(w.next(screen(n(0,-1,"Paradise",true,false,false,0,40),n(1,-1,"Paradise",true,false,false,80,120))),CartWorkflow.Kind.STOP,"ambiguous restaurant");
  w=new CartWorkflow(REQUEST);w.next(SEARCH);kind(w.next(screen(n(0,-1,"Paradise Cafe",true,false,false,0,40))),CartWorkflow.Kind.WAIT,"no similar name click");
  w=atMenu();kind(w.next(screen(n(0,-1,"Paradise",false,false,false,0,40),n(1,-1,"Chicken Biryani",false,false,false,50,100),n(2,-1,"ADD",true,false,false,400,460))),CartWorkflow.Kind.WAIT,"unrelated Add rejected");
  w=atMenu();kind(w.next(CONFIRMED),CartWorkflow.Kind.STOP,"existing cart quantity");
  w=atMenu();w.next(MENU);kind(w.next(MENU),CartWorkflow.Kind.WAIT,"one Add only while waiting");
  kind(w.next(screen(n(0,-1,"Customize your item",true,false,false,0,40))),CartWorkflow.Kind.STOP,"customization stop");
  w=atMenu();kind(w.next(screen(n(0,-1,"Paradise",false,false,false,0,40),n(1,-1,"Chicken Biryani",false,false,false,80,120),n(2,-1,"Chicken Biryani",false,false,false,180,200))),CartWorkflow.Kind.STOP,"ambiguous menu item");
  CartWorkflow.Request p=CartWorkflow.parse("Open Zomato and search for restaurant Paradise and add Chicken Biryani to cart");
  check(p!=null&&p.restaurant().equals("Paradise")&&p.item().equals("Chicken Biryani"),"natural language parser: "+p);
  p=CartWorkflow.parse("In Zomato add Chicken Biryani from Paradise to cart");check(p!=null&&p.item().equals("Chicken Biryani")&&p.restaurant().equals("Paradise"),"add from parser");
  check(CartWorkflow.parse("Open Zomato")==null,"missing item handled by form");
  System.out.println("VJ_CART_TESTS_PASSED: "+tests+" checks");
 }
}
