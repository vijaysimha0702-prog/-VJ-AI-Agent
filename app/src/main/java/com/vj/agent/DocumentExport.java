package com.vj.agent;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
/** Original simple editable text document and PDF exporters. */
final class DocumentExport {
 static void word(OutputStream out,String text)throws IOException{
    try(ZipOutputStream zip=new ZipOutputStream(out)){
        entry(zip,"[Content_Types].xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
        entry(zip,"_rels/.rels","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>");
        StringBuilder body=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>");
        for(String p:text.split("\\R",-1)){body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(xml(p)).append("</w:t></w:r></w:p>");}
        body.append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr></w:body></w:document>");
        entry(zip,"word/document.xml",body.toString());
    }
 }
 static void pdf(OutputStream out,String text)throws IOException{
    PdfDocument doc=new PdfDocument();
    try {
        android.text.TextPaint paint=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setTextSize(12);
        // Use Android text layout to wrap at page width, including long words.
        android.text.StaticLayout layout=android.text.StaticLayout.Builder.obtain(text,0,text.length(),paint,495).setIncludePad(false).setLineSpacing(4,1).build();
        int first=0,number=1;
        while(first<layout.getLineCount()){
            int y0=layout.getLineTop(first),end=first+1;
            while(end<layout.getLineCount()&&layout.getLineBottom(end)-y0<=740)end++;
            PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,number++).create());
            Canvas canvas=page.getCanvas();canvas.save();canvas.translate(50,50-y0);canvas.clipRect(0,y0,495,layout.getLineBottom(end-1));layout.draw(canvas);canvas.restore();doc.finishPage(page);first=end;
        }
        doc.writeTo(out);
    } finally { doc.close(); }
 }
 private static void entry(ZipOutputStream z,String path,String text)throws IOException{z.putNextEntry(new ZipEntry(path));z.write(text.getBytes(StandardCharsets.UTF_8));z.closeEntry();}
 private static String xml(String s){return s.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]","").replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
}
