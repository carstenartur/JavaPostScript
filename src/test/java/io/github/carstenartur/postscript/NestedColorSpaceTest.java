package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Synthetic color spaces from Adobe PLRM 3rd ed., §§4.8, 7.2 and 8.2. */
class NestedColorSpaceTest {
    private static final String CRD="<< /ColorRenderingType 1 /WhitePoint [1 1 1] /TransformPQR [{5 1 roll pop pop pop pop} dup dup] >> setcolorrendering ";
    private static final String CIE="[/CIEBasedA << /WhitePoint [1 1 1] /RangeA [-2 2] /DecodeA {2 add 4 div} >>]";
    private static final String IMAGE="<< /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 1 /Decode [0 1] "+
            "/ImageMatrix [2 0 0 -1 0 1] /DataSource <40> >> image";
    private static final String RECT=" 0 0 4 4 rectfill ";
    private static final String SEPARATION="[/Separation /Ink /DeviceGray {1 exch sub}]";
    private static final String DUO="[/DeviceN [/Hot /Cool] /DeviceRGB {0}]";
    private final Interpreter compat=new Interpreter(150_000);
    private final Interpreter two=compat.withLanguageLevel(LanguageLevel.LEVEL_2);
    private final Interpreter three=compat.withLanguageLevel(LanguageLevel.LEVEL_3);

