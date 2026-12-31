package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic programs based on PLRM 3rd ed. §§3.11, 8.1 and 8.2. */
class LanguageErrorTest {
    private final Interpreter vm = new Interpreter(100_000);

    private void check(String ps, Object... results) {
        assertEquals(List.of(results), vm.executeObjects(ps), ps);
        assertEquals(List.of(results), vm.executeStreaming(ps), ps);
    }

    @Test void standardHandlersAndDefaults() {
        check("""
            [ /configurationerror /dictfull /dictstackoverflow /dictstackunderflow /execstackoverflow
              /handleerror /interrupt /invalidaccess /invalidexit /invalidfileaccess /invalidfont
              /invalidrestore /ioerror /limitcheck /nocurrentpoint /rangecheck /stackoverflow
              /stackunderflow /syntaxerror /timeout /typecheck /undefined /undefinedfilename
              /undefinedresource /undefinedresult /unmatchedmark /unregistered /VMerror ]
            true exch {errordict exch get xcheck and} forall
            $error /newerror get $error /binary get $error /recordstacks get $error /errorinfo get null eq
            """, true, false, false, true, true);
    }

    @Test void defaultRecoveryRecordsStacksAndSwitchesToLocalVm() {
        check("""
            true setglobal {7 (hello) add} stopped currentglobal
            $error /command get /add load eq $error /errorname get /typecheck eq
            $error /ostack get aload pop $error /estack get length $error /dstack get length countdictstack eq
            errordict /handleerror get exec $error /newerror get
            """, 7d, "hello", true, false, true, true, 7d, "hello", 1d, true, false);
    }

    @Test void snapshotsCanBeDisabledAndAreUndoneByRestore() {
        check("""
            /s save def {pop} stopped pop $error /ostack known s restore
            $error /newerror get $error /ostack known
            $error /recordstacks false put {missing} stopped $error /ostack known
            """, true, false, false, true, false);
    }

    @Test void customHandlerCanDelegateToSavedStandardProcedure() {
        check("""
            /saved errordict /undefinedresult get def
            errordict /undefinedresult { /seen true def saved } put
            {3 0 div} stopped seen $error /errorname get /undefinedresult eq
            $error /command get /div load eq
            """, 3d, 0d, true, true, true, true);
    }

    @Test void defaultHandlersCannotInterceptHostLimits() {
        assertThrows(IllegalArgumentException.class, () -> new Interpreter(200)
                .executeObjects("errordict /limitcheck {pop 99} put {{} loop} stopped"));
        assertThrows(IllegalArgumentException.class, () -> new Interpreter(500)
                .executeObjects("errordict /limitcheck {pop 99} put << /MaxLocalVM 1024 >> setuserparams {400 array} stopped"));
    }

    @Test void forPreservesRealControlValuesAndRepeatChecksTheOperandType() {
        check("1 .5 2 {type /realtype eq} for 1.0 1 1 {type /realtype eq} for "
                + "0 1 0.0 {type /integertype eq} for", true, true, true, true, true);
        check("{2.0 {} repeat} stopped {clear $error /errorname get /typecheck eq} if", true);
        check("{-1 {} repeat} stopped {clear $error /errorname get /rangecheck eq} if", true);
    }
}
