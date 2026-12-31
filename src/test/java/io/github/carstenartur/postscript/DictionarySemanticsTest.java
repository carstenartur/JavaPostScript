package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM third edition §§3.3.9, 3.4, 3.7 and 8.2. */
class DictionarySemanticsTest {
    private static void both(int level,String source,Object... expected){
        var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
        assertEquals(List.of(expected),vm.executeObjects(source),source);
        assertEquals(List.of(expected),vm.executeStreaming(source),source);
    }
    @Test void overflowProvidesTheOldDictionaryStackAndRestoresBaseScopes(){
        for(int level=2;level<=3;level++){
            both(level,"<< /MaxDictStack 4 >> setuserparams /a 1 dict def /b 0 dict def "+
                    "a begin /x 33 def { b begin } stopped "+
                    "countdictstack $error /dstack get length $error /errorname get /dictstackoverflow eq "+
                    "6 -1 roll b eq 6 -1 roll dup length exch 3 get a eq",true,3d,3d,true,true,4d,true);
        }
        both(1,"126 { userdict begin } repeat { 0 dict begin } stopped pop "+
                "length exch type /dicttype eq countdictstack",128d,true,2d);
    }
    @Test void dictionaryStackChecksEveryReferenceBeforeMutatingTheDestination(){
        for(int level=2;level<=3;level++){
            both(level,"true setglobal 4 array false setglobal /a exch def "+
                    "{ a dictstack } stopped { pop } if a 0 get null eq a 1 get null eq",true,true);
            both(level,"true setglobal 1 dict false setglobal /dst exch def "+
                    "{ << /x 2 [3] 5 >> dst copy } stopped { clear } if dst length",0d);
        }
    }
    @Test void copyAndEnumerationRetainCompositeKeysEvenForCycles(){
        for(int level=1;level<=3;level++){
            both(level,"/k [0] def k 0 k put /d 1 dict def d k 42 put "+
                    "d 1 dict copy { exch k eq } forall",42d,true);
            both(level,"/d 1 dict def d d 72 put d 1 dict copy d get",72d);
            both(level,"/d 1 dict def d /mul load 11 put d /mul load get",11d);
        }
    }
    @Test void restrictedAliasesAndEquivalentNumbersPreserveTheOriginalKey(){
        for(int level=2;level<=3;level++){
            both(level,"/g gstate def g 17 def g readonly load g noaccess load",17d,17d);
            both(level,"/d 1 dict def d 1.0 5 put save d 1 undef restore d 1 get "+
                    "d { pop type /realtype eq } forall",5d,true);
        }
    }
    @Test void undoRestoresCapacityAndOriginalKeyAttributes(){
        for(int level=2;level<=3;level++){
            both(level,"/d 1 dict def /k [1] def d k 2 put save d /a 3 put "+
                    "d k readonly undef restore d maxlength d { pop wcheck } forall",1d,true);
            both(level,"/d 1 dict def d /k 2 put d begin k pop save /k 5 store k exch restore k end",5d,2d);
            both(level,"globaldict /u9 8 put save globaldict /u9 9 put restore globaldict /u9 get",9d);
        }
    }
    @Test void initialAllocationAndExpansionConsumeLogicalVm(){
        for(int level=2;level<=3;level++){
            both(level,"vmstatus pop exch pop 5 dict pop vmstatus pop exch pop exch sub 80 ge",true);
            both(level,"/d 0 dict def vmstatus pop exch pop d /a 1 put vmstatus pop exch pop lt",true);
            var vm=new Interpreter(20_000).withLanguageLevel(LanguageLevel.of(level));
            var failure=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(
                    "<< /MaxLocalVM 1024 >> setuserparams { 256 dict } stopped"));
            assertTrue(failure.getMessage().contains("logical VM budget"));
        }
    }
    @Test void malformedPairsLeaveOriginalOperandsAndTheirErrorSnapshot(){
        for(int level=2;level<=3;level++){
            both(level,"{ << 1 2 3 >> } stopped $error /ostack get length $error /errorname get /rangecheck eq",
                    Interpreter.Mark.ARRAY,1d,2d,3d,true,4d,true);
        }
    }
}
