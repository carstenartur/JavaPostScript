package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.render.PortableSvg;
import io.github.carstenartur.postscript.Interpreter.MaskSampling;
import org.teavm.jso.JSExport;

/** Same core as the JVM; browser adapter has no filesystem or desktop codec capabilities. */
public final class BrowserApi {
    private BrowserApi(){}
    public static void main(String[] args) {}
    @JSExport
    public static String renderSvg(String source,int budget,double x,double y,double width,double height,String fonts,int grid,String samples,boolean nearestMask){
        if(budget<=0||budget>1_000_000||source.length()>1_000_000||width>20000||height>20000)
            throw new IllegalArgumentException("browser limits");
        io.github.carstenartur.postscript.CmykColorTransform transform=null;
        if(grid!=0){
            if(grid<2||grid>21||samples==null||samples.length()!=3*grid*grid*grid*grid)
                throw new IllegalArgumentException("CMYK table size");
            byte[] data=new byte[samples.length()];
            for(int i=0;i<data.length;i++)data[i]=(byte)samples.charAt(i);
            transform=new io.github.carstenartur.postscript.SampledCmykTransform(grid,data);
        }
        if(fonts==null)fonts="";
        if(fonts.length()>4_003_000)throw new IllegalArgumentException("font limits");
        var supplied=new java.util.HashMap<String,byte[]>();
        for(int at=0;at<fonts.length();){
            int end=fonts.indexOf(':',at);
            if(end<=at||end-at>128||supplied.size()>=16)throw new IllegalArgumentException("font name");
            String name=fonts.substring(at,end);
            int next=fonts.indexOf(':',end+1);
            if(next<0||next-end>8)throw new IllegalArgumentException("font length");
            int size=Integer.parseInt(fonts.substring(end+1,next));
            at=next+1;
            if(size<=0||size>1_000_000||size>fonts.length()-at)throw new IllegalArgumentException("font data");
            byte[] data=new byte[size];
            for(int i=0;i<size;i++)data[i]=(byte)fonts.charAt(at++);
            supplied.put(name,data);
        }
        return PortableSvg.render(source,budget,x,y,width,height,supplied.isEmpty()?
                new io.github.carstenartur.postscript.PortableTrueType():
                new io.github.carstenartur.postscript.HostFontMap(supplied),transform,nearestMask?MaskSampling.NEAREST:MaskSampling.HONOR_HINT);
    }
}
