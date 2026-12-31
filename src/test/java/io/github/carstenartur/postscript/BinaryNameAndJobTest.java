package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM §§3.1–3.3, 3.14.3 and Appendix F. No external files or interpreter needed. */
class BinaryNameAndJobTest {
    @Test void systemIndicesAreBijectiveAcrossBothRanges(){
        var names=new HashSet<String>();
        for(int i=0;i<=480;i++){
            int index=i;
            if(index>=226&&index<256){
                var missing=assertThrows(SystemNames.Unassigned.class,()->BinaryTokens.name(index));
                assertEquals("system"+index,missing.command().text());
            }else{
                String name=BinaryTokens.name(i);
                assertTrue(names.add(name),name);
                assertEquals(i,BinaryTokens.index(name),name);
            }
        }
        assertEquals(451,names.size());
        assertEquals("setpattern",BinaryTokens.name(225));
        assertEquals("ISOLatin1Encoding",BinaryTokens.name(258));
        assertEquals("GlobalFontDirectory",BinaryTokens.name(455));
        assertEquals("DeviceN",BinaryTokens.name(480));
        assertEquals(-1,BinaryTokens.index("deviceN"));
        assertThrows(SystemNames.Unassigned.class,()->BinaryTokens.name(Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,()->BinaryTokens.name(-1));
    }

    @Test void escapedNewlinesAndCommentsKeepAbsoluteOffsetsAcrossBufferCompaction(){
        var source=" ".repeat(8188)+"(a\\\r\nb\\050x\\051) % skip\r\n1e+ (end)";
        var bytes=source.getBytes(StandardCharsets.US_ASCII);
        for(var level:List.of(LanguageLevel.LEVEL_1,LanguageLevel.LEVEL_2,LanguageLevel.LEVEL_3)){
            var input=Lexer.Cursor.fromStream(new ByteArrayInputStream(bytes),8,bytes.length+1);
            var expected=List.of(new Lexer.Token(Lexer.Kind.STRING,"ab(x)",8188),
                    new Lexer.Token(Lexer.Kind.NAME,"1e+",source.indexOf("1e+")),
                    new Lexer.Token(Lexer.Kind.STRING,"end",source.indexOf("(end)")));
            assertEquals(expected,Lexer.scan(source,8,bytes.length+1,level));
            for(var token:expected)assertEquals(token,input.next(true,level));
            assertNull(input.next(true,level));
        }
    }

    @Test void jobsHaveFreshDictionariesAndIndependentInputPositions(){
        for(var level:List.of(LanguageLevel.LEVEL_1,LanguageLevel.LEVEL_2,LanguageLevel.LEVEL_3)){
            var store=new VirtualFileSystem(Map.of("%stdin",new byte[]{37,38}),Set.of("%stdout"),40);
            var vm=new Interpreter(4000,new PortableTrueType(),4000,4000,4000,null,null,store)
                    .withLanguageLevel(level);
            String read="(%stdin) (r) file dup read pop exch closefile ";
            assertEquals(List.of(37d),vm.executeStreaming(read+"/previous 13 def quit 6"));
            assertEquals(List.of(false,37d,false),vm.executeObjects("userdict /previous known "+read+"$error /newerror get"));
            assertThrows(IllegalArgumentException.class,()->vm.executeStreaming("(elsewhere) (w) file"));
            assertEquals(List.of(37d),vm.executeStreaming(read));
        }
    }

    @Test void hardAllocationLimitsAndFirstRejectedLengths(){
        for(var level:List.of(LanguageLevel.LEVEL_1,LanguageLevel.LEVEL_2,LanguageLevel.LEVEL_3)){
            var vm=new Interpreter(1024).withLanguageLevel(level);
            for(String type:List.of("array","string","dict")){
                String inspection=type.equals("dict")?" maxlength":" length";
                assertEquals(List.of(990d),vm.executeObjects("990 "+type+inspection));
                assertTrue(assertThrows(IllegalArgumentException.class,
                        ()->vm.executeObjects("1025 "+type)).getMessage().startsWith("rangecheck"));
            }
            assertEquals(List.of(1024d),vm.executeObjects("1024 dict maxlength"));
            for(String kind:List.of("array","string")){
                assertEquals(1,vm.executeObjects("1022 "+kind).size());
                assertEquals(1,vm.executeStreaming("1022 "+kind).size());
                assertEquals("execution limit",assertThrows(IllegalArgumentException.class,
                        ()->vm.executeObjects("1023 "+kind)).getMessage());
                assertThrows(IllegalArgumentException.class,()->vm.executeStreaming("1023 "+kind));
            }
        }
    }
}
