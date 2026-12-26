package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.render.PortableSvg;
import org.teavm.jso.JSExport;

/** Same core as the JVM; browser adapter has no filesystem or desktop codec capabilities. */
public final class BrowserApi {
    private BrowserApi(){}
    public static void main(String[] args) {}
    @JSExport
    public static String renderSvg(String source,int budget,double x,double y,double width,double height){
        if(budget<=0||budget>1_000_000||source.length()>1_000_000||width>20000||height>20000)
            throw new IllegalArgumentException("browser limits");
        return PortableSvg.render(source,budget,x,y,width,height);
    }
}
