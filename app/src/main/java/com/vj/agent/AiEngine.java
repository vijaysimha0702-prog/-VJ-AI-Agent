package com.vj.agent;
interface AiEngine {
    int AVAILABLE=1, DOWNLOADABLE=2, DOWNLOADING=3, UNAVAILABLE=0;
    interface Progress{void update(String status);void complete();}
    int status() throws Exception;
    void download(Progress progress) throws Exception;
    String generate(String prompt,String imageBase64) throws Exception;
}
