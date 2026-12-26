package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.GraphicsModel.Page;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.FilterInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;

/** Reader for textual DSC EPS with explicit top-level bounding boxes. */
public final class EpsReader {
    public record Document(Interpreter.Program program,Viewport viewport) {
        public Page interpret(Interpreter interpreter) {return interpreter.render(program);}
    }
    public record StreamingDocument(String source,Viewport viewport) {
        public Page interpret(Interpreter interpreter) {return interpreter.renderStreaming(source);}
    }
    /** A two-pass EPS source. Do not modify the path between inspection and interpretation. */
    public record FileDocument(Path source,Viewport viewport,int maxBytes) {
        public Page interpret(Interpreter interpreter) throws IOException {
            try(var in=new LimitedInput(Files.newInputStream(source),maxBytes)) {
                return interpreter.renderStreaming(in);
            }catch(UncheckedIOException e){throw e.getCause();}
        }
    }
    private final Interpreter interpreter;
    private final int maxBytes;
    public EpsReader(Interpreter interpreter,int maxBytes) {
        this.interpreter=Objects.requireNonNull(interpreter);
        if(maxBytes<=0) throw new IllegalArgumentException("Invalid input limit");
        this.maxBytes=maxBytes;
    }
    public Document read(byte[] bytes) {
        var document=readStreaming(bytes);
        return new Document(interpreter.compile(document.source()),document.viewport());
    }
    public StreamingDocument readStreaming(byte[] bytes) {
        Objects.requireNonNull(bytes);
        if(bytes.length>maxBytes) throw new IllegalArgumentException("EPS input limit");
        String source=new String(bytes,StandardCharsets.ISO_8859_1);
        try(var in=new ByteArrayInputStream(bytes)) {
            return new StreamingDocument(source,inspect(in));
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    /** Inspect DSC metadata without materializing the PostScript body. */
    public FileDocument readStreaming(Path path) throws IOException {
        Path source=Objects.requireNonNull(path).toAbsolutePath();
        try(var in=new LimitedInput(Files.newInputStream(source),maxBytes)) {
            return new FileDocument(source,inspect(in),maxBytes);
        }
    }
    private static final class LimitedInput extends FilterInputStream {
        private int remaining;
        LimitedInput(InputStream source,int limit){super(source);remaining=limit;}
        @Override public synchronized int read() throws IOException {
            int value=super.read();
            if(value>=0&&remaining--<=0)throw new IllegalArgumentException("EPS input limit");
            return value;
        }
        @Override public synchronized int read(byte[] b,int off,int len) throws IOException {
            Objects.checkFromIndexSize(off,len,b.length);
            if(len==0)return 0;
            if(remaining==0)return read(); // EOF or limit exception
            int n=super.read(b,off,Math.min(len,remaining));
            if(n>0)remaining-=n;
            return n;
        }
    }
    /** Keep DSC comments only; non-comment lines can be megabytes of image data. */
    private static final class Lines {
        private final InputStream in;
        private int pending=-2,position,length;
        private final byte[] buffer=new byte[8192];
        Lines(InputStream in){this.in=in;}
        private int read() throws IOException {
            if(pending!=-2){int c=pending;pending=-2;return c;}
            if(position==length){length=in.read(buffer);position=0;if(length<0){length=0;return -1;}}
            return Byte.toUnsignedInt(buffer[position++]);
        }
        String next(boolean first) throws IOException {
            int c=read();if(c<0)return null;
            boolean keep=first||c=='%';
            var line=keep?new StringBuilder():null;
            while(c>=0&&c!='\r'&&c!='\n'){
                if(keep){
                    if(line.length()==65536)throw new IllegalArgumentException("DSC line limit");
                    line.append((char)c);
                    // A plain PostScript comment cannot contain DSC metadata.
                    if(!first&&line.length()==2&&c!='%')keep=false;
                }
                c=read();
            }
            if(c=='\r'){pending=read();if(pending=='\n')pending=-2;}
            return line==null?"":line.toString();
        }
    }
    private static Viewport inspect(InputStream input) throws IOException {
        var lines=new Lines(input);
        String first=lines.next(true);
        if(first==null||!first.startsWith("%!PS-Adobe-")||!first.contains(" EPSF-"))
            throw new IllegalArgumentException("Expected textual EPS header");
        Viewport box=null,hires=null;
        int depth=0;
        boolean header=true,trailer=false,boxAtEnd=false,hiresAtEnd=false;
        for(String line;(line=lines.next(false))!=null;){
            if(!line.startsWith("%")){
                if(depth==0)header=false;
                continue;
            }
            if(!line.startsWith("%%"))continue;
            if(line.startsWith("%%BeginBinary:")||line.startsWith("%%BeginData:"))
                throw new IllegalArgumentException("Binary/data sections unsupported");
            if(line.startsWith("%%BeginDocument:")) {depth++;continue;}
            if(line.equals("%%EndDocument")) {
                if(depth==0) throw new IllegalArgumentException("Unmatched EndDocument");
                depth--;continue;
            }
            if(depth!=0) continue;
            if(line.equals("%%Trailer")) {trailer=true;header=false;continue;}
            if(line.equals("%%EndComments")) header=false;
            if(line.startsWith("%%BoundingBox:")&&(header||trailer&&boxAtEnd)) {
                String value=line.substring("%%BoundingBox:".length()).trim();
                if(header&&value.equals("(atend)")) boxAtEnd=true;
                else box=parseBox(value);
            }
            if(line.startsWith("%%HiResBoundingBox:")&&(header||trailer&&hiresAtEnd)) {
                String value=line.substring("%%HiResBoundingBox:".length()).trim();
                if(header&&value.equals("(atend)")) hiresAtEnd=true;
                else hires=parseBox(value);
            }
        }
        if(depth!=0||box==null||hiresAtEnd&&hires==null) throw new IllegalArgumentException("Missing EPS bounds or malformed DSC");
        return hires!=null?hires:box;
    }
    private static Viewport parseBox(String value) {
        String[] parts=value.split("\\s+");
        if(parts.length!=4) throw new IllegalArgumentException("Invalid bounding box");
        double x=Double.parseDouble(parts[0]),y=Double.parseDouble(parts[1]);
        double right=Double.parseDouble(parts[2]),top=Double.parseDouble(parts[3]);
        return new Viewport(x,y,right-x,top-y);
    }
}
