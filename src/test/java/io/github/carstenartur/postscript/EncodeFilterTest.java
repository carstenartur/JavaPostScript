package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic vectors derived from Adobe PLRM, 3rd ed., §§3.13.1–3.13.3. */
class EncodeFilterTest {
    private final VirtualFileSystem files=new VirtualFileSystem(Map.of(),Set.of("out"),4096);
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,files);

    private void both(String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program));
        assertEquals(List.of(result),vm.executeStreaming(program));
    }
    private void fails(String program,String error){
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(program));
        assertTrue(failure.getMessage().startsWith(error),failure::getMessage);
    }
    @Test void hexUsesTheTargetIntervalAndClosesOnce(){
        both("""
            /s (.........) def /f s 1 7 getinterval /ASCIIHexEncode filter def
            f type /filetype eq f status f 0 write f <01AB> writestring
            f closefile f closefile f status s
            """,true,true,false,".0001AB>.");
    }
    @Test void ascii85FullAndPartialGroups(){
        both("""
            /s 7 string def /f s /ASCII85Encode filter def
            f (AB) writestring f flushfile f (CD) writestring f closefile s
            ""","5sdq,~>");
        both("/s 12 string def /f s /ASCII85Encode filter def f <00000000FFFFFFFF000000> writestring f closefile s",
                "zs8W-!!!!!~>");
        both("/s 2 string def s /ASCII85Encode filter closefile s","~>");
    }
    @Test void nullFilterSupportsBinaryWritesAndNestedCloseTarget(){
        both("""
            /s 9 string def /inner s /ASCIIHexEncode filter def
            /f inner << /CloseTarget true >> /NullEncode filter def
            f <AB> writehexstring f 67 write f (D) writestring f closefile inner status s
            """,false,"61624344>");
        both("""
            /s 12 string def 1 setobjectformat /f s /NullEncode filter def
            f 23 0 writeobject f closefile s cvx exec
            """,23d);
    }
    @Test void runLengthKeepsRecordBoundariesAndEod(){
        both("""
            /s 5 string def /f s << >> 3 /RunLengthEncode filter def
            f (AAA) writestring f (AAA) writestring f closefile s <FE41FE4180> eq
            """,true);
        both("""
            /s 6 string def /f s 0 /RunLengthEncode filter def
            f (XY) writestring f flushfile f 65 write f closefile s <015859004180> eq
            """,true);
    }
    @Test void allBytesRoundTripAcrossLineAndPacketBoundaries(){
        var bytes=new byte[512];
        for(int i=0;i<256;i++)bytes[i]=(byte)i;
        for(String kind:List.of("ASCII85","ASCIIHex","RunLength")){
            String encoder=(kind.equals("RunLength")?"0 ":"")+"/"+kind+"Encode";
            String program="/s 1100 string def /f s "+encoder+" filter def f <"+
                    HexFormat.of().formatHex(bytes)+"> writestring f closefile s /"+kind+
                    "Decode filter 513 string readstring pop";
            both(program,new String(bytes,StandardCharsets.ISO_8859_1));
            if(!kind.equals("RunLength")){
                String encoded=vm.executeObjects(program.substring(0,program.lastIndexOf(" /"))).getFirst().toString();
                for(String line:encoded.substring(0,encoded.lastIndexOf('>')+1).split("\n"))assertTrue(line.length()<=80);
            }
        }
    }
    @Test void flushPropagatesAndCloseTargetIsOptIn(){
        both("""
            /out (out) (w) file def /a out /ASCIIHexEncode filter def /b a /NullEncode filter def
            b (hi) writestring b flushfile b closefile a status a closefile out status
            """,true,true);
        assertArrayEquals("6869".getBytes(StandardCharsets.US_ASCII),files.output("out"));
        both("""
            /out (out) (w) file def /f out << /CloseTarget true >> /ASCIIHexEncode filter def
            f (hi) writestring f closefile out status
            """,false);
        assertArrayEquals("6869>".getBytes(StandardCharsets.US_ASCII),files.output("out"));
    }
    @Test void procedureReceivesInitialIntermediateAndFinalBuffers(){
        both("""
            /f { exch dup length exch 4 string copy pop 2 string } /NullEncode filter def
            f (abc) writestring f closefile
            """,true,0d,true,2d,false,1d);
        both("""
            /buf 4 string def /f { {pop buf} {pop ()} ifelse } /NullEncode filter def
            f (word) writestring f closefile buf
            ""","word");
    }
    @Test void wrongDirectionOverflowAndBadParameters(){
        fails("1 string /ASCIIHexEncode filter 65 write","ioerror");
        fails("2 string /ASCII85Encode filter dup 65 write closefile","ioerror");
        fails("5 string readonly /ASCIIHexEncode filter","invalidaccess");
        fails("(AB) /ASCIIHexDecode filter /NullEncode filter","invalidaccess");
        fails("2 string /NullEncode filter /ASCIIHexDecode filter","invalidaccess");
        fails("2 string /NullEncode filter read","invalidaccess");
        fails("2 string /NullEncode filter dup closefile 1 write","invalidaccess");
        fails("2 string -1 /RunLengthEncode filter","rangecheck");
        fails("2 string 1.0 /RunLengthEncode filter","typecheck");
        fails("2 string << /CloseTarget 1 >> /NullEncode filter","typecheck");
        fails("{pop pop ()} /NullEncode filter 1 write","ioerror");
        fails("/f {f 0 write} /NullEncode filter def f 0 write","invalidaccess");
        fails("/f 2 string /NullEncode filter def /b f /NullEncode filter def f closefile b 1 write","ioerror");
    }
    @Test void encoderBudgetAndFileLimits(){
        fails("1 string 129 {/NullEncode filter} repeat","limitcheck");
        both("200 {1 string /NullEncode filter closefile} repeat");
        fails("/f (out) (w) file /ASCIIHexEncode filter def f 3000 string writestring","limitcheck");
        var failure=assertThrows(IllegalArgumentException.class,()->new Interpreter(500).executeObjects(
                "{pop pop 8 string} 10 {/ASCIIHexEncode filter} repeat 65 write"));
        assertTrue(failure.getMessage().startsWith("execution limit"),failure::getMessage);
    }
}
