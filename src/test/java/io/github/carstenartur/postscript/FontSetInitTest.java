package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic CFF1 data, two faces sharing one original triangular outline. */
class FontSetInitTest {
    private static final String BEGIN="/FontSetInit /ProcSet findresource begin ";
    private static final String SELECT="/Tri findfont 10 scalefont setfont ";
    private final Interpreter vm=new Interpreter(100_000);

    private static String fixture(){
        int[] bytes={
            1,0,4,1,
            0,2,1,1,4,7,'T','r','i','A','l','t',  // Name INDEX
            0,2,1,1,10,19,                           // Top DICT INDEX
            139+51,15,139,16,139+69,17,144,139+64,18,
            139+54,15,139+57,16,139+69,17,144,139+64,18,
            0,1,1,1,5,'p','e','a','k',              // SID 391
            0,0,                                    // Global Subrs INDEX
            0,0,34, 0,1,135,                        // Charsets /A and /peak
            128,1,66,1,67,1,135,                    // Encode /peak at B and C
            247,192,20,239,21,                      // Default 300, nominal 100
            0,2,1,1,2,15,14,                        // CharStrings, .notdef
            248,36,139,139,21,248,36,139,139,248,36,5,14
        };
        return new String(bytes,0,bytes.length);
    }

    private static String load(String bytes){
        return BEGIN+"(SetKey) "+bytes.length()+" StartData\n"+bytes;
    }

    @Test void distinctOperatorsAndAutomaticEnd(){
        assertEquals(List.of(false,false,2d,77d,3d,true,true,2d,1d),vm.executeStreaming(
                "systemdict /StartData known /CIDInit /ProcSet findresource /StartData get "
                +"/FontSetInit /ProcSet findresource /StartData get eq 2 /FontType findresource "
                +load(fixture())+"77 countdictstack /SetKey /FontSet findresource type /dicttype eq "
                +"/Tri /Font findresource /Tri findfont eq /Alt findfont dup /FontType get "
                +"exch /CharStrings get /peak get"));
    }

    @Test void widthsAndVisiblePaths(){
        String source=load(fixture())+SELECT;
        assertEquals(List.of(5d,0d,3d,0d,10d,0d),vm.executeStreaming(source+
                "(A) stringwidth (B) stringwidth /Alt 10 selectfont (BC) stringwidth"));
        assertEquals(List.of(1d,2d,5d,6d),vm.executeStreaming(source+
                "1 2 moveto (A) true charpath pathbbox"));
        assertEquals(List.of(11d,2d),vm.executeStreaming(source+
                "1 2 moveto (A) show /A glyphshow currentpoint"));
        var stream=new ByteArrayInputStream((source+"1 2 moveto (A) show").getBytes(StandardCharsets.ISO_8859_1));
        assertEquals(1,vm.renderStreaming(stream).drawings().size());
    }

    @Test void enumerationAndReencodingUseTheConstituentFont(){
        assertEquals(List.of(true,true,5d,0d),vm.executeStreaming(load(fixture())+"""
                (Tr*) { (Tri) eq } 16 string /Font resourceforall
                (Set*) { (SetKey) eq } 16 string /FontSet resourceforall
                /Other /Tri findfont dup length dict copy
                dup /Encoding StandardEncoding 256 array copy dup 90 /A put put
                definefont 10 scalefont setfont (Z) stringwidth
                """));
    }

    @Test void rangeCharsetAndEncoding(){
        // Charset format 1 with no extra SIDs, encoding format 1 with one range.
        var data=new StringBuilder(fixture());
        data.setCharAt(51,(char)1);
        data.replace(57,61,new String(new int[]{1,1,88,0},0,4));
        assertEquals(List.of(5d,0d,5d,0d),vm.executeStreaming(load(data.toString())+
                SELECT+"(A) stringwidth /Alt 10 selectfont (X) stringwidth"));
    }

    @Test void restoreRemovesLocalResourcesAndPreservesGlobalOnes(){
        assertEquals(List.of(false,false),vm.executeStreaming("save "+load(fixture())+
                "restore /Tri /Font resourcestatus /SetKey /FontSet resourcestatus"));
        assertEquals(List.of(5d,0d),vm.executeStreaming("save true setglobal "+load(fixture())+
                "false setglobal restore "+SELECT+"(A) stringwidth"));
    }

    @Test void sharedSubroutineTablesAreChargedOnce(){
        // Two faces refer to a single INDEX with 256 empty entries. A
        // second table starting at its offSize would claim 257 more.
        var data=new StringBuilder(fixture());
        data.setCharAt(38,(char)(139+89));
        data.replace(64,69,new String(new int[]{247,192,20,139+30,19},0,5));
        data.append(new String(new int[]{247,192,20,139+5,19},0,5));
        data.append((char)1).append((char)0).append(String.valueOf((char)1).repeat(262));
        assertEquals(List.of(3d,0d),vm.executeStreaming(load(data.toString())+SELECT+"(B) stringwidth"));
        data.setCharAt(92,(char)(139+7));
        fails("limitcheck",load(data.toString()));
    }

    @Test void cacheKeysDistinguishFacesOutlinesAndSelectors(){
        String program=load(fixture())+"""
                /entries { cachestatus pop pop 5 1 roll pop pop pop pop } def
                /Tri 10 selectfont (AA) stringwidth pop entries
                0 0 moveto (A) show /A glyphshow currentpoint pop entries
                /Alt 10 selectfont (BC) stringwidth pop entries
                /Alt 20 selectfont (B) stringwidth pop entries
                """;
        assertEquals(List.of(10d,1d,10d,2d,10d,3d,10d,3d),vm.executeStreaming(program));
        assertEquals(List.of(10d,0d,10d,0d,10d,0d,10d,0d),
                vm.executeStreaming("0 setcachelimit "+program));
    }

    @Test void rejectsBadDataAndUnsupportedFormats(){
        String data=fixture();
        fails("invalidfont",load("\2"+data.substring(1)));
        fails("invalidfont",load(data.substring(0,51)+"\3"+data.substring(52)));
        fails("invalidfont",load(data.substring(0,data.length()-1)));
        fails("invalidfont",load(data.substring(0,data.length()-1)+"\0"));
        fails("invalidfont",load(data.replace("Alt","Tri")));
        fails("invalidfont",BEGIN+"/SetKey 0 /Master StartData ");
        fails("ioerror",BEGIN+"/SetKey 17 StartData ab");
        fails("typecheck",BEGIN+"/SetKey (1) StartData ");
        fails("stackunderflow",BEGIN+"1 StartData ");
    }
    private void fails(String error,String source){
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(source));
        assertTrue(failure.getMessage().startsWith(error),failure::getMessage);
    }
}
