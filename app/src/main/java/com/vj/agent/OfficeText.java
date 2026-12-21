package com.vj.agent;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;

/** Bounded Office Open XML extraction. Does not execute macros or embedded content. */
final class OfficeText {
 static String extract(InputStream in,String filename)throws Exception{
    String name=filename.toLowerCase(Locale.ROOT);
    boolean doc=name.endsWith(".docx"),sheet=name.endsWith(".xlsx"),slides=name.endsWith(".pptx");
    if(!doc&&!sheet&&!slides)throw new IOException("Select DOCX, XLSX or PPTX");
    Map<String,String> parts=new TreeMap<>();int count=0,total=0;
    try(ZipInputStream z=new ZipInputStream(in)){
      ZipEntry entry;
      while((entry=z.getNextEntry())!=null){
        if(++count>500)throw new IOException("Office file has too many entries");
        String path=entry.getName();
        boolean selected=doc&&path.equals("word/document.xml")||sheet&&(path.equals("xl/sharedStrings.xml")||path.matches("xl/worksheets/sheet[0-9]+\\.xml"))||slides&&path.matches("ppt/slides/slide[0-9]+\\.xml");
        // Cap uncompressed bytes even for unselected entries to avoid decompression bombs.
        ByteArrayOutputStream bytes=selected?new ByteArrayOutputStream():null;byte[] buf=new byte[8192];int n,size=0;
        while((n=z.read(buf))!=-1){total+=n;size+=n;if(total>20_000_000||size>5_000_000)throw new IOException("Office data exceeds extraction limit");if(selected)bytes.write(buf,0,n);}
        if(selected)parts.put(path,bytes.toString("UTF-8"));
        z.closeEntry();
      }
    }
    StringBuilder text=new StringBuilder();
    List<String> shared=sheet&&parts.containsKey("xl/sharedStrings.xml")?readShared(parts.get("xl/sharedStrings.xml")):List.of();
    for(var p:parts.entrySet()){
        if(p.getKey().equals("xl/sharedStrings.xml"))continue;
        text.append("\n").append(p.getKey()).append("\n");
        XmlPullParser x=parser(p.getValue());String kind="",cell="",cellId="";int event;
        while((event=x.next())!=XmlPullParser.END_DOCUMENT&&text.length()<30000){
          if(event==XmlPullParser.START_TAG){
            String tag=x.getName();
            if(sheet&&tag.equals("c")){kind=x.getAttributeValue(null,"t");cellId=x.getAttributeValue(null,"r");cell="";}
            else if(sheet&&tag.equals("v")){String value=x.nextText();if("s".equals(kind)){try{value=shared.get(Integer.parseInt(value));}catch(Exception ignored){}}cell=value;}
            else if(tag.equals("t")){String value=x.nextText();if(sheet)cell+=value;else text.append(value).append(' ');}
          }else if(event==XmlPullParser.END_TAG){String tag=x.getName();if(sheet&&tag.equals("c"))text.append(cellId==null?"":cellId).append("=").append(cell).append("  ");if(tag.equals("p")||tag.equals("row"))text.append('\n');}
        }
        if(text.length()>=30000)break;
    }
    if(text.toString().trim().isEmpty())throw new IOException("No readable Office text found");
    return text.substring(0,Math.min(30000,text.length()));
 }
 static XmlPullParser parser(String input)throws Exception{
    if(input.toLowerCase(Locale.ROOT).contains("<!doctype"))throw new IOException("Document type definitions are not supported");
    XmlPullParser x=Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);x.setInput(new StringReader(input));return x;
 }
 static List<String> readShared(String xml)throws Exception{
    XmlPullParser x=parser(xml);List<String> strings=new ArrayList<>();StringBuilder current=new StringBuilder();int event;
    while((event=x.next())!=XmlPullParser.END_DOCUMENT){
      if(event==XmlPullParser.START_TAG&&x.getName().equals("si"))current.setLength(0);
      if(event==XmlPullParser.START_TAG&&x.getName().equals("t"))current.append(x.nextText());
      if(event==XmlPullParser.END_TAG&&x.getName().equals("si")){strings.add(current.toString());if(strings.size()>20000)throw new IOException("Too many spreadsheet strings");}
    }return strings;
 }
}
