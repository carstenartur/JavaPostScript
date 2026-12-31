package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiagnosticOperatorsTest {
    private static String output(String program){
        var files=new VirtualFileSystem(Map.of("%stdin","4 5 add".getBytes(StandardCharsets.US_ASCII)),
                Set.of("%stdout"),4096);
        new Interpreter(10000,new PortableTrueType(),10000,1000,1000,null,null,files)
                .withLanguageLevel(LanguageLevel.LEVEL_3).executeObjects(program);
        return new String(files.output("%stdout"),StandardCharsets.ISO_8859_1);
    }

    @Test void plainOutputAgreesWithCvs(){
        assertEquals("name\nadd\n--nostringval--\n--nostringval--\n--nostringval--\n",
                output("/name = /add load = null = mark = 0 dict ="));
    }

    @Test void detailedOutputPreservesObjectKinds(){
        assertEquals("/a\n--add--\n-mark-\n-dict-\n{1 2 add}\n[1 (x) /a]\n",
                output("/a == /add load == mark == 0 dict == {1 2 add} == 1 (x) /a 3 packedarray =="));
    }

    @Test void byteIntervalsAreEscapedOnlyForDetailedOutput(){
        assertEquals("(\\000\\(\\)\\\\\\377)\n\u0000()\\\u00ff\n",
                output("<aa0028295cffbb> 1 5 getinterval dup == ="));
    }

    @Test void protectedValuesAndCyclesAreOpaque(){
        assertEquals("-string-\n-array-\n[-array-]\n",
                output("(secret) noaccess == {secret} executeonly == 1 array dup 0 2 index put =="));
    }

    @Test void sharedChildrenArePrintedOnEveryVisit(){
        assertEquals("[[7] [7]]\n",output("[[7] dup] =="));
    }

    @Test void promptAndEchoUseOnlyTheExecutiveInput(){
        assertEquals("PS>PS>4 5 add9\n",output("42 prompt pop true echo executive false echo ="));
        assertEquals("ready9\n",output("/prompt {(ready) print} def false echo executive ="));
    }

    @Test void diagnosticsCannotBypassHostPermissions(){
        assertThrows(IllegalArgumentException.class,()->new Interpreter(10000)
                .withLanguageLevel(LanguageLevel.LEVEL_3).executeObjects("7 =="));
    }
}
