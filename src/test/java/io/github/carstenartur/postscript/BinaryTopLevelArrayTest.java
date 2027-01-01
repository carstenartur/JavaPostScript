package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Original binary sequences for PLRM §3.14.2, pp. 166–167. */
class BinaryTopLevelArrayTest {
    private static final List<LanguageLevel> LEVELS=List.of(
            LanguageLevel.LEVEL_2,LanguageLevel.LEVEL_3,LanguageLevel.COMPATIBILITY);

    private static void check(String program){
        for(var level:LEVELS){
            var vm=new Interpreter(100000).withLanguageLevel(level);
            assertEquals(List.of(true),vm.executeStreaming("1 setobjectformat "+program),level.name());
            assertEquals(List.of(true),vm.executeObjects("1 setobjectformat "+program),level.name());
        }
    }

    @Test void arraysCanReferToTopLevelRecords(){
        // 42 [42] with a short header, then [42] 42 with a little-endian extended header.
        check("<80020014 010000000000002a 0900000100000000> cvx exec 0 get eq");
        check("<8100020018000000 0900010008000000 010000002a000000> cvx exec exch 0 get eq");
        // An empty array ignores its offset, even when it is unaligned and out of range.
        check("<8001000c 09000000ffffffff> cvx exec length 0 eq");
    }

    @Test void overlappingArraysAndTopLevelProcedureShareWrites(){
        check("<80020014 0900000100000008 010000000000002a> token pop exch pop "
                +"dup 0 get 0 77 put 1 get 77 eq");
        // The first array spans the last top-level record and the first subsidiary record.
        check("<80030024 0900000200000010 0900000100000018 010000000000002a 0100000000000007> "
                +"cvx exec pop exch 1 77 put 0 get 77 eq");
    }

    @Test void invalidRangesAreSyntaxErrors(){
        for(String bytes:List.of(
                "8001000c 09000001fffffff8", // negative offset
                "80010014 0900000100000001 010000000000002a", // unaligned
                "8001000c 090000017ffffff8", // overflow if added as a signed int
                "8001000c 0900000200000000", // self-reference extending past the last record
                "8002001c 0900000200000008 0500000800000010 0000000000000000")){ // string overlap
            check("{ <"+bytes+"> token } stopped { clear $error /errorname get /syntaxerror eq } { false } ifelse");
        }
    }

    @Test void recursiveReferencesAreFiniteAndDepthIsBounded(){
        check("<8001000c 0900000100000000> cvx exec dup 0 get eq");
        check("<80020014 0900000100000008 0900000100000000> cvx exec pop dup 0 get 0 get eq");
        int count=130;
        var bytes=new StringBuilder("80%02x%04x".formatted(count,4+8*count));
        for(int i=0;i<count;i++)bytes.append("09000001%08x".formatted(8*((i+1)%count)));
        // The implementation's nesting budget is a hard limit outside PostScript stopped.
        String source="1 setobjectformat <"+bytes+"> token";
        for(var level:LEVELS){
            var vm=new Interpreter(100000).withLanguageLevel(level);
            var streaming=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(source));
            var buffered=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(source));
            assertTrue(streaming.getMessage().startsWith("limitcheck: binary nesting"));
            assertTrue(buffered.getMessage().startsWith("limitcheck: binary nesting"));
        }
    }
}
