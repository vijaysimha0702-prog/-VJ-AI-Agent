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
    static boolean isCart(String text){
        String s=normalize(text);
        return s.matches(".*\\bzomato\\b.*")&&s.matches(".*\\b(cart|search|find|select|choose|pick|add|order)\\b.*");
    }
    /** Guide only prepares an editable search. This parser never creates an automatic cart task. */
    record GuideSearch(String restaurant,String dish) {}
    static boolean guideShopping(String text){
        if(text==null||text.isBlank())return false;
        String s=Commands.clean(text);
        if(Commands.searchLabel(s)!=null||s.matches("(?i)^(?:tap|click|highlight)\\s+.*"))return false;
        return isCart(s)||s.matches("(?i)^(?:open |launch )?(?:the )?zomato(?: app)?(?:,? (?:and|then|and then))?[, ]+(?:plac\\w*|buy|checkout|pay)\\b.*");
    }
    static GuideSearch guideSearch(String input){
        GuideSearch empty=new GuideSearch("","");
        if(!guideShopping(input)||input.length()>400)return empty;
        Request exact=parse(input);
        if(exact!=null)return new GuideSearch(exact.restaurant,exact.item);
        String only=restaurantOnly(input);
        if(!only.isEmpty())return new GuideSearch(only,"");
        String rest=Commands.clean(input).replaceFirst("[.!?]+$","")
            .replaceFirst("(?i)^(?:(?:open|launch|in|on) )?(?:the )?zomato(?: app)?[, ]+(?:and then |and |then )?","")
            .replaceFirst("(?i)\\s+(?:on|in|using|via) zomato$","").trim();
        Matcher order=Pattern.compile("(?i)^(?:place (?:an? |my |the )?order(?: for)?|order(?: for)?|add)\\s+(.+)$").matcher(rest);
        if(!order.matches())return empty;
        String what=order.group(1).replaceFirst("(?i)\\s+(?:in|to) (?:my |the )?cart$","").trim();
        if(what.isBlank()||danger(normalize(what))||what.matches("(?i).*\\b(?:then|checkout|cart|order|deliver to|send to|address|using|payment|upi|otp|buy|for me)\\b.*"))return empty;
        String brand="",dish=what;
        if(what.regionMatches(true,0,"from ",0,5)){brand=what.substring(5).trim();dish="";}
        else{
            String[] pair=what.split("(?i)\\s+from\\s+",-1);
            if(pair.length>2)return empty;
            if(pair.length==2){dish=pair[0].trim();brand=pair[1].trim();}
        }
        return brand.length()<=120&&dish.length()<=120?new GuideSearch(brand,dish):empty;
    }
    static String restaurantOnly(String text){
        if(text==null||!isCart(text)||text.length()>250)return "";
        Matcher m=Pattern.compile("(?i)^(?:(?:open|launch|on|in) )?zomato(?: app)?(?:,? (?:and|then|and then))?[, ]+(?:search(?: for)?|find) (?:restaurant )?(.+)$")
            .matcher(Commands.clean(text).replaceFirst("[?.!]+$",""));
        if(!m.matches())return "";
        String name=m.group(1).trim();
        return name.length()>120||name.matches("(?i).*\\b(cart|pick|add|order|then|select|pay|buy)\\b.*")?"":name;
    }
    static Request parse(String text) {
        if(!isCart(text)||text.length()>600)return null;
        String s=Commands.clean(text).replaceFirst("(?i)zomato app\\b","Zomato").replaceAll("\\s+"," ").replaceFirst("[.!?]+$","")
            .replaceFirst("(?i)\\s+(?:on|in|using|via) zomato$","")
            .replaceFirst("(?i)^(?:please )?(?:(?:open|launch|in|on) )?zomato[, ]+(?:and then |and |then )?","")
            .replaceFirst("(?i)\\s+(?:and |then )?add (?:it )?(?:in|to) (?:my |the )?cart$","")
            .replaceFirst("(?i)\\s+(?:in|to) (?:my |the )?cart$","");
        if(danger(normalize(s))||s.matches("(?i).*\\b(?:two|three|four|five|\\d+)\\s+(?:portions?|plates?)\\b.*"))return null;
        Matcher m=Pattern.compile("(?i)^(?:please )?(?:search(?: for)?|find)\\s+(?:restaurant\\s+)?(.+?)[, ]+(?:(?:and )?then|and)\\s+(?:pick|select|add|choose)\\s+(.+?)$").matcher(s);
        if(m.matches())try{return new Request(m.group(1),m.group(2));}catch(IllegalArgumentException ignored){}
        m=Pattern.compile("(?i)^(?:please )?add\\s+(.+?)\\s+from\\s+(.+?)$").matcher(s);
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
    enum State { FIND_SEARCH, ENTER_SEARCH, RESULTS, RESTAURANT_MENU, ITEM_MENU, MENU_SEARCH, DISH_RESULTS, VERIFY, TERMINAL }
    private State state=State.FIND_SEARCH;
    String stateName(){return state.name();}
    private final Request request;
    private int scrolls,waits,steps;
    private boolean added,searchedMenu;
    private String baseline="";
    CartWorkflow(Request r){request=r;}
    static String normalize(String s){return s==null?"":s.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");}
    private Step stop(String reason){state=State.TERMINAL;return new Step(Kind.STOP,-1,reason);}
    private Step waitFor(String reason){if(++waits>10)return stop(reason);return new Step(Kind.WAIT,-1,reason);}
    private Step action(Kind kind,Node node,String text,State next){state=next;waits=0;return new Step(kind,node.id,text);}
    private List<Node> find(Screen s,java.util.function.Predicate<Node> p){return s.nodes.stream().filter(n->n.enabled&&p.test(n)).collect(java.util.stream.Collectors.toList());}
    private Node lookup(Screen s,int id){for(Node n:s.nodes)if(n.id==id)return n;return null;}
    private Node clickable(Screen s,Node n){for(int i=0;n!=null&&i<4;i++,n=lookup(s,n.parent))if(n.clickable&&n.enabled&&!danger(n.label())&&!n.editable)return n;return null;}
    private static boolean danger(String text){return text.matches(".*\\b(check ?out|pay|place (the |my )?order|confirm order|payment|buy now|replace (the |your |existing )?cart|clear (the |your )?cart|discard cart|remove item|log ?in|sign in|otp|password|customize your item|choose your size|select a variation)\\b.*");}
    private boolean blocked(Screen s){
        return s.nodes.stream().anyMatch(n->n.enabled&&danger(n.label()));
    }
    private List<Node> editors(Screen s){return find(s,n->n.editable && n.label().contains("search")&&!danger(n.label()));}
    private List<Node> searchButtons(Screen s){return find(s,n->!n.editable && n.label().contains("search")&&!danger(n.label())&&clickable(s,n)!=null).stream().map(n->clickable(s,n)).distinct().collect(java.util.stream.Collectors.toList());}
    private List<Node> exactTargets(Screen s,String text){return find(s,n->n.exact(text));}
    private boolean descendant(Screen s,Node n,Node ancestor){for(int k=0;n!=null&&k<8;k++,n=lookup(s,n.parent))if(n.id==ancestor.id)return true;return false;}
    private boolean isAdd(Node n){return n.exact("add")||n.exact("add "+request.item)||n.exact("add to cart")||n.exact("add "+request.item+" to cart");}
    private boolean menuSearch(Node n){return n.label().matches(".*\\bsearch\\b.*\\b(dish|dishes|item|items|menu|food)\\b.*")||n.exact("Search");}
    private boolean hasRestaurant(Screen s){return exactTargets(s,request.restaurant).stream().anyMatch(n->!n.editable);}
    private boolean menuEvidence(Screen s){
        if(!hasRestaurant(s))return false;
        if(s.nodes.stream().anyMatch(n->n.enabled&&n.editable&&n.exact(request.restaurant)))return false;
        return s.nodes.stream().anyMatch(n->n.enabled&&(n.exact("Menu")||n.exact("Recommended")||
           n.exact("Search menu")||n.exact("Search for dishes")||n.exact("Search dishes")||n.exact("Search in menu")
           ||isAdd(n)||(!n.editable&&n.exact(request.item))));
    }
    private Node itemRow(Screen s,Node item,boolean needsAdd){
        Node p=lookup(s,item.parent);
        for(int i=0;i<3&&p!=null;i++,p=lookup(s,p.parent)){
            final Node row=p;List<Node> children=find(s,n->descendant(s,n,row));
            if(row.scrollable||children.size()>24||row.bottom-row.top>Math.max(220,(item.bottom-item.top)*7))break;
            if(children.stream().anyMatch(n->n.exact(request.restaurant)||n.exact("Customize")||n.exact("Customisable")||n.exact("Customizable")))return null;
            if(children.stream().filter(n->n.exact(request.item)).count()!=1)continue;
            List<Node> add=children.stream().filter(this::isAdd).filter(n->clickable(s,n)!=null).map(n->clickable(s,n)).filter(n->n.id!=row.id&&descendant(s,n,row)&&!descendant(s,item,n)).distinct().collect(java.util.stream.Collectors.toList());
            if(needsAdd&&add.size()==1&&children.stream().noneMatch(n->n.exact("increase quantity")||n.exact("1 in cart")||n.exact("quantity 1")||n.exact("+")))return add.get(0);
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
                List<Node> restaurant=exactTargets(s,request.restaurant).stream().filter(n->!n.editable).collect(java.util.stream.Collectors.toList());
                if(restaurant.size()>1)return stop("More than one exact restaurant match; select the branch yourself");
                if(restaurant.size()==1){Node click=clickable(s,restaurant.get(0));if(click!=null){scrolls=0;return action(Kind.CLICK,click,"Select restaurant",State.RESTAURANT_MENU);}}
                return waitFor("Exact restaurant not found; no similar name selected");
            case RESTAURANT_MENU:
                if(!menuEvidence(s))return waitFor("Cannot verify the restaurant page");
                scrolls=0;state=State.ITEM_MENU;
                return next(s);
            case MENU_SEARCH:
                if(search.size()!=1||!menuSearch(search.get(0)))return waitFor("Menu search field unavailable");
                return action(Kind.TYPE,search.get(0),request.item,State.DISH_RESULTS);
            case DISH_RESULTS:
                if(!hasRestaurant(s))return waitFor("Cannot verify the restaurant after menu search");
                if(exactTargets(s,request.item).stream().noneMatch(n->!n.editable))return waitFor("Exact menu item not found in dish results");
                state=State.ITEM_MENU;
                return next(s);
            case ITEM_MENU:
                if(!hasRestaurant(s))return waitFor("Cannot verify the restaurant while reading the menu");
                List<Node> item=exactTargets(s,request.item).stream().filter(n->!n.editable).collect(java.util.stream.Collectors.toList());
                if(item.size()>1)return stop("More than one matching menu item; choose manually");
                if(item.size()==1){
                    if(itemRow(s,item.get(0),false)!=null)return stop("Item appears to be in the cart already; please review quantity");
                    Node add=itemRow(s,item.get(0),true);
                    if(add!=null&&!added){baseline=cartSignal(s);added=true;return action(Kind.CLICK,add,"Add one selected item",State.VERIFY);}
                    return waitFor("Cannot identify an ADD button bound to the exact item");
                }
                if(!searchedMenu){
                    if(search.size()==1&&menuSearch(search.get(0))){
                        searchedMenu=true;return action(Kind.TYPE,search.get(0),request.item,State.DISH_RESULTS);
                    }
                    List<Node> menuButtons=find(s,n->!n.editable&&menuSearch(n)&&clickable(s,n)!=null);
                    if(menuButtons.size()==1){
                        searchedMenu=true;return action(Kind.CLICK,clickable(s,menuButtons.get(0)),"Open dish search",State.MENU_SEARCH);
                    }
                }
                return scroll(s,"Exact menu item was not found in the inspected screens");
            case VERIFY:
                if(!hasRestaurant(s))return waitFor("ADD was attempted once. Check the restaurant and cart manually.");
                List<Node> checked=exactTargets(s,request.item).stream().filter(n->!n.editable).collect(java.util.stream.Collectors.toList());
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
