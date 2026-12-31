// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.Lexer;
import io.github.carstenartur.postscript.VirtualFileSystem;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Local deletion-based minimization of uncaught interpreter errors. */
public final class FailureReducer {
    public static final int MAX_BYTES=1_000_000;
    private static final int STEPS=1_000_000;
    private static final Pattern LOCATION=Pattern.compile("\\[source offset [0-9]+, token ([A-Z_]+)\\]");
    private static final Pattern LEXICAL=Pattern.compile("^(unterminated (?:hex )?string) at [0-9]+$");
    private static final Pattern OPERATOR=Pattern.compile("\\[operator ([^\\]]+)]");
    private static final Pattern NAME=Pattern.compile("^[a-zA-Z]+");

    public record Result(String source,int trials,boolean budgetReached) {}

    private record Failure(String signature,String name,String operator) {
        static Failure of(IllegalArgumentException error) {
            String message=error.getMessage();
            if (message==null || message.isBlank()) return null;
            // Keep nested operator context, token kind and diagnostic detail.
            String stable=LOCATION.matcher(message).replaceAll("[token $1]");
            stable=LEXICAL.matcher(stable).replaceFirst("$1");
            var name=NAME.matcher(stable);
            var operator=OPERATOR.matcher(stable);
            return new Failure(stable,name.find() ? name.group() : "",operator.find() ? operator.group(1) : "");
        }
    }

    private final Failure expected;
    private final int limit;
    private int trials;
    private String best;

    private FailureReducer(String source,Failure expected,int limit) {
        this.best=source;
        this.expected=expected;
        this.limit=limit;
    }

    /** Source is an unsigned byte string. Null selectors accept the observed failure. */
    public static Result reduce(String source,String error,String operator,int maxTrials) {
        if (source.isEmpty() || source.length()>MAX_BYTES || source.chars().anyMatch(c->c>255))
            throw new IllegalArgumentException("Expected 1 to 1000000 PostScript bytes");
        if (maxTrials<1 || maxTrials>512) throw new IllegalArgumentException("Expected 1 to 512 trials");
        Failure expected=run(source);
        if (expected==null) throw new IllegalArgumentException("No uncaught interpreter failure");
        if ((error!=null && !expected.name().equals(error))
                || (operator!=null && !expected.operator().equals(operator)))
            throw new IllegalArgumentException("The selected failure did not occur");
        var search=new FailureReducer(source,expected,maxTrials);
        search.shrink(false);
        if (search.trials<maxTrials) search.shrink(true);
        if (!expected.equals(run(search.best)))
            throw new IllegalStateException("Could not reproduce the selected failure on verification");
        return new Result(search.best,search.trials,search.trials==maxTrials);
    }

    private static Failure run(String program) {
        // A candidate can expose formerly unreachable operators. Use a fresh
        // in-memory file store and interpreter, and discard each completed page.
        var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),MAX_BYTES);
        var interpreter=new Interpreter(STEPS,new Java2DFontMetrics(true),MAX_BYTES,STEPS,STEPS,
                new Java2DDctDecoder(),null,files,new Java2DClipPathResolver());
        try {
            interpreter.renderPagesStreaming(program,page->{});
            return null;
        } catch (IllegalArgumentException failure) {
            return Failure.of(failure);
        }
    }

    /** With malformed input or binary payloads, keep the line reduction if lexing fails. */
    private int boundaries(int[] offsets,boolean tokens) {
        int count=1;
        if (tokens) {
            try {
                for (var token:Lexer.scan(best,65_536))
                    if (token.offset()>0) offsets[count++]=token.offset();
            } catch (IllegalArgumentException failure) {
                return 0;
            }
        } else {
            for (int i=0;i<best.length()-1;i++) {
                char c=best.charAt(i);
                if (c=='\n' || c=='\r' && best.charAt(i+1)!='\n') offsets[count++]=i+1;
            }
        }
        offsets[count]=best.length();
        return count;
    }

    // Try removing coarse partitions first. Increase granularity only when
    // every complement fails. Update original byte boundaries after a deletion.
    private void shrink(boolean tokens) {
        int[] offsets=new int[best.length()+1];
        int count=boundaries(offsets,tokens);
        int parts=2;
        while (count>1 && trials<limit) {
            int chunk=(count+parts-1)/parts;
            boolean smaller=false;
            for (int first=0;first<count && trials<limit;first+=chunk) {
                int last=Math.min(count,first+chunk);
                int start=offsets[first],end=offsets[last];
                String candidate=best.substring(0,start)+best.substring(end);
                trials++;
                if (!expected.equals(run(candidate))) continue;
                best=candidate;
                for (int i=last;i<=count;i++) offsets[first+i-last]=offsets[i]-(end-start);
                count-=last-first;
                parts=Math.max(2,parts-1);
                smaller=true;
                break;
            }
            if (!smaller) {
                if (chunk==1) break;
                parts=Math.min(count,parts*2);
            }
        }
    }
}
