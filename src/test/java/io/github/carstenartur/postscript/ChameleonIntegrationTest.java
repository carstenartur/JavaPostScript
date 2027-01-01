package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.ChameleonFont.Descriptor;
import io.github.carstenartur.postscript.ChameleonFont.Master;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static io.github.carstenartur.postscript.ChameleonFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM §§5.8.1, 5.9.3 and StartData. Only the tests use this synthetic encoding. */
class ChameleonIntegrationTest {
    private static final String BEGIN="/FontSetInit /ProcSet findresource begin ";
    private static final String MASTER=BEGIN+"/Shapes 4 StartData\n M\1\364";
    private static final String FACES=BEGIN+"/Faces 4 /Shapes StartData\n\nD\0\377";
    private static final String LOAD=MASTER+FACES;
    private static final String SELECT="/Prism-Regular 10 selectfont ";
    private static final class TestReader implements ChameleonDecoder {
        @Override public Master readMaster(byte[] data,Runnable tick){
            tick.run();
            // The test master stores the base advance as two big-endian bytes.
            if(data.length==4&&data[0]==' '&&data[1]=='M')
                return master(256*Byte.toUnsignedInt(data[2])+Byte.toUnsignedInt(data[3]));
            if("next".equals(new String(data,StandardCharsets.ISO_8859_1)))
                return new Master("Other",2,master().shapes());
            throw new IllegalArgumentException("invalidfont: unknown test master");
        }
        @Override public List<Descriptor> readDescriptors(Master active,byte[] data,Runnable tick){
            tick.run();
            // The other block supplies the two independent design weights.
            if(data.length==4&&data[0]=='\n'&&data[1]=='D')
                return List.of(regular(Byte.toUnsignedInt(data[2])/255d),bold(Byte.toUnsignedInt(data[3])/255d));
            return switch(new String(data,StandardCharsets.ISO_8859_1)){
                case "dupe" -> List.of(regular(),regular());
                case "many" -> java.util.Collections.nCopies(257,regular());
                case "none" -> List.of();
                case "fail" -> List.of(regular(),new Descriptor("Other","Second",List.of(0d,0d),
                        bold().glyphs(),bold().encoding(),bold().widths()));
                default -> throw new IllegalArgumentException("invalidfont: unknown test descriptor");
            };
        }
    }

    private final Interpreter vm=new Interpreter(100_000).withChameleonDecoder(new TestReader())
            .withLanguageLevel(LanguageLevel.LEVEL_3);

