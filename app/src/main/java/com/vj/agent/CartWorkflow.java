package com.vj.agent;

import java.util.*;
import java.util.regex.*;
/** Pure, bounded shopping state machine. Never returns checkout/payment actions. */
final class CartWorkflow {
    static final String TARGET="com.application.zomato";
    record Request(String restaurant,String item) {
        Request { restaurant=restaurant.trim(); item=item.trim();
            if(restaurant.isEmpty()||item.isEmpty()||restaurant.length()>120||item.length()>120)throw new IllegalArgumentException("Enter exact restaurant and item names"); }
    }
    static Request parse(String text) {
        if(!text.toLowerCase(Locale.ROOT).contains("zomato"))return null;
        Matcher m=Pattern.compile("(?i).*?(?:search(?: for)?|find)\\s+(?:restaurant\\s+)?(.+?)\\s+(?:and|then)\\s+(?:pick|select|add|choose)\\s+(.+?)\\s*(?:and add (?:it )?(?:in|to) (?:the )?cart|(?:in|to) (?:the )?cart)?$").matcher(text.trim());
        if(m.matches())try{return new Request(m.group(1),m.group(2));}catch(IllegalArgumentException ignored){}
        m=Pattern.compile("(?i).*?add\\s+(.+?)\\s+from\\s+(.+?)\\s+(?:to|in)\\s+(?:the )?cart.*").matcher(text.trim());
        if(m.matches())try{return new Request(m.group(2),m.group(1));}catch(IllegalArgumentException ignored){}
        return null;
    }
    record Node(int id,int parent,String text,String description,String hint,boolean clickable,boolean editable,boolean scrollable,boolean enabled,int top,int bottom) {
        String label(){return normalize(text+" "+description+" "+hint);}
        boolean exact(String x){String n=normalize(x);return normalize(text).equals(n)||normalize(description).equals(n);}
    }
    record Screen(String pkg,List<Node> nodes) {}
    enum Kind { CLICK, TYPE, SCROLL, WAIT, DONE, STOP }
    record Step(Kind kind,int node,String value) {}
    enum State { FIND_SEARCH, ENTER_SEARCH, RESULTS, RESTAURANT_MENU, ITEM_MENU, VERIFY, TERMINAL }
    private State state=State.FIND_SEARCH;
    String stateName(){return state.name();}
    private final Request request;
    private int scrolls,waits,steps;
    private boolean added;
    private String baseline="";
    CartWorkflow(Request r){request=r;}
    static String normalize(String s){return s==null?"":s.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");}
    private Step stop(String reason){state=State.TERMINAL;return new Step(Kind.STOP,-1,reason);}
    private Step waitFor(String reason){if(++waits>10)return stop(reason);return new Step(Kind.WAIT,-1,reason);}
    private Step action(Kind kind,Node node,String text,State next){state=next;waits=0;return new Step(kind,node.id,text);}
    private List<Node> find(Screen s,java.util.function.Predicate<Node> p){return s.nodes.stream().filter(n->n.enabled&&p.test(n)).toList();}
    private Node lookup(Screen s,int id){for(Node n:s.nodes)if(n.id==id)return n;return null;}
    private Node clickable(Screen s,Node n){for(int i=0;n!=null&&i<4;i++,n=lookup(s,n.parent))if(n.clickable&&n.enabled&&!danger(n.label()))return n;return null;}
    private boolean danger(String text){return text.matches(".*\\b(checkout|pay now|place order|confirm order|proceed to pay|payment|buy now|replace cart|clear cart|remove item|login|log in|sign in|otp|password)\\b.*");}
    private boolean blocked(Screen s){return s.nodes.stream().anyMatch(n->n.enabled&&n.exact("Place order"))||s.nodes.stream().anyMatch(n->n.enabled&&(n.exact("Pay now")||n.exact("Replace cart")||n.exact("Clear cart")||n.exact("Confirm order")||n.exact("Enter OTP")||n.exact("Customize your item")));}
    private List<Node> editors(Screen s){return find(s,n->n.editable && n.label().contains("search")&&!danger(n.label()));}
    private List<Node> searchButtons(Screen s){return find(s,n->!n.editable && n.label().contains("search")&&!danger(n.label())&&clickable(s,n)!=null).stream().map(n->clickable(s,n)).distinct().toList();}
    private List<Node> exactTargets(Screen s,String text){return find(s,n->n.exact(text));}
    private boolean descendant(Screen s,Node n,Node ancestor){for(int k=0;n!=null&&k<8;k++,n=lookup(s,n.parent))if(n.id==ancestor.id)return true;return false;}
    private Node itemRow(Screen s,Node item,boolean needsAdd){
        Node p=lookup(s,item.parent);
        for(int i=0;i<3&&p!=null;i++,p=lookup(s,p.parent)){
            final Node row=p;List<Node> children=find(s,n->descendant(s,n,row));
            if(children.size()>24||row.bottom-row.top>Math.max(220,(item.bottom-item.top)*6))break;
            List<Node> add=children.stream().filter(n->n.exact("add")||n.exact("add "+request.item)||n.exact("add to cart")).filter(n->clickable(s,n)!=null).map(n->clickable(s,n)).distinct().toList();
            if(needsAdd&&add.size()==1)return add.get(0);
            if(!needsAdd&&children.stream().anyMatch(n->n.exact("1")||n.exact("quantity 1")||n.exact("1 in cart"))&&children.stream().anyMatch(n->n.exact("+")||n.exact("increase quantity")||n.exact("remove")||n.exact("-")))return row;
        }return null;
    }
    private String cartSignal(Screen s){return s.nodes.stream().filter(n->n.label().contains("view cart")||n.label().contains("item in cart")||n.label().contains("items in cart")).map(Node::label).distinct().sorted().reduce("",(a,b)->a+"|"+b);}
    private Step scroll(Screen s,String reason){
        if(scrolls++>=4)return stop(reason);
        List<Node> n=find(s,x->x.scrollable && !danger(x.label()));
        if(n.size()!=1)return waitFor(reason);
        return action(Kind.SCROLL,n.get(0),"",state);
    }
    Step next(Screen s){
        if(state==State.TERMINAL)return new Step(Kind.STOP,-1,"Session already ended");
        if(!TARGET.equals(s.pkg))return stop("Target app changed; automation stopped");
        if(++steps>45)return stop("Action limit reached");
        if(blocked(s))return stop("A checkout, login, replacement or customization control needs your review");
        List<Node> search=editors(s);
        switch(state){
            case FIND_SEARCH:
                if(search.size()==1)return action(Kind.TYPE,search.get(0),request.restaurant,State.RESULTS);
                if(search.size()>1)return stop("Several search fields are visible");
                List<Node> buttons=searchButtons(s);
                if(buttons.size()==1)return action(Kind.CLICK,buttons.get(0),"Open restaurant search",State.ENTER_SEARCH);
                return waitFor("Could not identify one restaurant search field");
            case ENTER_SEARCH:
                if(search.size()==1)return action(Kind.TYPE,search.get(0),request.restaurant,State.RESULTS);
                return waitFor("Restaurant search field unavailable");
            case RESULTS:
                List<Node> restaurant=exactTargets(s,request.restaurant).stream().filter(n->!n.editable).toList();
                if(restaurant.size()>1)return stop("More than one exact restaurant match; select the branch yourself");
                if(restaurant.size()==1){Node click=clickable(s,restaurant.get(0));if(click!=null){scrolls=0;return action(Kind.CLICK,click,"Select restaurant",State.RESTAURANT_MENU);}}
                return waitFor("Exact restaurant not found; no similar name selected");
            case RESTAURANT_MENU:
                if(exactTargets(s,request.restaurant).stream().noneMatch(n->!n.editable))return waitFor("Cannot verify the restaurant page");
                scrolls=0;state=State.ITEM_MENU;
                return next(s);
            case ITEM_MENU:
                List<Node> item=exactTargets(s,request.item).stream().filter(n->!n.editable).toList();
                if(item.size()>1)return stop("More than one matching menu item; choose manually");
                if(item.size()==1){
                    if(itemRow(s,item.get(0),false)!=null)return stop("Item appears to be in the cart already; please review quantity");
                    Node add=itemRow(s,item.get(0),true);
                    if(add!=null&&!added){baseline=cartSignal(s);added=true;return action(Kind.CLICK,add,"Add one selected item",State.VERIFY);}
                    return waitFor("Cannot identify an ADD button bound to the exact item");
                }
                return scroll(s,"Exact menu item was not found in the inspected screens");
            case VERIFY:
                List<Node> checked=exactTargets(s,request.item).stream().filter(n->!n.editable).toList();
                if(checked.size()==1&&itemRow(s,checked.get(0),false)!=null){
                    state=State.TERMINAL;return new Step(Kind.DONE,-1,"Verified one item is in the cart. Review it in Zomato; no order placed.");
                }
                String signal=cartSignal(s);
                if(!signal.isEmpty()&&!signal.equals(baseline)&&checked.size()==1&&itemRow(s,checked.get(0),true)==null){
                    state=State.TERMINAL;return new Step(Kind.DONE,-1,"Cart indicator changed after adding the selected item. Review the cart; no order placed.");
                }
                return waitFor("ADD was attempted once, but the cart change could not be verified. Review it yourself; no retry.");
            default:return stop("Unexpected state");
        }
    }
}
