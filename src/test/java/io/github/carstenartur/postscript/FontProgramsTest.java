package io.github.carstenartur.postscript;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class FontProgramsTest {
    // A calls local subroutine 0. Each font supplies its own hsbw then return.
    private static String font(String name,String subr){
        return "/"+name+" << /FontType 1 /FontName /"+name
            +" /FontMatrix [1 0 0 1 0 0] /Encoding StandardEncoding /CharStrings sharedGlyphs"
            +" /Private << /lenIV -1 /Subrs [<"+subr+">] >> >> definefont pop ";
    }
    @Test void privateSubroutinesBelongToTheirOwnFont(){
        String ps="/sharedGlyphs << /A <8b0a0e> >> def "+font("First","8bf8880d0b")
            +font("Second","8bf8ec0d0b")
            +"/First findfont setfont (A) stringwidth pop "
            +"/Second findfont setfont (A) stringwidth pop "
            +"/First findfont setfont (A) stringwidth pop";
        assertEquals(List.of(500d,600d,500d),new Interpreter(100000).execute(ps));
    }
    @Test void rejectMalformedPrivateValues(){
        String base="/sharedGlyphs << /A <8b0a0e> >> def "+font("First","8bf8880d0b")
            +"/First findfont setfont (A) stringwidth";
        for(String invalid:List.of("/lenIV -2","/lenIV 0.5","/lenIV false","/lenIV -1 /Subrs 42")){
            String ps=base.replace("/lenIV -1 /Subrs [<8bf8880d0b>]",invalid);
            var error=assertThrows(IllegalArgumentException.class,()->new Interpreter(100000).execute(ps));
            assertTrue(error.getMessage().contains("invalidfont"),error.getMessage());
        }
    }
}
