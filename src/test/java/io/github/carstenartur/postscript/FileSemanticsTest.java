package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM 3rd ed., §§3.3.2, 3.8, 3.13, 8.2. Only explicit in-memory capabilities. */
class FileSemanticsTest {
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.ISO_8859_1);}
    private final VirtualFileSystem files=new VirtualFileSystem(Map.of(
            "sealed",bytes("locked"),"script",bytes("12 5 add"),"line",bytes("ink")),
            Set.of("page","limit","%stdout","%stderr","%stdin"),128);
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,files)
            .withLanguageLevel(LanguageLevel.LEVEL_3);
    private void both(String ps,Object... expected){
        assertEquals(List.of(expected),vm.executeObjects(ps),ps);
        assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
    }
    private void fails(String ps,String name){
        both("{ "+ps+" } stopped { clear $error /errorname get /"+name+" eq } { false } ifelse",true);
    }
    @Test void updateModesAndAppendKeepOneSharedPosition(){
        both("/f (page) (w+) file def f rcheck f wcheck f (abc) writestring f 1 setfileposition f read f fileposition f closefile",
                true,true,98d,true,2d);
        assertArrayEquals(bytes("abc"),files.output("page"));
        both("/f (page) (r+) file def f read f 1 setfileposition f 88 write f 0 setfileposition f 3 string readstring pop (aXc) eq f closefile",
                97d,true,true);
        assertArrayEquals(bytes("aXc"),files.output("page"));
        vm.executeObjects("/f (page) (a+) file def f 0 setfileposition f 90 write f closefile");
        assertArrayEquals(bytes("aXcZ"),files.output("page"));
        both("/f (page) (w+) file def f (12 3 add) writestring f 0 setfileposition f token pop f fileposition exch f cvx exec",3d,15d);
    }
    @Test void updatesToAnExecutingFileKeepTheSameScanner(){
        both("""
            /patch { currentfile dup fileposition setfileposition currentfile 49 write currentfile 6 setfileposition } def
            /f (page) (w+) file def f (patch 99) writestring f 0 setfileposition f cvx exec
            """,19d);
        assertArrayEquals(bytes("patch 19"),files.output("page"));
    }
    @Test void unnamedDevicesKeepTheirDirections(){
        for(String name:List.of("%stdout","%stdout%","%stderr")){
            fails("("+name+") (w+) file","invalidfileaccess");
            fails("("+name+") run","invalidfileaccess");
        }
        fails("(%stdin) (w) file","invalidfileaccess");
        vm.executeObjects("(hi) print (%stdout%) (w) file dup 33 write closefile");
        assertArrayEquals(bytes("hi!"),files.output("%stdout"));
        fails("(%stdout) deletefile","invalidfileaccess");
        fails("(%stdout) (page) renamefile","invalidfileaccess");
        both("0 (*) { pop 1 add } 40 string filenameforall",3d);
    }
    @Test void updateCannotCreateAuthority(){
        for(String mode:List.of("r+","a+","w+")){
            fails("(sealed) ("+mode+") file","invalidfileaccess");
            fails("(other) ("+mode+") file","invalidfileaccess");
        }
        fails("(page) (r+) file","undefinedfilename");
        fails("(page) (w+) file readonly 65 write","invalidaccess");
        fails("(page) (w+) file readonly /NullEncode filter","invalidaccess");
        assertNull(files.output("page"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("(limit) (w+) file 129 string writestring"));
    }
    @Test void endOfFileAndClose(){
        both("/f (line) (r) file def f 4 string readline exch (ink) eq f status f read f token f closefile",
                false,true,false,false,false);
        both("/f (line) (r) file def f 3 string readstring exch (ink) eq f status f read f status",true,true,true,false,false);
        both("/f (line) (r) file def f closefile f read f 1 string readstring exch length f status",false,false,0d,false);
        both("/f (ink) /ReusableStreamDecode filter def f 4 string readstring exch (ink) eq f status f 1 setfileposition f read",false,true,true,110d,true);
    }
    @Test void currentFileIsLiteralAndClosesTheInput(){
        assertEquals(List.of(new Interpreter.Name("filetype"),false,false,false),vm.executeObjects("currentfile dup type exch dup status exch dup xcheck exch read"));
        assertEquals(List.of(true,65d,true,6d),vm.executeStreaming("/f currentfile def (currentfile f eq currentfile read) cvx exec A 6 currentfile closefile 7"));
        both("/f (script) (r) file def f cvx exec f status",17d,false);
        both("/f (currentfile xcheck currentfile f eq currentfile closefile 99) 0 () /SubFileDecode filter def f cvx exec f status",false,true,false);
    }
    @Test void nestedExecutionCanCloseAnEnclosingFile(){
        both("/f (currentfile << /CloseSource true >> /ASCIIHexDecode filter closefile 99) /ReusableStreamDecode filter def f cvx exec f status",false);
        both("/f ((currentfile closefile 7) cvx exec 99) 0 () /SubFileDecode filter def f cvx exec 8",7d,8d);
        both("/f ((f closefile 7) 0 () /SubFileDecode filter cvx exec 99) 0 () /SubFileDecode filter def f cvx exec 8",7d,8d);
        both("/f (page) (w+) file def f ((f closefile 7) cvx exec 99) writestring f 0 setfileposition f cvx exec 8",7d,8d);
    }
    @Test void execAndReadAreIndependentRights(){
        both("/f (21 2 mul) 0 () /SubFileDecode filter def f cvx f eq f cvx cvlit xcheck f executeonly rcheck f rcheck f cvx executeonly exec",true,false,false,true,42d);
        both("/f (currentfile rcheck currentfile xcheck 19) 0 () /SubFileDecode filter def f executeonly cvx exec",false,false,19d);
        both("/f (25 17 add) 0 () /SubFileDecode filter def f cvx token exch f cvx exec",true,42d);
        for(String op:List.of("read","token","3 string readstring","bytesavailable","/ASCIIHexDecode filter","readonly"))
            fails("(12>) /ASCIIHexDecode filter executeonly "+op,"invalidaccess");
        fails("(9) 0 () /SubFileDecode filter noaccess cvx exec","invalidaccess");
        fails("(9) 0 () /SubFileDecode filter noaccess executeonly","invalidaccess");
        fails("1 string /NullEncode filter noaccess 42 write","invalidaccess");
        both("/f (42) 0 () /SubFileDecode filter def f noaccess status f noaccess closefile f status",true,false);
    }
    @Test void flushResetAndPositioning(){
        both("/f (line) (r) file def f read f resetfile f fileposition f flushfile f status f bytesavailable f read f status",
                105d,true,1d,true,-1d,false,false);
        both("/f (page) (w+) file def f (ab) writestring f flushfile f (cde) writestring f resetfile f fileposition f closefile",2d);
        assertArrayEquals(bytes("ab"),files.output("page"));
        both("/f (page) (w+) file def f (ink) writestring f 1 setfileposition f 88 write f resetfile f closefile");
        assertArrayEquals(bytes("ink"),files.output("page"));
        fails("(line) (r) file dup closefile fileposition","ioerror");
        fails("(aa>) /ASCIIHexDecode filter fileposition","ioerror");
        fails("(line) (r) file 4 setfileposition","ioerror");
        fails("(line) (r) file -1 setfileposition","rangecheck");
        fails("42 fileposition","typecheck");
        for(String invalid:List.of("3 65 write","3 (a) writestring","3 (a) writehexstring","3 8 0 writeobject"))fails(invalid,"typecheck");
    }
    @Test void fileViewLifetimeAndRestore(){
        both("/f (line) (r) file def save f readonly exch restore read f closefile",105d,true);
        fails("save (line) (r) file readonly exch restore","invalidrestore");
        both("/f (line) (r) file def f readonly dup f eq exch read f fileposition f closefile",true,105d,true,1d);
    }
}
