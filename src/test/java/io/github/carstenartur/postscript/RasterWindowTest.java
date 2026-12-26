package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.junit.jupiter.api.Test;
import static io.github.carstenartur.postscript.GraphicsModel.*;
import static org.junit.jupiter.api.Assertions.*;

class RasterWindowTest {
    private static final List<Double> UNIT=List.of(0d,1d);
    private static final Color BLACK=new Color(0,0,0);
    private static ContinuousShading gradient(CmykColorTransform transform){
        var sample=new ContinuousShading.Sampled(UNIT,UNIT,2,8,UNIT,UNIT,new byte[]{0,-1});
        var channels=new ContinuousShading.Channels(UNIT,List.of(sample,sample,sample,sample));
        return new ContinuousShading(2,"DeviceCMYK",List.of(0d,0d,50d,20d),
                UNIT,true,true,channels,Matrix.identity(),transform);
    }

    @Test void boundedSamplingRetainsFullGridAndBudget(){
        var s=gradient(null);
        var full=s.raster(0,0,80,40,80,40,3200);
        var part=s.rasterWindow(0,0,80,40,80,40,3200,10,7,30,27);
        assertEquals(full.imageToPage(),part.imageToPage());
        for(int y=0;y<40;y++)for(int x=0;x<80;x++)for(int c=0;c<4;c++)
            assertEquals(x>=10&&x<30&&y>=7&&y<27?full.sample(x,y,c):0,part.sample(x,y,c));
        assertThrows(IllegalArgumentException.class,()->s.rasterWindow(0,0,80,40,80,40,3199,0,0,1,1));
        assertThrows(IndexOutOfBoundsException.class,()->s.rasterWindow(0,0,80,40,80,40,3200,0,0,81,1));
    }

    @Test void customTransformsStillSeeInvisiblePixels(){
        int[] calls={0};
        var s=gradient((c,m,y,k)->{calls[0]++;return BLACK;});
        s.rasterWindow(0,0,80,40,80,40,3200,2,2,3,3);
        assertEquals(3200,calls[0]);
    }

    @Test void fractionalClippedGradientMatchesFullRaster(){
        var s=gradient(null);
        var clip=new Clip(List.of(new Move(new Point(4,6)),new Line(new Point(49,16)),
                new Line(new Point(12,33)),new Close()),true,null);
        var v=new Viewport(-13.25,-2.6,97.3,41.7);
        for(var mode:Java2DRenderer.StrokeCoverage.values()){
            var renderer=new Java2DRenderer(1.37,100000,mode);
            int w=renderer.pixelExtent(v.width()),h=renderer.pixelExtent(v.height());
            var raster=s.raster(v.x(),v.y(),v.width(),v.height(),w,h,100000);
            var expected=renderer.render(new Page(List.of(Drawing.image(raster,BLACK,clip))),v);
            var actual=renderer.render(new Page(List.of(Drawing.shade(s,clip))),v);
            assertArrayEquals(expected.getRGB(0,0,w,h,null,0,w),actual.getRGB(0,0,w,h,null,0,w));
        }
    }

    @Test void stripKeepsWideStrokeBeyondItsCentreLine() throws Exception {
        var line=new Drawing(List.of(new Move(new Point(0,100)),new Line(new Point(800,100))),
                Paint.STROKE,BLACK,20,new Matrix(1,0,0,4,0,0),1,0,1);
        var page=new Page(List.of(line));
        var v=new Viewport(0,0,800,800);
        var renderer=new Java2DRenderer(1,640000);
        var strips=new ByteArrayOutputStream();
        var full=new ByteArrayOutputStream();
        renderer.writeRgb(page,v,32,640000,strips);
        renderer.writeRgb(page,v,800,640000,full);
        assertArrayEquals(full.toByteArray(),strips.toByteArray());
        assertEquals(0,strips.toByteArray()[3*(730*800+300)]);
    }

    private static Drawing triangle(double x,double y,double size,Color color,Clip clip){
        return new Drawing(List.of(new Move(new Point(x,y)),new Line(new Point(x+size,y)),
                new Line(new Point(x,y+size)),new Close()),Paint.FILL,color,1,Matrix.identity(),10,0,0,List.of(),0,clip);
    }

    @Test void reusedTilesAndContoursRespectTheirCurrentBounds(){
        var v=new Viewport(0,0,256,256);
        var red=new Color(1,0,0);
        var clip=new Clip(triangle(120,120,40,BLACK,null).path(),false,null);
        var page=new Page(List.of(triangle(5,5,90,BLACK,null),triangle(105,50,5,red,null),
                triangle(115,115,90,red,clip),triangle(190,190,20,BLACK,null)));
        for(int scale:new int[]{1,4}){
            var renderer=new Java2DRenderer(scale,1100000,Java2DRenderer.StrokeCoverage.PREVIEW);
            var image=renderer.render(page,v);
            assertEquals(0xffff0000,image.getRGB(106*scale,205*scale));
            assertEquals(0,image.getRGB(120*scale,201*scale));
            assertEquals(0xffff0000,image.getRGB(130*scale,126*scale));
            assertEquals(0,image.getRGB(175*scale,130*scale));
            assertEquals(0xff000000,image.getRGB(195*scale,61*scale));
        }
    }
}
