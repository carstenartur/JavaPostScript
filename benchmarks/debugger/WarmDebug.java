// SPDX-License-Identifier: MIT
import io.github.carstenartur.postscript.DebugSession;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.Interpreter.DebugFrame;
import java.util.Locale;

/** Compare two ways to inspect every step of one synthetic top-level program. */
public final class WarmDebug {
    private static final String PROGRAM = "/n 0 def\n" + "/n n 1 add def\n".repeat(25);
    private static final int LAST = 3 + 25 * 5;
    private static final int BATCH = 32, WARM_PAIRS = 10, PAIRS = 12;
    private static volatile long sink;

    private static long check(long h, DebugFrame f, int expected) {
        if (f.failure() != null || f.step() != expected || !f.calls().isEmpty()
                || f.next().isEmpty() != (expected == LAST)) throw new AssertionError(f);
        h = h * 31 + f.step();
        h = h * 31 + f.offset();
        h = h * 31 + f.next().hashCode();
        h = h * 31 + f.operands();
        h = h * 31 + f.stack().hashCode();
        h = h * 31 + f.dictionaries();
        h = h * 31 + f.bindings().hashCode();
        h = h * 31 + f.scopes().hashCode();
        return h * 31 + f.remaining();
    }

    private static long replay() {
        var vm = new Interpreter(100_000);
        long h = 1;
        for (int i = 0; i <= LAST; i++) h = check(h, vm.debug(PROGRAM, i, -1), i);
        return h;
    }

    private static long session() {
        var vm = new Interpreter(100_000);
        long h = 1;
        try (var session = vm.debugger(PROGRAM)) {
            for (int i = 0; i <= LAST; i++)
                h = check(h, session.seek(DebugSession.Request.at(i)).frame(), i);
        }
        return h;
    }

    // Before timing, compare complete frames and verify that the intended path ran.
    private static long validate() {
        var a = new Interpreter(100_000);
        var b = new Interpreter(100_000);
        long h = 1;
        try (var session = b.debugger(PROGRAM)) {
            for (int i = 0; i <= LAST; i++) {
                var expected = a.debug(PROGRAM, i, -1);
                var actual = session.seek(DebugSession.Request.at(i));
                if (!expected.equals(actual.frame()) || actual.resumed() != (i > 0))
                    throw new AssertionError("Mismatch at step " + i + " " + actual);
                h = check(h, expected, i);
            }
        }
        System.err.printf(Locale.ROOT, "Matched %d frames, %d resumes, checksum %d%n", LAST + 1, LAST, h);
        return h;
    }

    private static double measure(boolean useSession, long expected) {
        long start = System.nanoTime(), sum = 0;
        for (int pass = 0; pass < BATCH; pass++) {
            long checksum = useSession ? session() : replay();
            if (checksum != expected) throw new AssertionError("Unexpected checksum " + checksum);
            sum += checksum;
        }
        sink = sum;
        return (System.nanoTime() - start) / (BATCH * 1e6);
    }

    public static void main(String[] args) {
        int fork = Integer.parseInt(args[0]);
        long expected = validate();
        for (int pair = -WARM_PAIRS; pair < PAIRS; pair++) {
            boolean sessionFirst = ((pair + fork) & 1) == 0;
            double a = measure(sessionFirst, expected);
            double b = measure(!sessionFirst, expected);
            double replay = sessionFirst ? b : a, session = sessionFirst ? a : b;
            System.out.printf(Locale.ROOT, "%d,%d,%s,%d,%.9f,%.9f,%.9f%n", fork, pair,
                    sessionFirst ? "session" : "replay", BATCH, replay, session, replay / session);
        }
    }
}
