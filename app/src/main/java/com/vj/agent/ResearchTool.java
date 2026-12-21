package com.vj.agent;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Narrow encyclopedia lookup, not a general web crawler or paid search API. */
final class ResearchTool {
 static String lookup(String query)throws Exception{
    if(query.trim().isEmpty()||query.length()>250)throw new IOException("Please provide a short research topic");
    String url="https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrnamespace=0&gsrlimit=4&prop=extracts%7Cinfo&exintro=1&explaintext=1&exchars=600&inprop=url&format=json&formatversion=2&gsrsearch="+URLEncoder.encode(query,"UTF-8");
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","VJ-Agent-Android/1.1 (https://github.com/vijaysimha0702-prog/-VJ-AI-Agent)");
    try{if(c.getResponseCode()!=200)throw new IOException("Wikipedia returned HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>200000)throw new IOException("Research response too large");out.write(buf,0,n);}return parse(out.toString("UTF-8"));}}
    finally{c.disconnect();}
 }
 static String parse(String json)throws JSONException{
    JSONObject query=new JSONObject(json).optJSONObject("query");JSONArray pages=query==null?null:query.optJSONArray("pages");if(pages==null||pages.length()==0)return "No Wikipedia results found.";
    List<JSONObject> sorted=new ArrayList<>();for(int i=0;i<pages.length();i++){JSONObject x=pages.optJSONObject(i);if(x!=null)sorted.add(x);}sorted.sort(Comparator.comparingInt(x->x.optInt("index",Integer.MAX_VALUE)));
    StringBuilder out=new StringBuilder("Wikipedia research results (encyclopedia sources; verify against primary sources):\n");
    int count=0;for(JSONObject page:sorted){String title=page.optString("title"),url=page.optString("fullurl"),extract=page.optString("extract").trim();if(!url.startsWith("https://en.wikipedia.org/wiki/")||title.isBlank())continue;out.append("\n").append(++count).append(". ").append(title).append("\n").append(extract.substring(0,Math.min(600,extract.length()))).append("\n").append(url).append("\n");}
    if(count==0)return "No verified Wikipedia article links were returned.";
    out.append("\nArticle extracts: Wikipedia contributors, CC BY-SA 4.0.");
    return out.toString();
 }
}
