package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic Type 4 masks from PLRM 3rd ed. §§5.11.3, 5.11.5 and 8.2. */
class BitmapFontTest {
    private static final String FONT="""
            /B << /CIDFontType 4 /FontMatrix [1 0 0 1 0 0] /FontBBox [-1 0 10 5] >>
               /CIDFont defineresource /f exch def
            """;
    private static final String BEGIN="/BitmapFontInit /ProcSet findresource begin ";
    private static final String HORIZONTAL="/C /Identity-H [/B] composefont setfont ";
    private static final String MISSING="[1 0 0 0 0 0] <> 0 f addglyph ";
    private final Interpreter vm=new Interpreter(100000);

    private void both(String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program),program);
        assertEquals(List.of(result),vm.executeStreaming(program),program);
    }

    private void failure(String command,String error){
        both(FONT+BEGIN+"{ "+command+" } stopped {clear $error /errorname get /"+error+" eq} if",true);
    }

    @Test void scopeAndWidth(){
        both("systemdict /addglyph known systemdict /removeglyphs known systemdict /removeall known "+
                "32 /FontType findresource "+FONT+BEGIN+"[3 0 0 0 1 1] <80> 5 f addglyph end "+
                HORIZONTAL+"<0005> stringwidth 0 eq exch 3 eq and",false,false,false,32d,true);
        both(FONT+BEGIN+"[3 0 0 0 1 1] <80> 5 f addglyph end "+HORIZONTAL+
                "4 5 moveto <0005> false charpath currentpoint <0005> show currentpoint",4d,5d,7d,5d);
    }

    @Test void rowPaddingOffsetsTransformsAndSnapshot(){
        String ps=FONT+"""
            /m [5 0 -1 1 8 3] def /d <80807f7f> def
            """+BEGIN+"""
            m d 1 f addglyph end m 0 99 put d 0 0 put
            /C /Identity-H [/B] composefont 2 scalefont setfont
            2 3 translate 1 0 0 setrgbcolor 10 20 moveto <0001> show
            """+BEGIN+"f removeall end ";
        for(var page:List.of(vm.render(ps),vm.renderStreaming(ps))){
            assertEquals(1,page.drawings().size());
            var d=page.drawings().getFirst();
            var mask=d.raster();
            assertEquals(1,d.color().red());
            assertEquals(9,mask.width());
            assertEquals(2,mask.height());
            assertEquals(new GraphicsModel.Matrix(2,0,0,2,10,25),mask.imageToPage());
            assertEquals(RasterImage.Format.MASK8,mask.format());
            for(int x=0;x<9;x++){
                assertEquals(x==0||x==8?255:0,mask.sample(x,0,0));
                assertEquals(x==0||x==8?0:255,mask.sample(x,1,0));
            }
        }
        both(ps+"currentpoint",20d,20d);
    }

    @Test void verticalWritingUsesSecondVectorAndDisplacedOrigin(){
        String ps=FONT+BEGIN+"[7 0 2 1 3 2 0 -9 3 4] <80> 1 f addglyph end "+
                "/C /Identity-V [/B] composefont setfont 4 12 moveto <0001> show ";
        both(ps+"currentpoint <0001> stringwidth",4d,3d,0d,-9d);
        assertEquals(new GraphicsModel.Matrix(1,0,0,1,3,9),vm.render(ps).drawings().getFirst().raster().imageToPage());
    }

    @Test void replacementAndInclusiveRemovalRespectFontIdentity(){
        String second=FONT.replace("/B ","/Second ").replace("/f exch","/g exch");
        both(FONT+second+HORIZONTAL+BEGIN+MISSING+"""
            [2 0 0 0 1 1] <80> 2 f addglyph
            [3 0 0 0 1 1] <80> 3 f addglyph
            [4 0 0 0 1 1] <80> 4 f addglyph
            [6 0 0 0 1 1] <80> 2 g addglyph
            <000200030004> stringwidth pop
            [8 0 0 0 1 1] <80> 2 f addglyph
            <000200030004> stringwidth pop
            3 4 f removeglyphs 8 12 f removeglyphs
            <000200030004> stringwidth pop
            f removeall f removeall end
            /C2 /Identity-H [/Second] composefont setfont <0002> stringwidth pop
            """,9d,15d,10d,6d);
    }

    @Test void missingGlyphUsesExplicitNotdefMappingThenCidZero(){
        both(FONT+BEGIN+MISSING+"[9 0 0 0 1 1] <80> 6 f addglyph end "+"""
            /CIDInit /ProcSet findresource begin 12 dict begin begincmap
            1 begincodespacerange <00> <ff> endcodespacerange
            1 begincidchar <0a> 5 endcidchar 1 beginnotdefchar <0a> 6 endnotdefchar
            endcmap /Local currentdict /CMap defineresource pop end end
            /C /Local [/B] composefont setfont
            <0a> stringwidth pop
            """+BEGIN+"6 6 f removeglyphs end <0a> stringwidth pop",9d,1d);
        failure(HORIZONTAL+"<0001> stringwidth","invalidfont");
    }

    @Test void cacheAccountingPersistsThroughOrdinaryEvictionsAndHonorsRestore(){
        both(FONT+"/usage {currentsystemparams /CurFontCache get} def "+BEGIN+MISSING+"""
            end usage 0 gt /s save def
            """+BEGIN+"[3 0 0 0 1 1] <80> 7 f addglyph end s restore 1 vmreclaim usage 0 gt "+
            HORIZONTAL+"<0007> stringwidth pop "+BEGIN+"f removeall usage",true,true,3d,0d);
        both("/s save def "+FONT+BEGIN+MISSING+"end s restore currentsystemparams /CurFontCache get",0d);
        both(FONT+BEGIN+MISSING+"""
            << /MaxFontCache currentsystemparams /CurFontCache get >> setsystemparams
            { [2 0 0 0 0 0] <> 1 f addglyph } stopped {clear $error /errorname get /limitcheck eq} if
            [4 0 0 0 0 0] <> 0 f addglyph end
            """+HORIZONTAL+"<0000> stringwidth pop",true,4d);
    }

    @Test void malformedGlyphsAndCacheLimits(){
        for(String invalid:List.of("[3 0 0 0 2 2] <80> 1 f addglyph","[3 0 0 0 1 1] <8080> 1 f addglyph",
                "[3 0 2 0 1 1] <> 1 f addglyph","[3 0 0 0 1 1] <80> 65536 f addglyph",
                "[3 0 0 0 1] <80> 1 f addglyph","6 5 f removeglyphs","-1 0 f removeglyphs",
                "0 65536 f removeglyphs"))failure(invalid,"rangecheck");
        failure("1 removeall","typecheck");
        failure("<< /CIDFontType 2 >> removeall","invalidfont");
        failure("f addglyph","stackunderflow");
        failure("0 setcachelimit "+MISSING,"limitcheck");
        failure("[3 0 0 0 1 1] <80> noaccess 1 f addglyph","invalidaccess");
        both(FONT+BEGIN+"[3 0 0 0 1 1] <80> 65535 f addglyph end "+HORIZONTAL+"<ffff> stringwidth",3d,0d);
    }
}
