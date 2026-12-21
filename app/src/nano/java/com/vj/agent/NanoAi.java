package com.vj.agent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import com.google.mlkit.genai.prompt.*;
import com.google.mlkit.genai.prompt.java.GenerativeModelFutures;
import com.google.mlkit.genai.common.*;
import java.util.concurrent.TimeUnit;
public class NanoAi implements AiEngine {
    private final GenerativeModelFutures model=GenerativeModelFutures.from(Generation.INSTANCE.getClient());
    public int status() throws Exception {
        int s=model.checkStatus().get(30,TimeUnit.SECONDS);
        if(s==FeatureStatus.AVAILABLE)return AVAILABLE;
        if(s==FeatureStatus.DOWNLOADABLE)return DOWNLOADABLE;
        if(s==FeatureStatus.DOWNLOADING)return DOWNLOADING;
        return UNAVAILABLE;
    }
    public void download(Progress p) {
        model.download(new DownloadCallback(){
            public void onDownloadStarted(long n){p.update("Downloading model…");}
            public void onDownloadProgress(long n){p.update("Downloaded "+(n/1048576)+" MB");}
            public void onDownloadCompleted(){p.complete();}
            public void onDownloadFailed(GenAiException e){p.update("AI download failed");}
        });
    }
    public String generate(String prompt,String image) throws Exception {
        Bitmap bitmap=null;
        try{
            GenerateContentRequest.Builder request;
            if(!image.isEmpty()){
                byte[] bytes=Base64.decode(image,Base64.DEFAULT);bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                if(bitmap==null)throw new IllegalArgumentException("Invalid image");request=new GenerateContentRequest.Builder(new ImagePart(bitmap),new TextPart(prompt));
            }else request=new GenerateContentRequest.Builder(new TextPart(prompt));
            request.setTemperature(.3f);request.setMaxOutputTokens(512);
            GenerateContentResponse response=model.generateContent(request.build()).get(120,TimeUnit.SECONDS);
            return response.getCandidates().isEmpty()?"No model response.":response.getCandidates().get(0).getText();
        }finally{if(bitmap!=null)bitmap.recycle();}
    }
}
