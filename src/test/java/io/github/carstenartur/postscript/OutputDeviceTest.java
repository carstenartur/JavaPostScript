package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.InkPlateRenderer;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic output and (un)available device controls, PLRM §§6.1–6.4 and 7.3–7.5. */
class OutputDeviceTest {
    private static Interpreter interpreter(int level){
        return new Interpreter(200_000).withLanguageLevel(LanguageLevel.of(level));
    }

    private static List<Integer> job(int level,String source){
        var marks=new ArrayList<Integer>();
        var input=new ByteArrayInputStream(source.getBytes(StandardCharsets.US_ASCII));
        interpreter(level).renderJobStreaming(input,page->marks.add(page.drawings().size()));
        return marks;
    }

    @Test void completeJobsDeliverOnlyTransmittedPages(){
        String mark="0 0 moveto 1 1 lineto stroke ";
        for(int level=1;level<=3;level++){
            assertEquals(List.of(),job(level,""));
            assertEquals(List.of(),job(level,mark));
            assertEquals(List.of(1),job(level,mark+"showpage "+mark));
            assertEquals(1,interpreter(level).renderPagesStreaming(mark).size());
        }
    }

    @Test void completeJobsDeactivateOnceAndCanFlushAnIncompleteSheet(){
        String device="""
                << /NumCopies 2 /EndPage {
                    2 eq exch 1 eq and { 0 0 1 1 rectfill true } { false } ifelse
                } >> setpagedevice
                """;
        for(int level:List.of(2,3)){
            String partial=device+"2 2 2 2 rectfill showpage 5 5 1 1 rectfill ";
            assertEquals(List.of(3,3),job(level,partial));
            assertEquals(List.of(),job(level,partial+"nulldevice"));
            assertEquals(List.of(),job(level,partial+"quit"));
            assertThrows(IllegalArgumentException.class,()->job(level,"<< /EndPage {pop pop 0} >> setpagedevice"));
        }
    }

