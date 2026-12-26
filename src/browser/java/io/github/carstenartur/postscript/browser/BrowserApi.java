package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.render.PortableSvg;
import org.teavm.jso.JSExport;

/** Same core as the JVM; browser adapter has no filesystem or desktop codec capabilities. */
public final class BrowserApi {
    private BrowserApi(){}
    public static void main(String[] args) {}
    @JSExport
    public static String renderSvg(String source,int budget,double x,double y,double width,double height,String fonts){
        if(budget<=0||budget>1_000_000||source.length()>1_000_000||width>20000||height>20000)
            throw new IllegalArgumentException("browser limits");
        if(fonts==null||fonts.isEmpty())return PortableSvg.render(source,budget,x,y,width,height);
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
        return PortableSvg.render(source,budget,x,y,width,height,new io.github.carstenartur.postscript.HostFontMap(supplied));
    }
}
