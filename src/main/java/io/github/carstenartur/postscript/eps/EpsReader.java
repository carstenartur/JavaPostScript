package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.GraphicsModel.Page;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Reader for textual DSC EPS with explicit top-level bounding boxes. */
public final class EpsReader {
    public record Document(Interpreter.Program program,Viewport viewport) {
        public Page interpret(Interpreter interpreter) {return interpreter.render(program);}
    }
    public record StreamingDocument(String source,Viewport viewport) {
        public Page interpret(Interpreter interpreter) {return interpreter.renderStreaming(source);}
    }
    private final Interpreter interpreter;
    private final int maxBytes;
    public EpsReader(Interpreter interpreter,int maxBytes) {
        this.interpreter=Objects.requireNonNull(interpreter);
        if(maxBytes<=0||maxBytes>1_000_000) throw new IllegalArgumentException("Invalid input limit");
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
        int firstEnd=lineEnd(source,0);
        int epsf=source.indexOf(" EPSF-");
        if(!source.startsWith("%!PS-Adobe-")||epsf<0||epsf+6>firstEnd)
            throw new IllegalArgumentException("Expected textual EPS header");
        Viewport box=null,hires=null;
        int depth=0;
        boolean header=true,trailer=false,boxAtEnd=false,hiresAtEnd=false;
        for(int start=nextLine(source,firstEnd);start<=source.length();){
            int end=lineEnd(source,start);
            int offset=start;
            start=nextLine(source,end);
            if(offset==end||source.charAt(offset)!=\'%\'){
                if(depth==0)header=false;
                continue;
            }
            if(!source.startsWith("%%",offset))continue;
            String line=source.substring(offset,end);
            if(line.startsWith("%%BeginBinary:")||line.startsWith("%%BeginData:"))
                throw new IllegalArgumentException("Binary/data sections unsupported");
            if(line.startsWith("%%BeginDocument:")) {depth++;continue;}
            if(line.equals("%%EndDocument")) {
                if(depth==0) throw new IllegalArgumentException("Unmatched EndDocument");
                depth--;continue;
            }
            if(depth!=0) continue;
            if(line.equals("%%Trailer")) {trailer=true;header=false;continue;}
            if(line.equals("%%EndComments")||!line.startsWith("%")) header=false;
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
        return new StreamingDocument(source,hires!=null?hires:box);
    }
    private static int lineEnd(String source,int start){
        int end=start;
        while(end<source.length()&&source.charAt(end)!='\r'&&source.charAt(end)!='\n')end++;
        return end;
    }
    private static int nextLine(String source,int end){
        if(end==source.length())return end+1;
        return source.charAt(end)=='\r'&&end+1<source.length()&&source.charAt(end+1)=='\n'?end+2:end+1;
    }
    private static Viewport parseBox(String value) {
        String[] parts=value.split("\\s+");
        if(parts.length!=4) throw new IllegalArgumentException("Invalid bounding box");
        double x=Double.parseDouble(parts[0]),y=Double.parseDouble(parts[1]);
        double right=Double.parseDouble(parts[2]),top=Double.parseDouble(parts[3]);
        return new Viewport(x,y,right-x,top-y);
    }
}
