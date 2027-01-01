package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.Page;
import io.github.carstenartur.document.desktop.SrgbProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

// ISO 19005-2:2011 §6 governs PDF/A-2 output. The host supplies the output intent.
/** PDF/A-2b policy for host-selected sRGB output. No profile is loaded from document input. */
final class PdfArchive {
    private final byte[] profile;
    PdfArchive(byte[] data){
        profile=SrgbProfile.verified(data);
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
        try(var in=Files.newInputStream(Path.of(path))){return new Configuration(PdfRenderer.pdfA2b(in.readNBytes(SrgbProfile.MAX_PROFILE+1)),Path.of(path));}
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
    static byte[] id(){
        var id=UUID.randomUUID();
        return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits())
                .putLong(id.getLeastSignificantBits()).array();
    }
}
