package io.github.carstenartur.postscript;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LanguageLevelTest {
    private final Interpreter compat=new Interpreter(250_000);
    private final Interpreter one=compat.withLanguageLevel(LanguageLevel.LEVEL_1);
    private final Interpreter two=compat.withLanguageLevel(LanguageLevel.LEVEL_2);
    private final Interpreter three=compat.withLanguageLevel(LanguageLevel.LEVEL_3);

    private static void both(Interpreter vm,String ps,Object... expected){
        assertEquals(List.of(expected),vm.executeObjects(ps),ps);
        assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
    }

    @Test void systemAndDictionaryVisibilityMatchesTheInventory() throws Exception {
        for(var vm:List.of(one,two,three)){
            int level=vm.languageLevel().number();
            var job=new StringBuilder(level==1?"":"0 1 defineuserobject ");
            var expected=new ArrayList<Boolean>();
            var names=new ArrayList<String>();
            for(var row:Files.readAllLines(Path.of("docs/language-levels.tsv")).stream().skip(1).toList()){
                var f=row.split("\\t");
                if(f[2].startsWith("ProcSet."))continue;
                names.add(f[0]);
                expected.add(!f[1].equals("-")&&Integer.parseInt(f[1])<=level);
                job.append("(").append(f[0]).append(") cvn where {pop true} {false} ifelse ");
            }
            for(var result:List.of(vm.executeObjects(job.toString()),vm.executeStreaming(job.toString()))){
                assertEquals(expected.size(),result.size());
                for(int n=0;n<expected.size();n++)assertEquals(expected.get(n),result.get(n),level+" "+names.get(n));
            }
        }
        both(one,"countdictstack 1 dict begin /a 4 def a cleardictstack countdictstack",2d,4d,2d);
        both(two,"languagelevel countdictstack",2d,3d);
        both(three,"languagelevel countdictstack",3d,3d);
        both(compat,"languagelevel /internaldict where {pop true} {false} ifelse",3d,true);
    }

    @Test void missingNamesDoNotBypassLookupAndCanBeSuppliedByTheJob(){
        for(var vm:List.of(one,two)){
            both(vm,"{clipsave} stopped $error /errorname get /undefined eq /clipsave {23} def clipsave",true,true,23d);
            both(vm,"/p {shfill} bind def /shfill {7} def p",7d);
        }
        both(three,"clipsave cliprestore 7",7d);
        assertThrows(IllegalArgumentException.class,()->one.executeObjects(three.compile("clipsave")));
        assertThrows(IllegalArgumentException.class,()->LanguageLevel.of(0));
        assertThrows(IllegalArgumentException.class,()->LanguageLevel.of(4));
    }

    @Test void levelOneTokenStringsShareBytesAndDoNotInterpretEscapes(){
        String ps="/s <28415C6E4229> def s token pop exch pop dup length exch 0 90 put s 1 get";
        both(one,ps,4d,90d);
        both(two,ps,3d,65d);
        both(three,ps,3d,65d);
        both(one,"<28415C6E4229> cvx exec dup xcheck exch length",false,4d);
        both(one,"(A\\nB) length",3d);
        both(one,"/a 42 def //a /a eq exch () cvn eq",true,true);
        both(two,"/a 42 def //a",42d);
        for(String source:List.of("<< /a 1 >>","<~z~>","{ << >> }")){
            assertThrows(IllegalArgumentException.class,()->one.executeObjects(source));
            assertThrows(IllegalArgumentException.class,()->one.executeStreaming(source));
        }
        both(one,"{(<~z~>) token} stopped {clear $error /errorname get /syntaxerror eq} if",true);
        both(two,"<< /a <~z~> >> /a get length",4d);
    }

    @Test void dictionaryLimitsAndCopyFollowTheSelectedLevel(){
        String copy="1 dict dup /a 1 put readonly 2 dict copy wcheck";
        both(one,copy,false);
        both(two,copy,true);
        both(three,copy,true);
        both(one,"/d 1 dict def d /a 1 put d /a 2 put {d /b 3 put} stopped "
                +"{clear $error /errorname get /dictfull eq} if d /a get d length",true,2d,1d);
        both(two,"1 dict dup /a 1 put dup /b 2 put length",2d);
    }

    @Test void resourcesAndFilterConstructionExposeTheSameCapabilities(){
        both(two,"/FlateDecode /Filter resourcestatus /CIDInit /ProcSet resourcestatus "
                +"3 /ImageType resourcestatus /DeviceN /ColorSpaceFamily resourcestatus",false,false,false,false);
        both(two,"{() /FlateDecode filter} stopped {clear $error /errorname get /undefined eq} if",true);
        both(two,"{/CIDInit /ProcSet findresource} stopped {clear $error /errorname get /undefinedresource eq} if",true);
        both(three,"/FlateDecode /Filter resourcestatus /CIDInit /ProcSet findresource /begincmap known",0d,0d,true,true);
    }

    @Test void lzwPackingAndPngPredictionRequireLevelThree(){
        for(String ps:List.of("() << /UnitLength 4 >> /LZWDecode","() << /LowBitFirst true >> /LZWDecode",
                "() << /Predictor 15 >> /LZWDecode","32 string << /Predictor 10 >> /LZWEncode"))
            both(two,"{"+ps+" filter} stopped {clear $error /errorname get /rangecheck eq} if",true);
        both(three,"<18a2789a> << /UnitLength 3 /LowBitFirst true >> /LZWDecode filter 8 string readstring pop <01020102070707> eq",true);
    }

    @Test void copyPageUsesTheLevelPolicyUnlessExplicitlyOverridden(){
        String ps="0 0 moveto 1 1 lineto stroke copypage showpage";
        for(var vm:List.of(one,two,compat,three.withCopyPageMode(Interpreter.CopyPageMode.RETAIN_LEVEL_1_2)))
            assertEquals(1,vm.renderPages(ps).getLast().drawings().size());
        assertTrue(three.renderPagesStreaming(ps).getLast().drawings().isEmpty());
    }
}
