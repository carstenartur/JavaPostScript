package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic cases for Adobe PLRM 3rd ed. §§3.11, 3.14.6 and 8.2 (stackoverflow). */
class ErrorRecoveryTest {
    private final Interpreter vm=new Interpreter(100_000);

    private void both(String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program),program);
        assertEquals(List.of(result),vm.executeStreaming(program),program);
    }

    @Test void errorInsideAReplacementHandlerHasItsOwnCommandAndOperands(){
        both("""
            errordict /typecheck { pop { 45 0 div } stopped } put
            { 11 true mul } stopped
            $error /command get /div load eq $error /errorname get /undefinedresult eq
            $error /ostack get aload pop
            """,11d,true,45d,0d,true,false,true,true,11d,true,45d,0d);
        both("""
            errordict /undefined { pop { (x) 9 get } stopped } put
            { 8 missingTool } stopped $error /command get /get load eq
            """,8d,"x",9d,true,false,true);
    }

    @Test void errorInfoSurvivesHandlerDelegationAndResetsBetweenErrors(){
        both("""
            /old errordict /rangecheck get def
            errordict /rangecheck { { 1 false add } stopped pop pop pop old } put
            { << /VMThreshold -7 >> setuserparams } stopped pop pop
            $error /errorinfo get aload pop exch /VMThreshold eq
            $error /command get /setuserparams load eq
            { 6 0 div } stopped pop pop pop $error /errorinfo get null eq
            """,-7d,true,true,true);
        both("""
            { << /VMReclaim (bad) >> setuserparams } stopped pop pop
            $error /errorinfo get aload pop exch /VMReclaim eq $error /errorname get /typecheck eq
            { 2 0 div } stopped pop pop pop $error /errorinfo get null eq
            ""","bad",true,true,true);
    }

    @Test void parameterReportsAreLocalAndRestorable(){
        both("""
            /s save def true setglobal
            { << /MaxUPathCache -2 >> setsystemparams } stopped pop pop
            $error /errorinfo get dup gcheck exch aload pop exch /MaxUPathCache eq
            s restore $error /errorinfo get null eq
            { (%ram%) << /Mounted 12 >> setdevparams } stopped pop pop pop
            $error /errorinfo get aload pop exch /Mounted eq
            errordict /handleerror get exec $error /newerror get $error /errorinfo get null eq
            """,false,-2d,true,true,12d,true,false,true);
    }

    @Test void softOverflowPacksTheStackBeforeDispatch(){
        both("""
            << /MaxOpStack 7 >> setuserparams
            { 2 3 4 5 6 7 8 9 } stopped pop
            dup length exch 0 get $error /command get
            $error /ostack get 0 get 6 get $error /errorname get /stackoverflow eq
            """,7d,2d,9d,8d,true);
        both("""
            << /MaxOpStack 8 >> setuserparams
            errordict /stackoverflow { /dup load eq exch length } put
            { 1 2 3 4 5 6 7 8 dup } stopped
            """,true,8d,false);
    }

    @Test void handlerRecursionCannotRaiseOrBypassHostLimits(){
        var ex=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(
                "errordict /undefined {pop absentAgain} put { absent } stopped"));
        assertTrue(ex.getMessage().contains("limit"),ex::getMessage);
        assertThrows(IllegalArgumentException.class,()->new Interpreter(300).executeStreaming(
                "errordict /typecheck { pop { {} loop } stopped } put { 1 true add } stopped"));
    }

    @Test void levelOneRecordsStacksWithoutTheLevelTwoControls(){
        String program="""
            { pop } stopped $error /ostack get length
            $error /binary known $error /recordstacks known $error /errorinfo known
            """;
        var first=vm.withLanguageLevel(LanguageLevel.LEVEL_1);
        assertEquals(List.of(true,0d,false,false,false),first.executeStreaming(program));
        assertEquals(List.of(true,0d,false,false,false),first.executeObjects(program));
    }

    private static byte[] report(String settings){
        var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),4096);
        var job=new Interpreter(100_000,new PortableTrueType(),100_000,1000,1000,null,null,files);
        var stack=job.executeStreaming(settings+"""
              { 9 false add } stopped clear
              errordict /handleerror get exec errordict /handleerror get exec
              $error /newerror get $error /errorinfo get null eq
              """);
        assertEquals(List.of(false,true),stack);
        return files.output("%stdout");
    }
    @Test void handleerrorReportsOnceOnlyWhenExplicitlyInvoked(){
        var text="Error /typecheck in add\n".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(text,report(""));
        assertArrayEquals(text,report("0 setobjectformat $error /binary true put "));
        for(int mode=1;mode<=4;mode++){
            byte[] binary=report(mode+" setobjectformat $error /binary true put ");
            assertEquals(250,binary[5]&255);
            both("<"+HexFormat.of().formatHex(binary)+"> cvx exec aload pop",
                 new Interpreter.Name("Error"),new Interpreter.Name("typecheck"),new Interpreter.Name("add"),false);
        }
    }
}
