package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM §§3.3.2, 3.8.2 and 8.2. Test the returned references as well as their values. */
class AccessAttributeSemanticsTest {
    private static void both(int firstLevel,String program,Object... expected){
        for(int level=firstLevel;level<=3;level++){
            var files=new VirtualFileSystem(Map.of(),Set.of("out"),128);
            var vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,files)
                    .withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(program),program);
            assertEquals(List.of(expected),vm.executeStreaming(program),program);
        }
    }

    @Test void builtInStringsSupportRestrictedViews(){
        both(1,"version dup rcheck exch wcheck currentfont /FontName get wcheck",true,false,false);
        both(2,"product 1 4 getinterval dup rcheck exch wcheck product cvx wcheck",true,false,false);
        var vm=new Interpreter(100000);
        assertEquals(List.of(true,false,true),vm.executeObjects(
                "productversion dup rcheck exch dup wcheck exch gcheck"));
    }

    @Test void accessErrorsRestoreSimpleOperands(){
        for(String operator:List.of("rcheck","wcheck","readonly","executeonly","noaccess")){
            both(1,"{ 9 "+operator+" } stopped $error /errorname get",
                    9d,true,new Interpreter.Name("typecheck"));
            both(1,"{ "+operator+" } stopped $error /errorname get",
                    true,new Interpreter.Name("stackunderflow"));
        }
    }

    @Test void dictionaryRestrictionIsSharedAndRestorable(){
        both(1,"""
            /d 1 dict def /e d def save d noaccess pop
            e rcheck e wcheck 3 -1 roll restore e rcheck e wcheck
            """,false,false,true,true);
        both(1,"""
            /d 1 dict def d /k 9 put d readonly pop
            { d noaccess } stopped exch d eq d rcheck d wcheck d /k get
            """,true,true,true,false,9d);
    }

    @Test void noAccessOnAReferenceSurvivesRestoreOfOlderBackingStorage(){
        both(1,"/a [7] def save a noaccess exch restore rcheck a wcheck",false,true);
        both(2,"/g gstate def save g noaccess exch restore rcheck g wcheck",false,true);
        both(2,"{ save gstate readonly exch restore } stopped { clear $error /errorname get } if",
                new Interpreter.Name("invalidrestore"));
    }

    @Test void graphicsStateViewsShareUpdatesAndUndoWithoutSharingAccess(){
        both(2,"""
            2 setlinewidth /g gstate def /v g readonly def /h g noaccess def
            g wcheck g v eq g h eq v wcheck h rcheck
            save 3 setlinewidth g currentgstate pop 9 setlinewidth v setgstate
            currentlinewidth exch restore v setgstate currentlinewidth
            4 setlinewidth gstate g copy pop 7 setlinewidth v setgstate currentlinewidth
            """,true,true,true,false,false,3d,2d,4d);
        for(String op:List.of("gstate readonly currentgstate","gstate noaccess setgstate",
                "gstate gstate readonly copy","gstate noaccess gstate copy"))
            both(2,"{ "+op+" } stopped { clear $error /errorname get } if",
                    new Interpreter.Name("invalidaccess"));
    }

    @Test void outputOnlyFilesCannotAcquireInputOrExecutionAccess(){
        for(String mode:List.of("w","a")){
            for(String op:List.of("readonly","executeonly"))
                both(1,"/f (out) ("+mode+") file def { f "+op+" } stopped"
                        +" { clear $error /errorname get } if f wcheck f rcheck f closefile",
                        new Interpreter.Name("invalidaccess"),true,false);
        }
        both(2,"""
            /f (out) (w+) file def f (19) writestring f 0 setfileposition
            /v f readonly executeonly executeonly def v rcheck v wcheck f rcheck f wcheck
            v cvx exec f closefile
            """,false,false,true,true,19d);
    }
}