    private static void both(Interpreter vm,String source,Object... expected){
        assertEquals(List.of(expected),vm.executeStreaming(source));
        assertEquals(List.of(expected),vm.executeObjects(source));
    }
    private static void fails(Interpreter vm,String error,String source){
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(source));
        assertTrue(failure.getMessage().startsWith(error),failure::getMessage);
    }
    @Test void copyingThePreviewDefaultKeepsCieConversion(){
        String setup="currentcolorrendering 8 dict copy dup /MatrixPQR [1 0 0 0 1 0 0 0 1] put setcolorrendering ";
        String mark=CIE+" setcolorspace .2 setcolor "+RECT;
        assertEquals(compat.render(mark).drawings().getFirst().color(),
                compat.render(setup+mark).drawings().getFirst().color());
        both(three,"currentcolorrendering /WhitePoint known",true);
    }
    @Test void indexedDeviceNRetainsNativeInkAndExposesOnlyIndex(){
        String space="[/Indexed "+DUO+" 1 <FF0000FF>] setcolorspace ";
        both(three,space+"gsave .75 setcolor currentcolor currentrgbcolor grestore currentcolor",1d,0d,1d,0d,0d);
        var page=three.render(space+"1 setcolor "+RECT+IMAGE);
        var mark=page.drawings().getFirst();
        assertEquals(new GraphicsModel.Color(0,1,0),mark.color());
        assertEquals(List.of("Hot","Cool"),mark.ink().spot().names());
        assertEquals(List.of(0d,1d),mark.ink().spot().tints());
        var raster=page.drawings().getLast().raster();
        assertEquals(0xff0000,raster.rgb(0,0));
        assertEquals(0x00ff00,raster.rgb(1,0));
        String pdf=new String(new PdfRenderer().render(page,new Viewport(0,0,10,10)),StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/DeviceN [/Hot /Cool"));
    }
    @Test void separationBasesRequireLevelThree(){
        String space="[/Indexed "+SEPARATION+" 1 <00FF>] setcolorspace ";
        fails(two,"undefined",space);
        fails(two,"undefined","[/Indexed "+DUO+" 0 <0000>] setcolorspace");
        for(var vm:List.of(compat,three)){
            both(vm,space+"currentgray 3 setcolor currentgray currentcolor",1d,0d,1d);
            var mark=vm.render(space+"1 setcolor "+RECT).drawings().getFirst();
            assertTrue(mark.ink().spot().separation());
            assertEquals(List.of("Ink"),mark.ink().spot().names());
        }
    }
    @Test void cieValuesStaySignedUntilTheBaseDecodesThem(){
        for(String space:List.of("[/Indexed "+CIE+" 1 {4 mul 2 sub}]",
                "[/Separation /Tone "+CIE+" {4 mul 2 sub}]",
                "[/Indexed [/Separation /Tone "+CIE+" {4 mul 2 sub}] 1 <00FF>]")){
            var page=three.render(CRD+space+" setcolorspace 0 setcolor "+RECT+"1 setcolor "+RECT+IMAGE);
            assertEquals(new GraphicsModel.Color(0,0,0),page.drawings().get(0).color());
            assertEquals(new GraphicsModel.Color(1,1,1),page.drawings().get(1).color());
            var raster=page.drawings().getLast().raster();
            assertEquals(0,raster.rgb(0,0));
            assertEquals(0xffffff,raster.rgb(1,0));
            // A one-output tint function cannot serve as a PDF DeviceRGB transform.
            assertNull(page.drawings().getFirst().ink());
        }
        both(two,CRD+"[/Indexed "+CIE+" 1 {4 mul 2 sub}] setcolorspace 1 setcolor currentcolor",1d);
    }
    @Test void currentColorClipsBeforeDecodeAndDeviceQueriesUseLogicalSpace(){
        String cs="[/CIEBasedABC << /WhitePoint [1 1 1] /RangeABC [10 20 -4 -1 -10 8] >>] setcolorspace ";
        both(two,cs+"currentcolor 33 .1 -11 setcolor currentcolor",10d,-1d,0d,20d,-1d,-10d);
        both(three,CRD+CIE+" setcolorspace 8 setcolor currentcolor currentgray currentrgbcolor currenthsbcolor currentcmykcolor",
                2d,0d,0d,0d,0d,0d,0d,0d,0d,0d,0d,0d);
        both(compat,CRD+CIE+" setcolorspace 2 setcolor currentrgbcolor",1d,1d,1d);
    }
    @Test void changingRenderingRemapsExistingColorsAndSkipsAdaptationForMatchingPoints(){
        String updated="<< /ColorRenderingType 1 /WhitePoint [1 1 1] /MatrixPQR [0 0 0 0 0 0 0 0 0] "+
                "/TransformPQR [{0 div} {0 div} {0 div}] /EncodeABC [{dup mul} {} {}] >> setcolorrendering ";
        String selection=CRD+"[/Indexed "+CIE+" 1 {1 sub}] setcolorspace 1 setcolor ";
        var page=three.render(selection+RECT+"gsave "+updated+RECT+"grestore "+RECT);
        assertEquals(new GraphicsModel.Color(.5,.5,.5),page.drawings().get(0).color());
        assertEquals(new GraphicsModel.Color(.25,.5,.5),page.drawings().get(1).color());
        assertEquals(new GraphicsModel.Color(.5,.5,.5),page.drawings().get(2).color());
        both(three,selection+updated+"currentcolor",1d);
        fails(three,"undefinedresult",selection+updated.replace("/MatrixPQR","/BlackPoint [.1 0 0] /MatrixPQR"));
    }
    @Test void invalidRenderingCannotReplaceThePreviouslySelectedDictionary(){
        String failed="<< /ColorRenderingType 1 /WhitePoint [1 1 1] /TransformPQR [{5 1 roll pop pop pop pop} dup dup] /EncodeABC [{0 div} {} {}] >> setcolorrendering ";
        both(three,CRD+CIE+" setcolorspace 1 setcolor /old currentcolorrendering def { "+failed+
                "} stopped {clear old currentcolorrendering eq currentcolor} if",true,1d);
        fails(three,"rangecheck","<< /ColorRenderingType 1 /WhitePoint [1 2 3] >> setcolorrendering");
        fails(two,"rangecheck","<< /ColorRenderingType 1 /BlackPoint [-1 0 0] >> setcolorrendering");
        fails(three,"rangecheck","[/CIEBasedA << /WhitePoint [1 1 1] /BlackPoint [0 -.1 0] >>] setcolorspace");
    }
    @Test void registrationAndNoInkIgnoreTheSuppliedTransform(){
        String all="[/Separation (All) /DeviceGray {1 0 div}] setcolorspace .25 setcolor ";
        var mark=three.render(all+RECT).drawings().getFirst();
        assertEquals(new GraphicsModel.Color(.75,.75,.75),mark.color());
        assertEquals(List.of("All"),mark.ink().spot().names());
        both(three,all+"currentcolor currentgray currentrgbcolor",.25,0d,0d,0d,0d);
        var blank=three.render("[/Indexed [/Separation /None null null] 1 <FF00>] setcolorspace "+
                "1 setcolor "+RECT+IMAGE+" 0 setgray "+RECT);
        assertEquals(1,blank.drawings().size());
    }
    @Test void deviceGrayWeightsTheUnclippedCmyComponents(){
        for(var vm:List.of(two,three)){
            assertEquals(.2,vm.execute("1 0 0 .5 setcmykcolor currentgray").getFirst(),1e-12);
            assertEquals(0d,vm.execute("0 1 0 .5 setcmykcolor currentgray").getFirst());
            both(vm,"1 0 0 .5 setcmykcolor currentrgbcolor",0d,.5,.5);
        }
    }
    @Test void invalidNestingCannotRecurseOrBypassReadAccess(){
        fails(three,"rangecheck","/s [/Indexed null 0 <00>] def s 1 s put s setcolorspace");
        fails(three,"rangecheck","[/Separation /Ink "+SEPARATION+" {}] setcolorspace");
        fails(three,"rangecheck","[/Indexed [/Pattern /DeviceRGB] 0 <00>] setcolorspace");
        fails(three,"rangecheck","[/Indexed "+DUO+" 1 <000000>] setcolorspace");
        fails(two,"rangecheck","[/Indexed /DeviceGray 0 <0001>] setcolorspace");
        both(compat,"[/Indexed /DeviceGray 0 <0001>] setcolorspace currentcolor",0d);
        fails(three,"invalidaccess","[/Indexed [/DeviceGray] noaccess 0 <00>] setcolorspace");
        fails(three,"invalidaccess","[/DeviceN [/Ink] noaccess /DeviceGray {}] setcolorspace");
        for(String name:List.of("/All","(None)"))
            fails(three,"rangecheck","[/DeviceN ["+name+"] /DeviceGray {}] setcolorspace");
    }
}