    @Test void capabilityFollowsTheConfiguredReaderAndLanguageLevel(){
        String query="14 /FontType resourcestatus";
        assertEquals(List.of(false),new Interpreter(100_000).executeObjects(query));
        assertEquals(List.of(false),vm.withLanguageLevel(LanguageLevel.LEVEL_2).executeObjects(query));
        assertEquals(List.of(0d,0d,true,14d,14d),vm.withCopyPageMode(Interpreter.CopyPageMode.RETAIN_LEVEL_1_2)
                .executeObjects(query+" 14 /FontType findresource (*) { dup 14 ne {pop} if } 1 string /FontType resourceforall"));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(100_000).executeStreaming(LOAD));
    }

    @Test void twoBinaryBlocksPreserveInitialWhitespaceAndLeaveTheNextToken(){
        assertEquals(List.of(77d,3d,4d,4d,true,14d,false,1d,true,true),vm.executeStreaming(LOAD+"""
                77 countdictstack
                /Shapes /FontSet findresource /GlyphData get length
                /Faces /FontSet findresource /GlyphData get length
                /Prism-Regular /Font findresource /Prism-Regular findfont eq
                /Prism-Regular findfont dup /FontType get exch dup /Private known exch /CharStrings get /A get
                (Pri*) { (Prism) anchorsearch { pop pop true } { pop false } ifelse } 32 string /Font resourceforall
                """));
    }

    @Test void twoDesignsShareAMasterAndKeepTheirOwnMetricsAndPaths(){
        String job=LOAD+SELECT;
        assertEquals(List.of(16.5d,0d,13.5d,0d,8d,2d),vm.executeStreaming(job+
                "(AB Z) stringwidth /Prism-Bold 10 selectfont (AB) stringwidth 1 2 moveto /A glyphshow currentpoint"));
        assertEquals(List.of(1d,2d,5d,9d),vm.executeStreaming(job+"1 2 moveto (A) true charpath pathbbox"));
        assertEquals(List.of(1d,2d,7d,9d),vm.executeStreaming(job+
                "/Prism-Bold 10 selectfont 1 2 moveto (A) true charpath pathbbox"));
        var source=(job+"1 2 moveto (A) show /Prism-Bold 10 selectfont (B) show").getBytes(StandardCharsets.ISO_8859_1);
        var page=vm.renderStreaming(new ByteArrayInputStream(source));
        assertEquals(2,page.drawings().size());
    }

    @Test void bothPayloadsAffectTheResult(){
        String custom=BEGIN+"/Shapes 4 StartData\n M\2\130"+BEGIN+"/Faces 4 /Shapes StartData\n\nD\63\314";
        // Master advance 600. Weights 51/255 and 204/255 add 40 and 160.
        assertEquals(List.of(640d,0d,760d,0d),vm.executeStreaming(custom+
                "/Prism-Regular 1000 selectfont (A) stringwidth /Prism-Bold 1000 selectfont (A) stringwidth"));
    }

    private int[] raster(String source){
        var page=vm.renderStreaming(new ByteArrayInputStream(source.getBytes(StandardCharsets.ISO_8859_1)));
        var image=new Java2DRenderer(600d/72,100_000).render(page,new Viewport(0,0,24,12));
        return image.getRGB(0,0,image.getWidth(),image.getHeight(),null,0,image.getWidth());
    }

    @Test void syntheticGlyphsMatchIndependentlyDrawnPathsAt600Dpi(){
        var reference=raster("""
                1 1 moveto 5 1 lineto 3 8 lineto closepath fill
                10 1 moveto 10 7 lineto 12.7 7 15.1 6 15.4 4 curveto
                15.1 2 12.7 1 10 1 curveto closepath fill
                """);
        assertTrue(java.util.Arrays.stream(reference).anyMatch(pixel->pixel!=0));
        assertArrayEquals(reference,raster(LOAD+SELECT+
                "1 1 moveto (A) show /Prism-Bold 10 selectfont 10 1 moveto /B glyphshow"));
    }

    @Test void reencodingAndMetricsRetainTheOriginalProgram(){
        assertEquals(List.of(8d,0d,5d,0d),vm.executeStreaming(LOAD+"""
                /Other /Prism-Regular findfont dup length 1 add dict copy
                dup /Encoding StandardEncoding 256 array copy dup 90 /A put put
                dup /Metrics << /A 800 >> put definefont 10 scalefont setfont
                (Z) stringwidth /Prism-Regular 10 selectfont (A) stringwidth
                """));
        fails("invalidfont",LOAD+"/Fake /Prism-Regular findfont dup length dict copy dup /FontType 2 put definefont");
    }

    @Test void charStringsReplacementUsesCodeOrNameAndRestoresDictionaryStack(){
        String modified=LOAD+"""
                /Other /Prism-Regular findfont dup length dict copy
                dup /CharStrings 2 copy get dup length dict copy
                dup /A {
                    dup type /integertype eq { 65 eq } { /A eq } ifelse
                    FontType 14 eq and currentdict currentfont eq and
                    { 800 } { 200 } ifelse 0 setcharwidth
                    0 0 moveto 100 0 lineto 100 200 lineto closepath fill
                } put readonly put definefont 10 scalefont setfont
                """;
        assertEquals(List.of(14d,0d,17d,2d,3d),vm.executeStreaming(modified+
                "(AB) stringwidth 1 2 moveto (A) show /A glyphshow currentpoint countdictstack"));
        assertEquals(List.of(1d,2d,2d,4d),vm.executeStreaming(modified+"1 2 moveto (A) true charpath pathbbox"));
    }

    @Test void copyingCharStringsPreservesOutlineProtection(){
        var provider=new FontMetricsProvider(){
            public GraphicsModel.Point advance(String name,String text){throw new AssertionError();}
            public boolean protectedOutlines(String name){return "Prism-Regular".equals(name);}
        };
        var protectedVm=new Interpreter(100_000,provider).withLanguageLevel(LanguageLevel.LEVEL_3)
                .withChameleonDecoder(new TestReader());
        assertEquals(List.of(true),protectedVm.executeStreaming(LOAD+"""
                /Other /Prism-Regular findfont dup length dict copy
                dup /CharStrings 2 copy get dup length dict copy put definefont 10 scalefont setfont
                0 0 moveto (A) false charpath
                { {} {} {} {} pathforall } stopped { clear $error /errorname get /invalidaccess eq } if
                """));
    }

    @Test void failedSecondFacePublishesNothing(){
        assertEquals(List.of(false,false,false),vm.executeStreaming(MASTER+BEGIN+
                "/Broken 4 /Shapes { StartData } stopped fail"+
                "{ clear end } if /Broken /FontSet resourcestatus "+
                "/Prism-Regular /Font resourcestatus /Second /Font resourcestatus"));
    }

    @Test void saveRestoreAndGlobalAllocationUseTheResourceDirectory(){
        assertEquals(List.of(false,false,false),vm.executeStreaming("save "+LOAD+
                "restore /Shapes /FontSet resourcestatus /Faces /FontSet resourcestatus /Prism-Bold /Font resourcestatus"));
        assertEquals(List.of(5d,0d),vm.executeStreaming("save true setglobal "+MASTER+
                "false setglobal restore "+FACES+SELECT+"(A) stringwidth"));
        fails("invalidfont",MASTER+"true setglobal "+FACES);
        fails("invalidfont",FACES);
        fails("invalidfont",MASTER+"/Shapes /FontSet undefineresource "+FACES);
        fails("invalidfont",MASTER+BEGIN+"/Shapes 4 StartData next"+FACES);
        assertEquals(List.of(5d,0d),vm.executeStreaming(MASTER+"save "+BEGIN+
                "/Shapes 4 StartData nextrestore "+FACES+SELECT+"(A) stringwidth"));
    }

    @Test void malformedDataNeverFallsBackToAnotherReader(){
        fails("invalidfont",BEGIN+"/Bad 4 StartData ????");
        fails("invalidfont",BEGIN+"/Bad 4 StartData \1\0\4\1");
        fails("ioerror",MASTER+BEGIN+"/Bad 4 /Shapes StartData xy");
        fails("invalidfont",MASTER+BEGIN+"/Bad 4 /Shapes StartData none");
        fails("invalidfont",MASTER+BEGIN+"/Bad 4 /Shapes StartData dupe");
        fails("limitcheck",MASTER+BEGIN+"/Bad 4 /Shapes StartData many");
        fails("invalidfont",MASTER+BEGIN+"/Bad 4 /Shapes StartData fail");
    }

    private void fails(String reason,String job){
        var error=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(job));
        assertTrue(error.getMessage().startsWith(reason),error::getMessage);
    }
}
