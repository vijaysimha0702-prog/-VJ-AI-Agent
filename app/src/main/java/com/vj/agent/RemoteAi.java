package com.vj.agent;
import java.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import org.json.*;
final class RemoteAi {
 final String endpoint,model,key;
 RemoteAi(String endpoint,String model,String key){this.endpoint=endpoint.replaceAll("/+$","");this.model=model;this.key=key;}
 boolean ready(){return !endpoint.isEmpty()&&!model.isEmpty();}
 void validate() throws Exception{
   if(BuildConfig.OFFLINE_ONLY)throw new IOException("External models are disabled in the private offline build");
   if(!ready())throw new IOException("Enter endpoint and model ID");
   URI u=new URI(endpoint);
   if(u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null)throw new IOException("Invalid endpoint URL");
   if("https".equalsIgnoreCase(u.getScheme()))return;
   String h=u.getHost();
   if(!"http".equalsIgnoreCase(u.getScheme())||(!h.matches("192\\.168\\.\\d{1,3}\\.\\d{1,3}")&&!h.matches("10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")&&!h.matches("172\\.(1[6-9]|2[0-9]|3[01])\\.\\d{1,3}\\.\\d{1,3}")&&!h.equals("127.0.0.1")))throw new IOException("Use HTTPS or a private-network HTTP endpoint");
   if(!key.isEmpty())throw new IOException("Do not send a key over unencrypted HTTP");
 }
 String generate(String prompt,String image) throws Exception{
   validate();
   String url=endpoint.endsWith("/chat/completions")?endpoint:endpoint+"/chat/completions";
   HttpURLConnection connection=(HttpURLConnection)new URL(url).openConnection();
   connection.setInstanceFollowRedirects(false);connection.setRequestMethod("POST");connection.setConnectTimeout(15000);connection.setReadTimeout(120000);connection.setDoOutput(true);
   connection.setRequestProperty("Content-Type","application/json");if(!key.isEmpty())connection.setRequestProperty("Authorization","Bearer "+key);
   JSONObject message=new JSONObject().put("role","user");
   if(image.isEmpty())message.put("content",prompt);
   else message.put("content",new JSONArray().put(new JSONObject().put("type","text").put("text",prompt)).put(new JSONObject().put("type","image_url").put("image_url",new JSONObject().put("url","data:image/jpeg;base64,"+image))));
   JSONObject request=new JSONObject().put("model",model).put("messages",new JSONArray().put(message)).put("temperature",0.3).put("stream",false);
   try{
      byte[] body=request.toString().getBytes(StandardCharsets.UTF_8);connection.setFixedLengthStreamingMode(body.length);try(OutputStream out=connection.getOutputStream()){out.write(body);}
      int code=connection.getResponseCode();if(code<200||code>=300)throw new IOException("Model server returned HTTP "+code);
      try(InputStream in=connection.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[8192];int n;while((n=in.read(bytes))!=-1){if(out.size()+n>2_000_000)throw new IOException("Response too large");out.write(bytes,0,n);}return new JSONObject(out.toString("UTF-8")).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");}
   } finally{connection.disconnect();}
 }
}