    @Test void deviceInventoryStaysFixedAndIsIsolatedBetweenJobs(){
        var raster=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,null,
                new PortablePathResolver(),Interpreter.MaskSampling.HONOR_HINT,
                new Interpreter.RasterDevice(0,0,600./72,200,200)).withLanguageLevel(LanguageLevel.LEVEL_3);
        String code="""
                /device currentpagedevice /OutputDevice get def
                /caps device /OutputDevice findresource def
                caps gcheck caps /PageSize get dup gcheck exch 0 get 2 get
                << /PageSize [100 200] /OutputDevice device >> setpagedevice
                caps device /OutputDevice findresource eq
                caps /HWResolution get 0 get aload pop
                currentpagedevice /PageSize get aload pop
                """;
        assertEquals(List.of(true,true,20000d,true,600d,600d,100d,200d),raster.executeObjects(code));
        assertEquals(List.of(true,true,20000d,true,72d,72d,100d,200d),interpreter(3).executeStreaming(code));
    }

    @Test void copyPageKeepsGraphicsStateButLevelThreeStartsWithFreshMarks(){
        String code="""
                7 setlinewidth 1 1 moveto 3 1 lineto stroke
                2 2 moveto copypage 3 3 lineto stroke showpage
                4 4 moveto 5 5 lineto stroke erasepage showpage
                """;
        for(int level=1;level<=3;level++){
            var vm=interpreter(level);
            var result=vm.renderPages(code);
            var streamed=new ArrayList<GraphicsModel.Page>();
            vm.renderPagesStreaming(code,streamed::add);
            assertEquals(result,streamed);
            assertEquals(List.of(1,level==3?1:2,0),result.stream().map(p->p.drawings().size()).toList());
            assertEquals(7d,result.get(1).drawings().getLast().lineWidth());
        }
    }

    @Test void transferSamplesStraddleHalfAStepWithoutChangingLogicalColor(){
        for(int level=1;level<=3;level++){
            var vm=interpreter(level);
            String input="{dup mul} settransfer .001953125 setgray ";
            String mark="0 0 moveto 2 0 lineto 2 2 lineto closepath fill";
            assertEquals(List.of(1d/512),vm.execute(input+"currentgray"));
            var rendered=vm.renderStreaming(input+mark);
            assertEquals(.5/65536,rendered.drawings().getFirst().color().red(),1e-14);
        }
    }

    private static int pixel(GraphicsModel.Page page,String name,int x){
        return new InkPlateRenderer(name,1,100).render(page,new Viewport(0,0,4,2)).getRGB(x,0)&255;
    }

    @Test void namedPlateOverridesRunInAdditiveSpaceOnVectorsAndCmykImages(){
        String setup="""
                << /HalftoneType 5
                   /Default << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> /TransferFunction {pop 0} >>
                   /Cyan << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> /TransferFunction {1 exch sub} >>
                   /Magenta << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> >>
                >> sethalftone
                """;
        for(int level:List.of(2,3)){
            var vm=interpreter(level);
            var vectors=vm.renderStreaming(setup+"""
                    .25 .25 .25 .25 setcmykcolor 0 0 2 2 rectfill
                    .75 .75 .75 .75 setcmykcolor 2 0 2 2 rectfill
                    """);
            var image=vm.renderStreaming(setup+"""
                    4 2 scale 2 1 8 [2 0 0 -1 0 1] <40404040c0c0c0c0> false 4 colorimage
                    """);
            for(var page:List.of(vectors,image)){
                assertEquals(0,pixel(page,"Cyan",0));
                assertEquals(255,pixel(page,"Cyan",3));
                assertEquals(255,pixel(page,"Magenta",0));
                assertEquals(0,pixel(page,"Magenta",3));
                assertEquals(0,pixel(page,"Black",0));
                assertEquals(0,pixel(page,"Black",3));
            }
            var changed=vm.renderStreaming(setup+"""
                    .25 .25 0 0 setcmykcolor gsave {1 exch sub} settransfer 0 0 2 2 rectfill
                    grestore 2 0 2 2 rectfill
                    """);
            assertEquals(0,pixel(changed,"Magenta",0));
            assertEquals(255,pixel(changed,"Magenta",3));
            assertEquals(0,pixel(changed,"Cyan",3));
        }
    }

    @Test void componentThresholdsAndDeviceNTintsStayIndependent(){
        for(int level:List.of(2,3)){
            var page=interpreter(level).render("""
                    << /HalftoneType 4
                       /RedWidth 1 /RedHeight 1 /RedThresholds <FF>
                       /GreenWidth 1 /GreenHeight 1 /GreenThresholds <00>
                       /BlueWidth 1 /BlueHeight 1 /BlueThresholds <FF>
                       /GrayWidth 1 /GrayHeight 1 /GrayThresholds <00>
                    >> sethalftone .5 .5 .5 .5 setcmykcolor 0 0 4 2 rectfill
                    """);
            assertEquals(0,pixel(page,"Cyan",0));
            assertEquals(255,pixel(page,"Magenta",0));
            assertEquals(0,pixel(page,"Yellow",0));
            assertEquals(255,pixel(page,"Black",0));
        }
        var page=interpreter(3).renderStreaming("""
                << /HalftoneType 5
                   /Default << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> >>
                   /Silver << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> /TransferFunction {1 exch sub} >>
                   /Gold << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> /TransferFunction {} >>
                >> sethalftone
                [/DeviceN [/Silver /Gold] /DeviceGray {add .5 mul}] setcolorspace
                .25 .25 setcolor 0 0 4 2 rectfill
                """);
        assertEquals(0,pixel(page,"Silver",0));
        assertEquals(255,pixel(page,"Gold",0));
    }

    @Test void namedSpotPlateUsesItsOwnCurveAndLeavesTheColorQueryAlone(){
        String setup="""
                << /HalftoneType 5
                   /Default << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> >>
                   /Silver << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> /TransferFunction {1 exch sub} >>
                >> sethalftone
                [/Separation /Silver /DeviceGray {1 exch sub}] setcolorspace .25 setcolor
                """;
        for(int level:List.of(2,3)){
            var vm=interpreter(level);
            assertEquals(List.of(.25),vm.execute(setup+"currentcolor"));
            var page=vm.render(setup+"0 0 2 2 rectfill .75 setcolor 2 0 2 2 rectfill");
            assertEquals(0,pixel(page,"Silver",0));
            assertEquals(255,pixel(page,"Silver",3));
        }
    }

    @Test void fileHalftonesTileBothRectanglesAndPreserveSixteenBitComparisons(){
        var vm=interpreter(3);
        String mark=".5 0 0 0 setcmykcolor 0 0 4 2 rectfill ";
        var page=vm.renderStreaming("""
                << /HalftoneType 16 /Width 4 /Height 1
                   /Thresholds <000080808081FFFF> 0 () /SubFileDecode filter >> sethalftone
                """+mark);
        var cell=page.drawings().getFirst().threshold();
        assertEquals(List.of(0,128,129,255),cell.values().chars().boxed().toList());
        var plate=new InkPlateRenderer("Cyan",1,100).render(page,new Viewport(0,0,4,2));
        for(int x=0;x<4;x++)assertEquals(x<2?255:0,plate.getRGB(x,0)&255);
        var dual=vm.renderStreaming("""
                << /HalftoneType 16 /Width 2 /Height 1 /Width2 1 /Height2 2
                   /Thresholds <0101020203030404> 0 () /SubFileDecode filter >> sethalftone
                """+mark);
        var tile=dual.drawings().getFirst().threshold();
        assertEquals(4,tile.width());
        assertEquals(4,tile.height());
        assertEquals(List.of(1,2,3,4),List.of((int)tile.values().charAt(0),(int)tile.values().charAt(1),
                (int)tile.values().charAt(4),(int)tile.values().charAt(8)));
        for(int y=0;y<4;y++)for(int x=0;x<4;x++){
            char current=tile.values().charAt(4*y+x);
            assertEquals(current,tile.values().charAt(4*((y+2)%4)+(x+2)%4));
            assertEquals(current,tile.values().charAt(4*((y+1)%4)+(x+1)%4));
        }
    }

    @Test void preciseScreensRepresentFractionalFrequenciesAtDeviceResolution(){
        for(int level:List.of(2,3)){
            var vm=new Interpreter(400000,new PortableTrueType(),100000,1000,1000,null,null,null,
                    new PortablePathResolver(),Interpreter.MaskSampling.HONOR_HINT,
                    new Interpreter.RasterDevice(0,0,600./72,200,200)).withLanguageLevel(LanguageLevel.of(level));
            // Four cells along x and three along y per 32 device pixels.
            String setup="""
                    /h << /HalftoneType 1 /Frequency 93.75 /Angle 36.86989765
                    /SpotFunction {pop} /AccurateScreens true /ActualAngle 0 /ActualFrequency 0 >> def
                    h sethalftone
                    """;
            assertEquals(List.of(93.75),vm.execute(setup+"h /ActualFrequency get"));
            var marks=vm.renderStreaming(setup+"0 0 2 2 rectfill 2 0 2 2 rectfill").drawings();
            var tile=marks.getFirst().threshold();
            assertSame(tile,marks.getLast().threshold());
            assertEquals(32,tile.width());
            assertEquals(32,tile.height());
            for(int y=0;y<32;y++)for(int x=0;x<32;x++){
                int phase=((2*x+1)*4+(2*y+1)*3)%64;
                assertEquals(phase>=32,tile.values().charAt(y*32+x)>128);
            }
        }
    }

    @Test void procedureScreensRotateTheWhiteningOrderAtEveryLevel(){
        String mark=" {pop} setscreen 0 0 moveto 1 2 lineto 2 0 lineto closepath fill";
        for(int level=1;level<=3;level++){
            for(int angle:List.of(0,90,180,270)){
                var page=interpreter(level).renderStreaming("36 "+angle+mark);
                var cell=page.drawings().getFirst().threshold();
                assertEquals(2,cell.width());
                assertEquals(2,cell.height());
                for(int y=0;y<2;y++)for(int x=0;x<2;x++){
                    boolean ink=switch(angle){
                        case 0 -> x==1;
                        case 90 -> y==1;
                        case 180 -> x==0;
                        default -> y==0;
                    };
                    assertEquals(ink,cell.values().charAt(y*2+x)>128);
                }
            }
        }
    }

    @Test void obliqueScreenKeepsOnePhaseAcrossTranslatedMarksAndMixedPlates(){
        String program="""
                << /HalftoneType 5
                   /Default << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <00> >>
                   /Cyan << /HalftoneType 1 /Frequency 36 /Angle 45 /SpotFunction {pop} >>
                >> sethalftone
                .5 .5 0 0 setcmykcolor 0 0 3 4 rectfill 3 0 translate 0 0 3 4 rectfill
                """;
        for(int level:List.of(2,3)){
            var page=interpreter(level).render(program);
            var view=new Viewport(0,0,6,4);
            var cyan=new InkPlateRenderer("Cyan",1,100).render(page,view);
            var magenta=new InkPlateRenderer("Magenta",1,100).render(page,view);
            for(int y=0;y<4;y++)for(int x=0;x<6;x++){
                assertEquals((x+y)%2==0?0:255,cyan.getRGB(x,y)&255);
                assertEquals(255,magenta.getRGB(x,y)&255);
            }
        }
    }

    @Test void fourProcedureScreensAndTypeTwoUseTheSamePlateOrder(){
        String program="36 0 {pop} 36 90 {pop} 36 180 {pop} 36 270 {pop} setcolorscreen ";
        for(int level:List.of(2,3))for(String roundtrip:List.of("","currenthalftone sethalftone ")){
            var page=interpreter(level).render(program+roundtrip+".5 .5 .5 .5 setcmykcolor 0 0 2 2 rectfill");
            var view=new Viewport(0,0,2,2);
            for(String name:List.of("Cyan","Magenta","Yellow","Black")){
                var plate=new InkPlateRenderer(name,1,100).render(page,view);
                for(int y=0;y<2;y++)for(int x=0;x<2;x++){
                    boolean ink=switch(name){
                        case "Cyan" -> x==1;
                        case "Magenta" -> y==1;
                        case "Yellow" -> x==0;
                        default -> y==0;
                    };
                    assertEquals(ink?0:255,plate.getRGB(x,y)&255);
                }
            }
        }
    }

    @Test void deviceThresholdPhaseRepeatsAcrossIndependentlyPositionedMarks(){
        var plate=new InkPlateRenderer("Cyan",1,100);
        for(int level:List.of(2,3)){
            var page=interpreter(level).render("""
                    << /HalftoneType 3 /Width 2 /Height 2 /Thresholds <c04040c0> >> sethalftone
                    .5 0 0 0 setcmykcolor 0 0 3 4 rectfill
                    3 0 translate 0 0 3 4 rectfill
                    """);
            var image=plate.render(page,new Viewport(0,0,6,4));
            for(int y=0;y<4;y++)for(int x=0;x<6;x++)
                assertEquals((x+y)%2==0?0:255,image.getRGB(x,y)&255);
        }
    }

    @Test void halfPixelBoundariesDistinguishCoverageFromImageSampling(){
        String rectangle="2.5 2.5 moveto 7.5 2.5 lineto 7.5 7.5 lineto 2.5 7.5 lineto closepath ";
        String sample="1 1 8 [1 0 0 -1 0 1] {<00>} image";
        var view=new Viewport(0,0,10,10);
        for(int level=1;level<=3;level++)for(var conversion:Java2DRenderer.ScanConversion.values()){
            var vm=interpreter(level);
            var renderer=new Java2DRenderer(1,400,Java2DRenderer.StrokeCoverage.PREVIEW,conversion);
            var fill=renderer.render(vm.renderStreaming(rectangle+"fill"),view);
            var direct=renderer.render(vm.renderStreaming("2.5 2.5 translate 5 5 scale "+sample),view);
            var clipped=renderer.render(vm.renderStreaming(rectangle+"clip newpath 10 10 scale "+sample),view);
            String off=level==1?"":"false setstrokeadjust ";
            var stroke=renderer.render(vm.renderStreaming(off+"1 setlinewidth 2.5 5 moveto 7.5 5 lineto stroke"),view);
            for(int y=0;y<10;y++)for(int x=0;x<10;x++){
                boolean intersects=x>=2&&x<=7&&y>=2&&y<=7;
                boolean centreInside=x>=2&&x<7&&y>=2&&y<7;
                assertEquals(intersects,(fill.getRGB(x,y)>>>24)>0);
                assertEquals(centreInside?0xff000000:0,direct.getRGB(x,y));
                assertEquals(intersects?0xff000000:0,clipped.getRGB(x,y));
                assertEquals(intersects&&(y==4||y==5),(stroke.getRGB(x,y)>>>24)>0);
            }
        }
    }

    @Test void fractionalClipContainsTheImageAndStrokeForBothRasterPaths(){
        String program="""
                2.5 2.5 moveto 7.5 2.5 lineto 7.5 7.5 lineto 2.5 7.5 lineto closepath clip newpath
                gsave 10 10 scale 1 1 8 [1 0 0 -1 0 1] {<00>} image grestore
                1 setgray 1 setlinewidth 0 5.5 moveto 10 5.5 lineto stroke
                """;
        for(int level=1;level<=3;level++)for(var conversion:Java2DRenderer.ScanConversion.values()){
            var renderer=new Java2DRenderer(1,400,Java2DRenderer.StrokeCoverage.PREVIEW,conversion);
            for(String prefix:level==1?List.of(""):List.of("true setstrokeadjust ","false setstrokeadjust ")){
                var page=interpreter(level).renderStreaming(prefix+program);
                var image=renderer.render(page,new Viewport(0,0,10,10));
                assertEquals(0,image.getRGB(1,4)>>>24);
                assertEquals(0,image.getRGB(8,4)>>>24);
                assertEquals(0xff000000,image.getRGB(5,6));
                assertTrue((image.getRGB(5,4)&255)>0);
            }
        }
    }
}
