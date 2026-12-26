package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel;
import io.github.carstenartur.postscript.GraphicsModel.*;
import io.github.carstenartur.postscript.RasterImage;
import io.github.carstenartur.postscript.ContinuousShading;
import io.github.carstenartur.postscript.MeshShading;
import io.github.carstenartur.postscript.PatchShading;
import io.github.carstenartur.postscript.Shading;
import io.github.carstenartur.postscript.CalculatorFunction;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.zip.DeflaterOutputStream;

/** PDF 1.4 adapter: vector paths, clipping, affine strokes, raster XObjects and soft masks. */
public final class PdfRenderer implements PageRenderer<byte[]> {
    private final PdfArchive archive;
    public static PdfRenderer pdfA2b(byte[] srgbProfile){
        return new PdfRenderer(128L*1024*1024,100_000,new PdfArchive(srgbProfile));
    }
    private final long maxBytes;
    private final int maxObjects;
    public PdfRenderer(){this(128L*1024*1024,100_000);}
    public PdfRenderer(long maxBytes,int maxObjects){this(maxBytes,maxObjects,null);}
    private PdfRenderer(long maxBytes,int maxObjects,PdfArchive archive){
        this.archive=archive;
        if(maxBytes<=0||maxBytes>9_999_999_999L||maxObjects<5)throw new IllegalArgumentException("PDF limits");
        this.maxBytes=maxBytes;this.maxObjects=maxObjects;
    }
    @Override public byte[] render(Page page,Viewport viewport){return renderPages(List.of(page),viewport);}
    public byte[] renderPages(List<Page> pages,Viewport viewport){
        var out=new ByteArrayOutputStream();
        try{var doc=open(out);for(var page:pages)doc.addPage(page,viewport);doc.finish();return out.toByteArray();}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    /** Write a PDF incrementally. The caller owns the stream and must call finish exactly once. */
    public Document open(OutputStream destination) throws IOException {return new Document(destination);}
    private static String num(double x){
        if(!Double.isFinite(x))throw new IllegalArgumentException("invalid PDF coordinate");
        // Double.toString already emits the shortest decimal. PDF disallows exponents.
        if(x==(int)x)return Integer.toString((int)x);
        double magnitude=Math.abs(x);
        if(magnitude>=0.001&&magnitude<10000000)return Double.toString(x);
        return BigDecimal.valueOf(x).stripTrailingZeros().toPlainString();
    }
    private static String numbers(double... values){var result=new StringBuilder();for(double value:values)result.append(num(value)).append(' ');return result.toString();}
    private static String array(List<Double> values){var result=new StringBuilder("[");for(double value:values)result.append(num(value)).append(' ');return result.append(']').toString();}
    private static String matrix(Matrix m){return numbers(m.a(),m.b(),m.c(),m.d(),m.e(),m.f())+"cm\n";}
    private static Matrix inverse(Matrix m){
        try{return m.inverse();}
        catch(IllegalArgumentException ex){throw new IllegalArgumentException("singular PDF stroke",ex);}
    }
    private static final class Limited extends OutputStream {
        final OutputStream target;final long limit;long count;
        Limited(OutputStream target,long limit){this.target=Objects.requireNonNull(target);this.limit=limit;}
        private void space(int n){if(n<0||n>limit-count)throw new IllegalArgumentException("limitcheck: PDF output bytes");}
        @Override public void write(int b)throws IOException{space(1);target.write(b);count++;}
        @Override public void write(byte[] b,int off,int len)throws IOException{Objects.checkFromIndexSize(off,len,b.length);space(len);target.write(b,off,len);count+=len;}
        void ascii(String value)throws IOException{write(value.getBytes(StandardCharsets.US_ASCII));}
        @Override public void flush()throws IOException{target.flush();}
    }
    private static void path(Limited content,List<Segment> segments,Matrix transform) throws IOException {
        try{
            GraphicsModel.traverse(segments,new PathSink(){
                private String point(double x,double y){var p=transform.apply(x,y);return num(p.x())+" "+num(p.y())+" ";}
                private void write(String value){try{content.ascii(value);}catch(IOException e){throw new UncheckedIOException(e);}}
                public void move(double x,double y){write(point(x,y)+"m\n");}
                public void line(double x,double y){write(point(x,y)+"l\n");}
                public void curve(double a,double b,double c,double d,double x,double y){write(point(a,b)+point(c,d)+point(x,y)+"c\n");}
                public void close(){write("h\n");}
            });
        }catch(UncheckedIOException e){throw e.getCause();}
    }
    public final class Document {
        private final Limited out;
        private final ArrayList<Long> offsets=new ArrayList<>();
        private final ArrayList<Integer> pages=new ArrayList<>();
        private boolean finished;
        private Sides sides;
        private Document(OutputStream destination)throws IOException{
            out=new Limited(destination,maxBytes);
            offsets.add(0L);reserve();reserve(); // catalog and page tree
            out.ascii(archive==null?"%PDF-1.4\n%":"%PDF-1.7\n%");out.write(new byte[]{(byte)0xe2,(byte)0xe3,(byte)0xcf,(byte)0xd3,10});
        }
        private int reserve(){if(offsets.size()>maxObjects)throw new IllegalArgumentException("limitcheck: PDF objects");offsets.add(-1L);return offsets.size()-1;}
        private void start(int id)throws IOException{if(offsets.get(id)!=-1)throw new IllegalStateException("duplicate PDF object");offsets.set(id,out.count);out.ascii(id+" 0 obj\n");}
        private void end()throws IOException{out.ascii("\nendobj\n");}
        private void object(int id,String body)throws IOException{start(id);out.ascii(body);end();}
        private int stream(String dict,byte[] data)throws IOException{
            int id=reserve();start(id);out.ascii("<< "+dict+" /Length "+data.length+" >>\nstream\n");out.write(data);out.ascii("\nendstream");end();return id;
        }
    private String function(ContinuousShading.Function f)throws IOException{
        String common=" /Domain "+array(f.domain())+(f.range().isEmpty()?"":" /Range "+array(f.range()));
        return switch(f){
            case ContinuousShading.Exponential e -> "<< /FunctionType 2"+common+" /C0 "+array(e.c0())+" /C1 "+array(e.c1())+" /N "+num(e.exponent())+" >>";
            case ContinuousShading.Sampled t -> stream("/FunctionType 0"+common+" /Size ["+t.size()+"] /BitsPerSample "+t.bits()+" /Order 1 /Encode "+array(t.encode())+" /Decode "+array(t.decode()),t.data())+" 0 R";
            case ContinuousShading.SampledGrid t -> stream("/FunctionType 0"+common+" /Size ["+t.width()+" "+t.height()+"] /BitsPerSample "+t.bits()+" /Order 1 /Encode "+array(t.encode())+" /Decode "+array(t.decode()),t.data())+" 0 R";
            case CalculatorFunction t -> stream("/FunctionType 4"+common,t.pdfProgram().getBytes(StandardCharsets.US_ASCII))+" 0 R";
            case ContinuousShading.Channels t -> {var b=new StringBuilder("[");for(var child:t.functions())b.append(function(child)).append(' ');yield b+"]";}
            case ContinuousShading.Stitching t -> {var b=new StringBuilder("<< /FunctionType 3"+common+" /Functions [");for(var child:t.functions())b.append(function(child)).append(' ');yield b+"] /Bounds "+array(t.bounds())+" /Encode "+array(t.encode())+" >>";}
        };
    }
        private String colorSpace(Shading shade)throws IOException{
            if(!shade.colorSpace().equals("DeviceCMYK")||shade.transform()==null)return "/"+shade.colorSpace();
            byte[] profile=shade.transform().profile();
            if(profile.length==0)throw new IllegalArgumentException("unsupported: custom CMYK conversion has no ICC profile for PDF shading");
            if(profile.length>16*1024*1024)throw new IllegalArgumentException("limitcheck: ICC profile");
            return "[/ICCBased "+stream("/N 4 /Alternate /DeviceCMYK",profile)+" 0 R]";
        }
        private static int quantize(double value,List<Double> decode,int offset,double maximum){
            double low=decode.get(offset),high=decode.get(offset+1);
            return (int)Math.round(Math.clamp((value-low)/(high-low),0,1)*maximum);
        }
        private static void writeCoordinates(java.io.DataOutputStream out,List<Double> decode,
                                             double x,double y)throws IOException{
            out.writeInt(quantize(x,decode,0,4294967295.0));
            out.writeInt(quantize(y,decode,2,4294967295.0));
        }
        private static void writeChannels(java.io.DataOutputStream out,List<Double> decode,
                                          List<Double> values,int channels)throws IOException{
            for(int i=0;i<channels;i++)out.writeShort(quantize(values.get(i),decode,4+2*i,65535.0));
        }
        private int patch(PatchShading mesh)throws IOException{
            var decode=mesh.decode();var data=new ByteArrayOutputStream();
            try(var encoded=new java.io.DataOutputStream(new Limited(data,maxBytes-out.count))){
                for(var patch:mesh.patches()){
                    encoded.writeByte(0);
                    for(var p:patch.points())writeCoordinates(encoded,decode,p.x(),p.y());
                    for(var color:patch.colors())writeChannels(encoded,decode,color,mesh.channels());
                }
            }
            return stream("/ShadingType "+mesh.type()+" /ColorSpace "+colorSpace(mesh)+" /BitsPerCoordinate 32 /BitsPerComponent 16 /BitsPerFlag 8 /Decode "+array(decode)+(mesh.function()==null?"":" /Function "+function(mesh.function())),data.toByteArray());
        }
        private int mesh(MeshShading mesh)throws IOException{
            var decode=mesh.decode();
            var data=new ByteArrayOutputStream();
            try(var encoded=new java.io.DataOutputStream(new Limited(data,maxBytes-out.count))){
                for(var t:mesh.triangles())for(var v:List.of(t.a(),t.b(),t.c())){
                    // Encode independent triangles; winding and interpolation are preserved.
                    encoded.writeByte(0);
                    writeCoordinates(encoded,decode,v.x(),v.y());
                    writeChannels(encoded,decode,v.values(),mesh.channels());
                }
            }
            return stream("/ShadingType 4 /ColorSpace "+colorSpace(mesh)+" /BitsPerCoordinate 32 /BitsPerComponent 16 /BitsPerFlag 8 /Decode "+array(decode)+(mesh.function()==null?"":" /Function "+function(mesh.function())),data.toByteArray());
        }
        private int stencilImage(RasterImage raster)throws IOException{
            var data=new ByteArrayOutputStream();
            try(var zip=new DeflaterOutputStream(new Limited(data,maxBytes-out.count))){
                PdfStencil.write(raster,zip);
            }
            return stream("/Type /XObject /Subtype /Image /ImageMask true /BitsPerComponent 1 /Decode [1 0] "+
                    (raster.interpolate()?"/Interpolate true ":"")+"/Width "+raster.width()+
                    " /Height "+raster.height()+" /Filter /FlateDecode",data.toByteArray());
        }
        private int image(Drawing drawing,boolean alpha)throws IOException{
            var raster=drawing.raster();
            boolean cmyk=archive==null&&raster.format()==RasterImage.Format.CMYK8;
            boolean gray=alpha||raster.format()==RasterImage.Format.GRAY8;
            var bytes=new ByteArrayOutputStream();
            try(var zip=new DeflaterOutputStream(new Limited(bytes,maxBytes-out.count))){
                int rowSize=Math.multiplyExact(raster.width(),gray?1:cmyk?4:3);if(rowSize>maxBytes-out.count)throw new IllegalArgumentException("limitcheck: PDF raster row");byte[] row=new byte[rowSize];
                for(int y=0;y<raster.height();y++){
                    int at=0;
                    for(int x=0;x<raster.width();x++){
                        if(gray)row[at++]=(byte)raster.sample(x,y,alpha&&raster.format()==RasterImage.Format.RGBA8?3:0);
                        else if(cmyk){
                            for(int k=0;k<4;k++)row[at++]=(byte)raster.sample(x,y,k);
                        }else {
                            int rgb=raster.format()==RasterImage.Format.MASK8?color(drawing.color()):raster.rgb(x,y);
                            row[at++]=(byte)(rgb>>>16);row[at++]=(byte)(rgb>>>8);row[at++]=(byte)rgb;
                        }
                    }
                    zip.write(row);
                }
            }
            String mask="";
            if(!alpha&&(raster.format()==RasterImage.Format.MASK8||raster.format()==RasterImage.Format.RGBA8))mask=" /SMask "+image(drawing,true)+" 0 R";
            return stream("/Type /XObject /Subtype /Image "+(raster.interpolate()?"/Interpolate true ":"")+"/Width "+raster.width()+" /Height "+raster.height()+" /BitsPerComponent 8 /ColorSpace "+(gray?"/DeviceGray":cmyk?"/DeviceCMYK":"/DeviceRGB")+" /Filter /FlateDecode"+mask,bytes.toByteArray());
        }
        private int color(Color color){return ((int)Math.round(color.red()*255)<<16)|((int)Math.round(color.green()*255)<<8)|(int)Math.round(color.blue()*255);}
        private String pdfName(String name){
            var out=new StringBuilder("/");String hex="0123456789ABCDEF";
            for(int i=0;i<name.length();i++){int b=name.charAt(i)&255;if(b>=33&&b<=126&&"()<>[]{}/%#".indexOf(b)<0)out.append((char)b);else out.append('#').append(hex.charAt(b>>>4)).append(hex.charAt(b&15));}
            return out.toString();
        }
        private static void drawImage(Limited content,StringBuilder resources,RasterImage raster,
                                      String name,int image)throws IOException{
            resources.append('/').append(name).append(' ').append(image).append(" 0 R ");
            var m=raster.imageToPage().concat(new Matrix(raster.width(),0,0,-raster.height(),0,raster.height()));
            content.ascii(matrix(m)+"/"+name+" Do\n");
        }
        public void addPage(Page page,Viewport viewport)throws IOException{
            if(finished)throw new IllegalStateException("PDF finished");Objects.requireNonNull(page);Objects.requireNonNull(viewport);
            if(archive!=null)archive.check(page,viewport);
            if(sides!=null&&sides!=page.sides())throw new IllegalArgumentException("PDF duplex preferences must be uniform");
            sides=page.sides();
            var data=new ByteArrayOutputStream();var content=new Limited(data,maxBytes-out.count);var resources=new StringBuilder();var shades=new StringBuilder();var states=new StringBuilder();var colorSpaces=new StringBuilder();int imageIndex=0,shadeIndex=0,stateIndex=0,colorIndex=0;
            content.ascii("q\n"+matrix(new Matrix(1,0,0,1,-viewport.x(),-viewport.y())));
            var thresholds=new java.util.IdentityHashMap<Threshold,String>();
            for(var drawing:page.drawings()){
                content.ascii("q\n");
                var ink=drawing.ink();
                boolean stencil=archive==null&&ink!=null&&drawing.raster()!=null&&drawing.raster().format()==RasterImage.Format.MASK8;
                if(ink!=null&&ink.requiresNativeOutput()){
                    String name="GS"+(++stateIndex);int state=reserve();
                    object(state,"<< /Type /ExtGState /OP "+ink.overprint()+" /op "+ink.overprint()+" /OPM "+(ink.mode()?1:0)+" >>");states.append("/").append(name).append(" ").append(state).append(" 0 R ");
                    content.ascii("/"+name+" gs\n");
                }
                boolean stroke=drawing.paint()==Paint.STROKE;
                if(stencil||drawing.raster()==null&&drawing.shading()==null){
                    var c=drawing.color();
                    if(ink!=null&&(stencil||ink.requiresNativeOutput())){
                        if(ink.spot()!=null){
                            var spot=ink.spot();String resource="CS"+(++colorIndex);
                            StringBuilder names=new StringBuilder();for(String colorant:spot.names())names.append(pdfName(colorant)).append(' ');
                            colorSpaces.append('/').append(resource).append(" [").append(spot.separation()?"/Separation "+names:"/DeviceN ["+names+"] ").append('/').append(spot.alternate()).append(' ').append(function(spot.transform())).append("] ");
                            content.ascii("/"+resource+(stroke?" CS\n":" cs\n"));
                            for(double tint:spot.tints())content.ascii(num(tint)+" ");
                            content.ascii(stroke?"SCN\n":"scn\n");
                        }else content.ascii(numbers(ink.cyan(),ink.magenta(),ink.yellow(),ink.black())+(stroke?"K\n":"k\n"));
                    }else content.ascii(numbers(c.red(),c.green(),c.blue())+(stroke?"RG\n":"rg\n"));
                }
                if(drawing.threshold()!=null){
                    var t=drawing.threshold();String resource=thresholds.get(t);
                    if(resource==null){
                        int ht=stream("/Type /Halftone /HalftoneType 6 /Width "+t.width()+" /Height "+t.height(),t.values().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
                        int gs=reserve();object(gs,"<< /Type /ExtGState /HT "+ht+" 0 R >>");
                        resource="GS"+(++stateIndex);thresholds.put(t,resource);
                        states.append('/').append(resource).append(' ').append(gs).append(" 0 R ");
                    }
                    content.ascii("/"+resource+" gs\n");
                }
                for(var clip=drawing.clip();clip!=null;clip=clip.parent()){
                    path(content,clip.path(),Matrix.identity());content.ascii(clip.evenOdd()?"W* n\n":"W n\n");
                }
                if(drawing.shading() instanceof io.github.carstenartur.postscript.TransferredShading||drawing.shading()!=null&&drawing.shading().colorSpace().equals("DeviceCMYK")&&drawing.shading().transform()!=null&&!drawing.shading().transform().hasProfile()){
                    // Explicit host conversion without a serializable ICC profile: do not silently discard it.
                    double scale=Math.min(1,Math.min(1000/viewport.width(),1000/viewport.height()));
                    int columns=Math.max(1,(int)Math.ceil(viewport.width()*scale)),rows=Math.max(1,(int)Math.ceil(viewport.height()*scale));
                    var raster=drawing.shading().raster(viewport.x(),viewport.y(),viewport.width(),viewport.height(),columns,rows,1000000);
                    var mapped=Drawing.image(raster,drawing.color(),drawing.clip());
                    String name="Im"+(++imageIndex);int image=image(mapped,false);
                    drawImage(content,resources,raster,name,image);
                }else if(drawing.shading()!=null){
                    var shade=drawing.shading();String name="Sh"+(++shadeIndex);int object;
                    if(shade instanceof ContinuousShading continuous){
                        object=reserve();
                        object(object,"<< /ShadingType "+continuous.type()+" /ColorSpace "+colorSpace(continuous)+(continuous.type()==1?" /Domain "+array(continuous.domain()):" /Coords "+array(continuous.coords())+" /Domain "+array(continuous.domain())+" /Extend ["+continuous.extendStart()+" "+continuous.extendEnd()+"]")+" /Function "+function(continuous.function())+" >>");
                    }else if(shade instanceof MeshShading mesh)object=mesh(mesh);
                    else if(shade instanceof PatchShading patch)object=patch(patch);
                    else throw new IllegalStateException("unknown shading");
                    shades.append("/").append(name).append(" ").append(object).append(" 0 R ");
                    content.ascii(matrix(shade.matrix())+"/"+name+" sh\n");
                }else if(drawing.raster()!=null){
                    var raster=drawing.raster();String name="Im"+(++imageIndex);int image=stencil?stencilImage(raster):image(drawing,false);
                    drawImage(content,resources,raster,name,image);
                }else{
                    Matrix transform=Matrix.identity();
                    if(stroke){
                        transform=inverse(drawing.strokeMatrix());content.ascii(matrix(drawing.strokeMatrix()));
                        content.ascii(num(drawing.lineWidth())+" w\n"+drawing.lineCap()+" J\n"+drawing.lineJoin()+" j\n"+num(drawing.miterLimit())+" M\n[");
                        for(double dash:drawing.dash())content.ascii(num(dash)+" ");content.ascii("] "+num(drawing.dashOffset())+" d\n");
                    }
                    path(content,drawing.path(),transform);
                    content.ascii(stroke?"S\n":drawing.paint()==Paint.EVEN_ODD_FILL?"f*\n":"f\n");
                }
                content.ascii("Q\n");
            }
            content.ascii("Q\n");int contents=stream("",data.toByteArray());int id=reserve();
            object(id,"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+numbers(viewport.width(),viewport.height())+"] /Resources << /XObject << "+resources+" >> /Shading << "+shades+" >> /ExtGState << "+states+" >> /ColorSpace << "+colorSpaces+" >> >> /Contents "+contents+" 0 R >>");pages.add(id);
        }
        public void finish()throws IOException{
            if(finished)throw new IllegalStateException("PDF finished");
            if(pages.isEmpty())throw new IllegalStateException("PDF without pages");finished=true;
            var kids=new StringBuilder();for(int id:pages)kids.append(id).append(" 0 R ");
            object(2,"<< /Type /Pages /Count "+pages.size()+" /Kids ["+kids+"] >>");
            String catalog="";
            if(archive!=null){
                int metadata=stream("/Type /Metadata /Subtype /XML",PdfArchive.metadata());
                int profile=stream("/N 3",archive.profile());
                int intent=reserve();
                object(intent,"<< /Type /OutputIntent /S /GTS_PDFA1 /OutputConditionIdentifier (sRGB) /DestOutputProfile "+profile+" 0 R >>");
                catalog=" /Metadata "+metadata+" 0 R /OutputIntents ["+intent+" 0 R]";
            }
            if(sides!=Sides.UNSPECIFIED){
                String preference=switch(sides){
                    case LONG_EDGE->"DuplexFlipLongEdge";
                    case SHORT_EDGE->"DuplexFlipShortEdge";
                    case SIMPLEX->"Simplex";
                    default->throw new IllegalStateException();
                };
                catalog+=(archive==null?" /Version /1.7":"")+" /ViewerPreferences << /Duplex /"+preference+" >>";
            }
            object(1,"<< /Type /Catalog /Pages 2 0 R"+catalog+" >>");
            long xref=out.count;out.ascii("xref\n0 "+offsets.size()+"\n0000000000 65535 f \n");
            for(int i=1;i<offsets.size();i++){
                long offset=offsets.get(i);
                if(offset<0)throw new IllegalStateException("missing PDF object");
                String digits=Long.toString(offset);
                out.ascii("0".repeat(Math.max(0,10-digits.length()))+digits+" 00000 n \n");
            }
            out.ascii("trailer\n<< /Size "+offsets.size()+" /Root 1 0 R"+(archive==null?"":PdfArchive.trailerId())+" >>\nstartxref\n"+xref+"\n%%EOF\n");out.flush();
        }
    }
}
