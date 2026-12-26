package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.Page;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** PDF/A-2b policy for host-selected sRGB output. No profile is loaded from document input. */
final class PdfArchive {
    private static final int MAX_PROFILE=16*1024*1024;
    private final byte[] profile;
    PdfArchive(byte[] data){
        if(data.length>MAX_PROFILE)throw new IllegalArgumentException("ICC output profile too large");
        var icc=ICC_Profile.getInstance(data);
        if(icc.getColorSpaceType()!=ColorSpace.TYPE_RGB||icc.getProfileClass()!=ICC_Profile.CLASS_DISPLAY||
                (icc.getMajorVersion()!=2&&icc.getMajorVersion()!=4))
            throw new IllegalArgumentException("Expected an sRGB display profile (ICC v2 or v4)");
        var target=new java.awt.color.ICC_ColorSpace(icc);
        for(int r=0;r<=4;r++)for(int g=0;g<=4;g++)for(int b=0;b<=4;b++){
            float[] rgb={r/4f,g/4f,b/4f},converted=target.toRGB(rgb);
            for(int j=0;j<3;j++)if(!Float.isFinite(converted[j])||Math.abs(converted[j]-rgb[j])>.025)
                throw new IllegalArgumentException("Output profile is not compatible with sRGB");
        }
        profile=icc.getData();
    }
    static void checkDestination(Path source,Path destination)throws IOException{
        if(Files.exists(destination)&&Files.isSameFile(source,destination))throw new IllegalArgumentException("input and output must differ");
    }
    static Configuration configured() throws IOException {
        String mode=System.getProperty("postscript.pdf","standard");
        if(mode.equals("standard"))return new Configuration(new PdfRenderer(),null);
        if(!mode.equals("2b"))throw new IllegalArgumentException("postscript.pdf must be standard or 2b");
        String path=System.getProperty("postscript.srgbProfile");
        if(path==null||path.isBlank())throw new IllegalArgumentException("PDF/A-2b requires -Dpostscript.srgbProfile=path");
        try(var in=Files.newInputStream(Path.of(path))){return new Configuration(PdfRenderer.pdfA2b(in.readNBytes(MAX_PROFILE+1)),Path.of(path));}
    }
    @FunctionalInterface interface Writer { void write(java.io.OutputStream output) throws IOException; }
    record Configuration(PdfRenderer renderer,Path profile){
        void export(Path destination,Writer writer) throws IOException {
            if(profile==null){
                try(var out=Files.newOutputStream(destination)){writer.write(out);}
                return;
            }
            if(Files.exists(destination)&&Files.isSameFile(destination,profile))
                throw new IllegalArgumentException("output and ICC profile must differ");
            Path parent=destination.toAbsolutePath().getParent();
            if(parent==null)throw new IOException("Output needs a parent directory");
            Path staged=Files.createTempFile(parent,".archive-",".tmp");
            try{
                try(var out=Files.newOutputStream(staged)){writer.write(out);}
                Files.move(staged,destination,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(staged);}
        }
    }
    void check(Page page,Viewport viewport){
        if(viewport.width()>14400||viewport.height()>14400)throw new IllegalArgumentException("PDF/A page size limit");
        for(var drawing:page.drawings()){
            if(drawing.ink()!=null&&drawing.ink().requiresNativeOutput()||drawing.threshold()!=null)
                throw new IllegalArgumentException("PDF/A sRGB requires resolved spot, overprint and halftone settings");
            if(drawing.shading()!=null&&drawing.shading().colorSpace().equals("DeviceCMYK")&&drawing.shading().transform()==null)
                throw new IllegalArgumentException("PDF/A requires a source profile for CMYK shading");
        }
    }
    byte[] profile(){return profile.clone();}
    static String trailerId(){
        String id=UUID.randomUUID().toString().replace("-","");
        return " /ID [<"+id+"><"+id+">]";
    }
    static byte[] metadata(){
        return """
                <?xpacket begin="\uFEFF" id="W5M0MpCehiHzreSzNTczkc9d"?>
                <x:xmpmeta xmlns:x="adobe:ns:meta/">
                  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                    <rdf:Description rdf:about="" xmlns:pdfaid="http://www.aiim.org/pdfa/ns/id/"
                      pdfaid:part="2" pdfaid:conformance="B"/>
                  </rdf:RDF>
                </x:xmpmeta>
                <?xpacket end="w"?>
                """.getBytes(StandardCharsets.UTF_8);
    }
}
