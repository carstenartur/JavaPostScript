package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.GraphicsModel.Page;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

// Adobe EPSF 3.0 §2.1 and §5.2 distinguish the DSC bounding box from binary wrapper offsets.
/** Textual DSC EPS programs with explicit bounds, optionally inside a DOS EPS container. */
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
            try(var file=Files.newByteChannel(source)) {
                return interpreter.renderStreaming(program(file,maxBytes));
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
    /** Inspect an already separated program. No string copy or retained input. */
    public Viewport inspectProgram(byte[] program) {
        return inspectProgram(program, true);
    }
    /** Select the DSC envelope instead of the tighter HiRes box for print import. */
    public Viewport inspectProgram(byte[] program, boolean preferHiRes) {
        if (program.length > maxBytes) throw new IllegalArgumentException("EPS input limit");
        try {
            return inspect(new ByteArrayInputStream(program), preferHiRes);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public StreamingDocument readStreaming(byte[] bytes) {
        var section = EpsContainer.parse(bytes, maxBytes).postScript();
        try (var in = new ByteArrayInputStream(bytes, section.offset(), section.length())) {
            var viewport = inspect(in, true);
            String source = new String(bytes, section.offset(), section.length(), StandardCharsets.ISO_8859_1);
            return new StreamingDocument(source, viewport);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** Snapshot a non-seekable input for replay. Leaves the caller's stream open. */
    public StreamingDocument readStreaming(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(maxBytes);
        if (bytes.length == maxBytes && input.read() >= 0)
            throw new IllegalArgumentException("EPS input limit");
        return readStreaming(bytes);
    }

    /** Inspect DSC metadata without materializing the PostScript body or the preview. */
    public FileDocument readStreaming(Path path) throws IOException {
        Path source=Objects.requireNonNull(path).toAbsolutePath();
        try (var file = Files.newByteChannel(source)) {
            return new FileDocument(source, inspect(program(file, maxBytes), true), maxBytes);
        }
    }

    // Repeat the size and header checks on each pass. The caller owns the
    // channel. Even currentfile and its filters must see EOF before a preview.
    private static InputStream program(SeekableByteChannel file, int maxBytes) throws IOException {
        long size = file.size();
        if (maxBytes <= 0 || size > maxBytes) throw new IllegalArgumentException("EPS input limit");
        var in = Channels.newInputStream(file);
        var prefix = in.readNBytes(EpsContainer.HEADER_SIZE);
        var section = EpsContainer.parseHeader(prefix, Math.toIntExact(size)).postScript();
        file.position(section.offset());
        return new SectionInput(in, section.length());
    }

    private static final class SectionInput extends InputStream {
        private final InputStream source;
        private int remaining;
        SectionInput(InputStream source, int length) {
            this.source = source;
            remaining = length;
        }
        @Override public int read() throws IOException {
            if (remaining == 0) return -1;
            int value = source.read();
            if (value < 0) throw new EOFException("Truncated EPS section");
            remaining--;
            return value;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return 0;
            if (remaining == 0) return -1;
            int n = source.read(b, off, Math.min(len, remaining));
            if (n < 0) throw new EOFException("Truncated EPS section");
            remaining -= n;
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
    private static Viewport inspect(InputStream input, boolean preferHiRes) throws IOException {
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
            if(preferHiRes&&line.startsWith("%%HiResBoundingBox:")&&(header||trailer&&hiresAtEnd)) {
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
