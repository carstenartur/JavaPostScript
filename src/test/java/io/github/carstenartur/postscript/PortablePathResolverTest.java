package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import java.util.List;
import io.github.carstenartur.postscript.render.Java2DClipPathResolver;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import static org.junit.jupiter.api.Assertions.*;

class PortablePathResolverTest {
    private Interpreter interpreter(ClipPathResolver resolver){
        return new Interpreter(100000,new PortableTrueType(),1000000,100000,100000,null,null,null,resolver);
    }
    @Test void nominalHairline(){
        var i=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,null,new PortablePathResolver());
        assertEquals(List.of(2.,4.5,18.,5.5),i.execute("0 setlinewidth 2 5 moveto 18 5 lineto strokepath pathbbox"));
        assertEquals(List.of(1.,2.25,9.,2.75),i.execute("2 2 scale 0 setlinewidth 1 2.5 moveto 9 2.5 lineto strokepath pathbbox"));
    }
    @Test void complexClips(){
        String[] cases={
            "0 0 10 10 rectclip 5 5 10 10 rectclip",
            "0 0 moveto 20 0 lineto 20 8 lineto 8 8 lineto 8 20 lineto 0 20 lineto closepath clip 3 3 15 15 rectclip",
            "0 0 20 20 rectclip newpath 0 0 moveto 20 0 lineto 20 20 lineto 0 20 lineto closepath 5 5 moveto 15 5 lineto 15 15 lineto 5 15 lineto closepath eoclip",
            "newpath 10 10 9 0 360 arc closepath clip 5 0 10 20 rectclip",
            "newpath 0 0 moveto 20 20 lineto 20 0 lineto 0 20 lineto closepath eoclip",
            "0 0 8 8 rectclip 12 12 8 8 rectclip"
        };
        var renderer=new Java2DRenderer(1,1000000);
        for(String clip:cases){
            String source=clip+" clippath initclip 1 0 0 setrgbcolor fill";
            BufferedImage actual=renderer.render(interpreter(new PortablePathResolver()).renderStreaming(source),new Viewport(0,0,20,20)),
                reference=renderer.render(interpreter(new Java2DClipPathResolver()).renderStreaming(source),new Viewport(0,0,20,20));
            int error=0;
            for(int y=0;y<20;y++)for(int x=0;x<20;x++)error+=Math.abs((actual.getRGB(x,y)>>>24)-(reference.getRGB(x,y)>>>24));
            assertTrue(error/(400.0*255)<.02,clip+" MAE "+error/(400.0*255));
        }
    }
    @Test void strokeOutlines(){
        var viewport=new Viewport(0,0,20,20);var renderer=new Java2DRenderer(2,1000000);
        String[] cases={"2 setlinewidth 3 3 moveto 15 3 lineto 15 15 lineto", "3 setlinewidth 1 setlinecap 1 setlinejoin 2 4 moveto 15 4 lineto 10 16 lineto", "3 setlinewidth 2 setlinecap 2 setlinejoin [4 2] 1 setdash 2 5 moveto 16 15 lineto"};
        for(String ps:cases){
            var drawing=interpreter(new PortablePathResolver()).renderStreaming(ps+" stroke").drawings().getFirst();
            var portable=new PortablePathResolver().stroke(drawing,100000);
            var expected=new Java2DClipPathResolver().stroke(drawing,100000);
            var actualImage=renderer.render(new GraphicsModel.Page(List.of(new GraphicsModel.Drawing(portable,GraphicsModel.Paint.FILL,drawing.color(),1,GraphicsModel.Matrix.identity()))),viewport);
            var reference=renderer.render(new GraphicsModel.Page(List.of(new GraphicsModel.Drawing(expected,GraphicsModel.Paint.FILL,drawing.color(),1,GraphicsModel.Matrix.identity()))),viewport);
            int error=0;for(int y=0;y<40;y++)for(int x=0;x<40;x++)error+=Math.abs((actualImage.getRGB(x,y)>>>24)-(reference.getRGB(x,y)>>>24));
            assertTrue(error/(1600.0*255)<.02,ps+" MAE "+error/(1600.0*255));
        }
    }
    @Test void strokePathComputesUnionBoundary(){
        var i=interpreter(new PortablePathResolver());
        assertEquals(List.of(2.,2.,12.,4.),i.execute("2 setlinewidth 2 3 moveto 12 3 lineto strokepath pathbbox"));
        assertEquals(List.of(2.,2.,13.,12.),i.execute("2 setlinewidth 2 3 moveto 12 3 lineto 12 12 lineto strokepath pathbbox"));
    }
    @Test void rectangleBounds(){
        var i=interpreter(new PortablePathResolver());
        assertEquals(List.of(5.,5.,10.,10.),i.execute("0 0 10 10 rectclip 5 5 10 10 rectclip clippath pathbbox"));
    }
}
