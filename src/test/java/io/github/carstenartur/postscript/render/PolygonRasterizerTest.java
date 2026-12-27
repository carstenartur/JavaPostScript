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
    private final PostScriptRasterizer raster=new PostScriptRasterizer(image,1,0,32);

    private static Path2D.Double path(double... p){
        var result=new Path2D.Double();
        result.moveTo(p[0],p[1]);
        for(int i=2;i<p.length;i+=2)result.lineTo(p[i],p[i+1]);
        return result;
    }

    @Test void wideSpansMatchTheGeneralWindingRule(){
        var target=new BufferedImage(211,80,BufferedImage.TYPE_INT_ARGB);
        var reference=new BufferedImage(211,80,BufferedImage.TYPE_INT_ARGB);
        var direct=new PostScriptRasterizer(target,1,0,80);
        var general=new PostScriptRasterizer(reference,1,0,80);
        for(int i=0;i<32;i++){
            double x=i*.125-1,y=i*.25+4;
            int color=(i&1)==0?RED:BLUE;
            assertTrue(direct.fill(path(x,y,222,y,101.125,79,31,45.125),color));
            assertTrue(general.fill(path(x,y,50,y,222,y,101.125,79,31,45.125),color));
            assertArrayEquals(reference.getRGB(0,0,211,80,null,0,211),target.getRGB(0,0,211,80,null,0,211));
        }
    }

    @Test void rectangleRowsMatchGeneralScanConversion(){
        var reference=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        var general=new PostScriptRasterizer(reference,1,0,32);
        for(double a:new double[]{-1.25,0,3.125,7.75,31.25}){
            for(double b:new double[]{a+.125,a+.5,a+1,a+12.75}){
                assertTrue(raster.fill(path(a,.125,a,30.125,b,30.125,b,.125),RED));
                // Split one edge to force the general five-vertex path.
                assertTrue(general.fill(path(a,.125,a,15,a,30.125,b,30.125,b,.125),RED));
                assertArrayEquals(reference.getRGB(0,0,32,32,null,0,32),image.getRGB(0,0,32,32,null,0,32));
            }
        }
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
        var scan=new PostScriptRasterizer(view,1,0,16);
        assertTrue(scan.sampled(path(0,0,16,0,0,16),0,0,RED));
        assertEquals(RED,image.getRGB(7,23));
        assertEquals(0,image.getRGB(6,23));
        assertEquals(0,image.getRGB(7,24));
        assertEquals(0,image.getRGB(22,8));
    }

    @Test void nonConvexClipsAndOpenCurvesUseJava2D(){
        var clip=new Clip(List.of(new Move(new Point(1,2)),new Line(new Point(24,1)),
                new Line(new Point(8,7)),new Line(new Point(17,21)),new Close()),false,null);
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

    private static Clip clip(Clip parent,double... points){
        var segments=new java.util.ArrayList<Segment>();
        segments.add(new Move(new Point(points[0],points[1])));
        for(int i=2;i<points.length;i+=2)segments.add(new Line(new Point(points[i],points[i+1])));
        segments.add(new Close());
        return new Clip(segments,true,parent);
    }

    @Test void nestedClipsApplyToBothSamplersAndReset(){
        var box=clip(null,4,4,28,4,28,28,4,28,4,4);
        var triangle=clip(box,0,0,32,0,0,32);
        var square=path(0,0,32,0,32,32,0,32);
        assertTrue(raster.clip(triangle));
        assertTrue(raster.fill(square,RED));
        assertTrue(raster.sampled(square,0,0,BLUE));
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            boolean inside=x>=4&&x<28&&y>=4&&y<28&&x<y;
            assertEquals(inside?BLUE:0,image.getRGB(x,y));
        }
        assertTrue(raster.clip(null));
        assertTrue(raster.fill(square,RED));
        assertEquals(RED,image.getRGB(31,0));
    }

    @Test void invalidAndExcessiveClipsFallBack(){
        assertFalse(raster.clip(clip(null,0,0,20,20,0,20,20,0)));
        assertFalse(raster.clip(clip(null,0,0,20,0,5,5,0,20)));
        var c=clip(null,0,0,20,0,20,20,0,20);
        assertFalse(raster.clip(new Clip(c.path(),false,null,true)));
        for(int i=0;i<8;i++)c=new Clip(c.path(),false,c);
        assertFalse(raster.clip(c));
    }

    @Test void closedCubicAndHoleUseOneWindingSweep(){
        var shape=path(2,2,30,2,30,16);
        shape.curveTo(30,30,2,30,2,16);
        shape.closePath();
        shape.append(path(10,6,10,14,20,14,20,6),false);
        shape.closePath();
        assertTrue(raster.fill(shape,BLUE));
        assertEquals(BLUE,image.getRGB(16,10));
        assertEquals(0,image.getRGB(16,22));
        assertEquals(0,image.getRGB(16,1));
        shape.moveTo(5,5);
        shape.curveTo(1e6,1e6,0,1e6,20,20);
        shape.closePath();
        assertFalse(raster.fill(shape,RED));
        assertEquals(BLUE,image.getRGB(16,10));
    }

    @Test void switchingBetweenDirectAndAwtClipsDoesNotLeak(){
        var left=clip(null,0,0,400,0,400,800,0,800);
        var right=clip(null,400,0,800,0,800,800,400,800);
        var square=clip(null,0,0,800,0,800,800,0,800).path();
        var red=new Drawing(square,Paint.FILL,INK,1,Matrix.identity(),10,0,0,List.of(),0,left);
        var curve=List.<Segment>of(new Move(new Point(0,0)),new Line(new Point(800,0)),
                new Curve(new Point(800,800),new Point(400,800),new Point(0,800)));
        var blue=new Drawing(curve,Paint.FILL,new Color(0,0,1),1,Matrix.identity(),10,0,0,List.of(),0,right);
        var renderer=new Java2DRenderer(1,640000,StrokeCoverage.PREVIEW,ScanConversion.POLYGON);
        var result=renderer.render(new Page(List.of(blue,red,blue)),new Viewport(0,0,800,800));
        assertEquals(RED,result.getRGB(100,700));
        assertEquals(BLUE,result.getRGB(500,700));
        assertEquals(0,result.getRGB(799,0));
    }

    @Test void narrowClippedAxisPreservesJava2DCoverage(){
        var c=clip(null,0,0,30,0,30,30,0,30);
        var axis=new Drawing(List.of(new Move(new Point(2,8)),new Line(new Point(29,8))),
                Paint.STROKE,INK,2,Matrix.identity(),10,0,0,List.of(),0,c);
        assertTrue(raster.clip(c));
        assertFalse(raster.line(axis,new BasicStroke(2.25f,0,0),RED));
        assertEquals(0,image.getRGB(10,24));
    }

    @Test void repeatedRasterTilesOverwriteAllChannels(){
        var drawings=new java.util.ArrayList<Drawing>();
        for(int i=0;i<3;i++){
            byte[] data=new byte[16];
            for(int j=0;j<data.length;j+=4){
                data[j+i]=(byte)255;
                data[j+3]=(byte)(i==2?0:255);
            }
            var tile=new io.github.carstenartur.postscript.RasterImage(2,2,
                    io.github.carstenartur.postscript.RasterImage.Format.RGBA8,data,new Matrix(1,0,0,-1,i*2,2),4);
            drawings.add(Drawing.image(tile,INK,null));
        }
        var result=new Java2DRenderer(1,12).render(new Page(drawings),new Viewport(0,0,6,2));
        assertEquals(RED,result.getRGB(0,0));
        assertEquals(0xff00ff00,result.getRGB(2,0));
        assertEquals(0,result.getRGB(4,0));
    }

    @Test void activeEdgesPreserveHolesAndHorizontalTies(){
        var p=path(1,1,31,1,31,31,1,31);
        p.append(path(4,4,4,28,28,28,28,4),false);
        p.append(path(8,8,24,8,24,24,8,24),false);
        assertTrue(raster.fill(p,BLUE));
        for(int y=0;y<32;y++)for(int x=0;x<32;x++)
            assertEquals(p.contains(x+.5,31.5-y)?BLUE:0,image.getRGB(x,y));
        assertTrue(raster.fill(path(0,0,32,0,32,32,0,32),RED));
        assertEquals(RED,image.getRGB(16,16));
    }
}
