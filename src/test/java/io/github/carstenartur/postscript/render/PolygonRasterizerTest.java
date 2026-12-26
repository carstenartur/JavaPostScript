package io.github.carstenartur.postscript.render;

import static io.github.carstenartur.postscript.GraphicsModel.*;
import static io.github.carstenartur.postscript.render.Java2DRenderer.*;
import static org.junit.jupiter.api.Assertions.*;

import java.awt.BasicStroke;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class PolygonRasterizerTest {
    private static final int RED=0xffff0000,BLUE=0xff0000ff;
    private static final Color INK=new Color(1,0,0);
    private final BufferedImage image=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
    private final PolygonRasterizer raster=new PolygonRasterizer(image,1,0,32);

    private static Path2D.Double path(double... p){
        var result=new Path2D.Double();
        result.moveTo(p[0],p[1]);
        for(int i=2;i<p.length;i+=2)result.lineTo(p[i],p[i+1]);
        return result;
    }

    @Test void concavePolygonAndAlphaOverlap(){
        assertTrue(raster.fill(path(-4,0,16,0,16,8,8,8,8,16,-4,16),RED));
        assertEquals(RED,image.getRGB(0,20));
        assertEquals(0,image.getRGB(12,20));
        assertTrue(raster.fill(path(4.5,0,24,0,24,20,4.5,20),BLUE));
        assertEquals(0xff7f0080,image.getRGB(4,20));
        assertEquals(BLUE,image.getRGB(5,20));
        assertEquals(0,image.getRGB(24,20));
    }

    @Test void twiceWoundPolygonHonorsBothRules(){
        var twice=path(1,1,21,1,21,21,1,21,1,1,21,1,21,21,1,21);
        twice.setWindingRule(Path2D.WIND_EVEN_ODD);
        assertTrue(raster.fill(twice,BLUE));
        assertEquals(0,image.getRGB(7,22));
        twice.setWindingRule(Path2D.WIND_NON_ZERO);
        assertTrue(raster.fill(twice,BLUE));
        assertEquals(BLUE,image.getRGB(7,22));
    }

    @Test void lineCapsAndUnsupportedTransforms(){
        var segments=List.<Segment>of(new Move(new Point(5,8)),new Line(new Point(21,8)));
        for(int cap:new int[]{BasicStroke.CAP_BUTT,BasicStroke.CAP_SQUARE}){
            var d=new Drawing(segments,Paint.STROKE,INK,4,Matrix.identity(),10,cap,0);
            assertTrue(raster.line(d,new BasicStroke(4,cap,0),RED));
            assertEquals(RED,image.getRGB(7,24));
            assertEquals(cap==BasicStroke.CAP_BUTT?0:RED,image.getRGB(4,24));
        }
        assertFalse(raster.line(new Drawing(segments,Paint.STROKE,INK,4,new Matrix(1,1,0,1,0,0)),new BasicStroke(4),BLUE));
        assertEquals(RED,image.getRGB(7,24));
    }

    @Test void fallbackNeverPartiallyPaints(){
        var shape=path(0,0,30,0,30,30);
        shape.curveTo(10,25,1,20,0,0);
        assertFalse(raster.fill(shape,BLUE));
        assertFalse(raster.sampled(path(1,1,25,25,1,25,25,1),0,0,RED));
        var longPath=path(1,1,29,1,29,29);
        for(int i=0;i<70;i++)longPath.lineTo(i,8);
        assertFalse(raster.fill(longPath,RED));
        assertArrayEquals(new int[1024],image.getRGB(0,0,32,32,null,0,32));
    }

    @Test void triangleInSubimageUsesStrideAndOffset(){
        var view=image.getSubimage(7,8,16,16);
        var scan=new PolygonRasterizer(view,1,0,16);
        assertTrue(scan.sampled(path(0,0,16,0,0,16),0,0,RED));
        assertEquals(RED,image.getRGB(7,23));
        assertEquals(0,image.getRGB(6,23));
        assertEquals(0,image.getRGB(7,24));
        assertEquals(0,image.getRGB(22,8));
    }

    @Test void clippedFillsAndCurvesUseJava2D(){
        var clip=new Clip(List.of(new Move(new Point(1,2)),new Line(new Point(24,1)),
                new Line(new Point(17,21)),new Close()),false,null);
        var fill=new Drawing(List.of(new Move(new Point(1,1)),new Line(new Point(29,2)),
                new Line(new Point(5,30))),Paint.FILL,INK,1,Matrix.identity(),10,0,0,List.of(),0,clip);
        var curve=new Drawing(List.of(new Move(new Point(5,5)),new Curve(new Point(30,2),
                new Point(20,18),new Point(31,31))),Paint.FILL,INK,1,Matrix.identity());
        var page=new Page(List.of(fill,curve));
        var v=new Viewport(0,0,32,32);
        var a=new Java2DRenderer(1,1024,StrokeCoverage.PREVIEW).render(page,v);
        var b=new Java2DRenderer(1,1024,StrokeCoverage.PREVIEW,ScanConversion.POLYGON).render(page,v);
        assertArrayEquals(a.getRGB(0,0,32,32,null,0,32),b.getRGB(0,0,32,32,null,0,32));
        assertThrows(IllegalArgumentException.class,()->new Java2DRenderer(1,1024,StrokeCoverage.GEOMETRIC,ScanConversion.POLYGON));
    }
}
