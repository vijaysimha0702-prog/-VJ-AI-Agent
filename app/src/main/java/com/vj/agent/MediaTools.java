package com.vj.agent;
import java.net.*;import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;import org.json.*;
/** Optional media adapters for an explicitly configured compatible model server. */
final class MediaTools {
    private static String base(RemoteAi provider){return provider.endpoint.replaceFirst("/chat/completions$","");}
    private static HttpURLConnection connection(RemoteAi provider,String route)throws Exception{
        provider.validate();
        HttpURLConnection c=(HttpURLConnection)new URL(base(provider)+route).openConnection();
        c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(180000);c.setDoOutput(true);if(!provider.key.isEmpty())c.setRequestProperty("Authorization","Bearer "+provider.key);return c;
    }
    private static JSONObject send(HttpURLConnection c,byte[] body,String type,int limit)throws Exception{
        c.setRequestProperty("Content-Type",type);c.setFixedLengthStreamingMode(body.length);
        try{try(OutputStream out=c.getOutputStream()){out.write(body);}int code=c.getResponseCode();if(code<200||code>=300)throw new IOException("Media endpoint returned HTTP "+code);
            try(InputStream in=c.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>limit)throw new IOException("Result exceeds size limit");out.write(buffer,0,n);}return new JSONObject(out.toString("UTF-8"));}}
        finally{c.disconnect();}
    }
    private static byte[] imageResponse(JSONObject j)throws Exception{
        JSONArray data=j.optJSONArray("data");JSONObject first=data==null?null:data.optJSONObject(0);String encoded=first==null?"":first.optString("b64_json");if(encoded.isEmpty())throw new IOException("Image server must return base64 image data");
        byte[] bytes=java.util.Base64.getDecoder().decode(encoded);if(bytes.length>12_000_000)throw new IOException("Image exceeds limit");return bytes;
    }
    static byte[] generateImage(RemoteAi p,String model,String prompt)throws Exception{
        JSONObject request=new JSONObject().put("model",model).put("prompt",prompt).put("size","1024x1024").put("n",1).put("response_format","b64_json");
        return imageResponse(send(connection(p,"/images/generations"),request.toString().getBytes(StandardCharsets.UTF_8),"application/json",17_000_000));
    }
    static byte[] editImage(RemoteAi p,String model,String prompt,byte[] image)throws Exception{
        String boundary="vj-"+UUID.randomUUID();ByteArrayOutputStream body=new ByteArrayOutputStream();
        field(body,boundary,"model",model);field(body,boundary,"prompt",prompt);field(body,boundary,"response_format","b64_json");file(body,boundary,"image","input.jpg","image/jpeg",image);end(body,boundary);
        return imageResponse(send(connection(p,"/images/edits"),body.toByteArray(),"multipart/form-data; boundary="+boundary,17_000_000));
    }
    static String transcribe(RemoteAi p,String model,String filename,String type,byte[] audio)throws Exception{
        if(audio.length>15_000_000)throw new IOException("Audio exceeds 15 MB");
        String boundary="vj-"+UUID.randomUUID();ByteArrayOutputStream body=new ByteArrayOutputStream();field(body,boundary,"model",model);field(body,boundary,"response_format","json");
        file(body,boundary,"file",filename,type,audio);end(body,boundary);
        return send(connection(p,"/audio/transcriptions"),body.toByteArray(),"multipart/form-data; boundary="+boundary,2_000_000).getString("text");
    }
    private static void field(ByteArrayOutputStream out,String boundary,String name,String value)throws IOException{out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+name+"\"\r\n\r\n"+value+"\r\n").getBytes(StandardCharsets.UTF_8));}
    private static void file(ByteArrayOutputStream out,String boundary,String name,String filename,String type,byte[] data)throws IOException{
        String safe=filename.replaceAll("[^A-Za-z0-9._-]","_");if(safe.isEmpty())safe="upload.bin";
        String mime=type!=null&&type.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+")?type:"application/octet-stream";
        out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+name+"\"; filename=\""+safe+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(data);out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }
    private static void end(ByteArrayOutputStream out,String boundary)throws IOException{out.write(("--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));}
}
