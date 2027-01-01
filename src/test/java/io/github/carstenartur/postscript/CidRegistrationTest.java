package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CidRegistrationTest {
    private static final String FACE="""
        /fd << /FontMatrix [1 0 0 1 2 3] /Private << /lenIV -1 >> >> def
        /draft << /CIDFontType 0 /CIDFontName /D /FontBBox [0 0 1 1]
          /CIDSystemInfo << /Registry (Lab) /Ordering (Probe) /Supplement 0 >>
          /CIDCount 1 /FDBytes 0 /GDBytes 1 /CIDMapOffset 0
          /FDArray [fd fd] /GlyphDirectory [<8b920d0e>] >> def
        """;

    private static void both(String ps){
        var vm=new Interpreter(200000).withLanguageLevel(LanguageLevel.LEVEL_3);
        assertEquals(List.of(true),vm.executeObjects(ps));
        assertEquals(List.of(true),vm.executeStreaming(ps));
    }

    @Test void registrationNormalizesSharedDescendantOnce(){
        for(String op:List.of("definefont","/CIDFont defineresource")){
            both(FACE+"/D draft "+op+" dup /FontType get 9 eq exch /FontMatrix get 0 get .001 eq and "+
                    "fd /FontMatrix get dup 0 get 1000 eq exch 4 get 2000 eq and and "+
                    "/Alias draft /CIDFont defineresource pop fd /FontMatrix get 0 get 1000 eq and "+
                    "/Vertical /Identity-V [draft] composefont setfont <0000> stringwidth 0 eq exch 7 eq and and");
        }
    }

    @Test void invalidDraftRemainsUnregistered(){
        for(String edit:List.of("draft /CIDSystemInfo undef","draft /FontBBox undef","draft /CIDCount 2 put",
                "draft /GlyphDirectory [null] put","draft /FDArray [] put","draft /FDArray [fd << >>] put",
                "draft /GDBytes 0 put","draft /CIDMapOffset -1 put","draft /FDBytes -1 put")){
            both(FACE+edit+" { /D draft /CIDFont defineresource } stopped "+
                    "{clear $error /errorname get /invalidfont eq} {clear false} ifelse "+
                    "draft wcheck and draft /FID known not and /D /CIDFont resourcestatus not and "+
                    "fd /FontMatrix get 0 get 1 eq and");
        }
    }

    @Test void startDataChecksDictionaryBeforePublication(){
        both("{ (/CIDInit /ProcSet findresource begin 10 dict begin /CIDFontType 0 def "+
                "/CIDFontName /Raw def \\(Hex\\) 2 StartData a5b>) cvx exec } stopped "+
                "{clear $error /errorname get /invalidfont eq} {false} ifelse /Raw /CIDFont resourcestatus not and");
    }
}
