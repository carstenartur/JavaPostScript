package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FontRegistrationTest {
    private static void both(int first,String ps,Object... expected){
        for(int level=first;level<=3;level++){
            var vm=new Interpreter(200000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(ps),ps);
            assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
        }
    }

    private static final String FACE="""
            9 dict dup begin /FontType 3 def /FontMatrix matrix def
            /Encoding StandardEncoding def /FontBBox [0 0 1 1] def
            /BuildChar { pop pop 1 0 setcharwidth } def end
            """;

    @Test void failureDoesNotPublishOrFreezeTheDraft(){
        for(String invalid:List.of("/LanguageLevel 4","/WMode 3","/FontType 3.0","/BuildChar 1",
                "/FontMatrix [1 0 0 1]","/FontBBox [1 2 false 4]","/Encoding 4")){
            both(1,"/A "+FACE+"definefont /old exch def /draft "+FACE+"def draft "+invalid+" put "+
                    "{ /A draft definefont } stopped { clear $error /errorname get /invalidfont eq } if "+
                    "draft wcheck draft /FID known /A findfont old eq",true,true,false,true);
        }
    }

    @Test void compositeKeysKeepIdentityAcrossResourceOperations(){
        both(2,"/key 1 dict def key "+FACE+"""
                definefont key /x 42 put key /Font findresource eq
                key /Font resourcestatus { pop pop true } { false } ifelse
                key undefinefont key /Font resourcestatus
                """,true,true,false);
    }

    @Test void globalRebindingRemovesTheLocalEntryUntilRestore(){
        both(2,"/A "+FACE+"definefont /old exch def save true setglobal /A "+FACE+"""
                definefont false setglobal /A findfont eq /inside exch def
                inside not { stop } if restore /A findfont old eq
                GlobalFontDirectory /A get old ne
                """,true,true);
    }

    @Test void compositeDefaultsAndUnregisteredDescendants(){
        String composite="/C << /FontType 0 /FontMatrix matrix /Encoding [0] /FDepVector [child] /FMapType ";
        both(2,"/child "+FACE+"def { "+composite+"2 >> definefont } stopped "+
                "{ clear $error /errorname get /invalidfont eq } if /A child definefont pop "+
                composite+"3 >> definefont /EscChar get "+composite+
                "8 >> definefont dup /ShiftIn get exch /ShiftOut get",true,255d,15d,14d);
    }

    @Test void bitmapCidRegistrationSuppliesTypeAndIdentifier(){
        String bitmap="<< /CIDFontType 4 /FontBBox [0 0 1 1] /FontMatrix matrix >> ";
        for(String op:List.of("definefont","/CIDFont defineresource")){
            both(3,"/B "+bitmap+op+" dup /FontType get exch dup /FID get type /fonttype eq "+
                    "exch /Alias exch definefont /Alias findfont eq",32d,true,true);
        }
    }

    @Test void globalEncodingVariantSurvivesLocalRestore(){
        both(2,"StandardEncoding gcheck ISOLatin1Encoding gcheck",true,true);
        both(2,"save true setglobal /Courier-ISOLatin1 findfont pop false setglobal restore "+
                "GlobalFontDirectory /Courier-ISOLatin1 known",true);
    }
}
