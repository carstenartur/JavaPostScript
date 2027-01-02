// SPDX-License-Identifier: MIT
// Copyright (c) 2026-2027 Carsten Hammer
package io.github.carstenartur.postscript.font;

import java.io.IOException;
import io.github.carstenartur.postscript.Interpreter;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** PLRM 2nd ed. §5.6.2 and LanguageLevel 3 supplement table 5.6.
 * JavaPostScript executes only validated numeric callbacks. Never submit the font file itself. */
public final class FontProgram {
    private static void checkSize(String source) throws IOException {
        if (source.length() > 65536) throw new IOException("Font dictionary size");
    }

    private static final Pattern KEY = Pattern.compile("/CDevProc(?=\\s|\\{|$)");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[Ee][+-]?[0-9]+)?");
    private static final java.util.Set<String> OPERATORS = java.util.Set.of(
            "dup", "exch", "pop", "index", "roll", "copy", "count", "clear",
            "add", "sub", "mul", "div", "idiv", "mod", "neg", "abs", "sqrt", "exp", "ln", "log",
            "sin", "cos", "atan", "floor", "ceiling", "round", "truncate", "cvi", "cvr",
            "eq", "ne", "lt", "gt", "le", "ge", "and", "or", "xor", "not", "bitshift", "true", "false",
            "if", "ifelse", "repeat", "for");
    private final String body;
    private FontProgram(String body) { this.body = body; }

    public static FontProgram cDevProc(String header) throws IOException {
        checkSize(header);
        var key = KEY.matcher(header);
        if (!key.find()) return null;
        String suffix = header.substring(key.end()).stripLeading();
        if (key.find() || !suffix.startsWith("{")) throw new IOException("Invalid CDevProc");
        var tokens = Pattern.compile("[{}]|[^\\s{}]+").matcher(suffix);
        tokens.find();
        return new FontProgram(block(tokens, 0, new int[]{512}));
    }

    // Type 1 Font Format §8. Only literal arrays of numeric procedures. Entries 0–3
    // are handled by their standard equivalents, even if a font supplies fallbacks.
    public static Map<Integer,FontProgram> otherSubrs(String dictionary) throws IOException {
        checkSize(dictionary);
        var key = Pattern.compile("/OtherSubrs\\s*\\[").matcher(dictionary);
        if (!key.find()) return Map.of();
        var tokens = Pattern.compile("[{}\\[\\]]|[^\\s{}\\[\\]]+").matcher(dictionary.substring(key.end()));
        var procedures = new HashMap<Integer,FontProgram>();
        int index = 0;
        while (tokens.find()) {
            String op = tokens.group();
            if (op.equals("]")) return Map.copyOf(procedures);
            if (op.equals("bind") || op.equals("executeonly") || op.equals("readonly")) continue;
            if (!op.equals("{") || index >= 64) throw new IOException("Unsupported OtherSubrs array");
            if (index >= 4) procedures.put(index, new FontProgram(block(tokens, 0, new int[]{128})));
            else {
                int depth = 1;
                while (depth > 0 && tokens.find()) {
                    if (tokens.group().equals("{")) depth++;
                    if (tokens.group().equals("}")) depth--;
                }
            }
            index++;
        }
        throw new IOException("Unterminated OtherSubrs");
    }

    // Only the literal tokens below cross the boundary. JavaPostScript owns operator semantics.
    private static String block(java.util.regex.Matcher tokens, int depth, int[] budget) throws IOException {
        if (depth > 8) throw new IOException("CDevProc nesting");
        var code = new StringBuilder();
        while (tokens.find()) {
            String token = tokens.group();
            if (--budget[0] < 0 || token.length() > 64) throw new IOException("CDevProc size");
            if (token.equals("}")) return code.toString();
            if (token.equals("{")) code.append("{ ").append(block(tokens, depth+1, budget)).append("} ");
            else {
                appendNumeric(code, token);
            }
        }
        throw new IOException("Unterminated CDevProc");
    }

    private static void appendNumeric(StringBuilder code, String token) throws IOException {
        if (!OPERATORS.contains(token)) {
            if (!NUMBER.matcher(token).matches()) throw new IOException("Unsupported font operator");
            checked(Double.parseDouble(token));
        }
        // PLRM §8.2 copy also mutates composites. Only permit the numeric stack form.
        code.append(token.equals("copy") ? "0 add copy" : token).append(' ');
    }

    // w0x w0y llx lly urx ury w1x w1y vx vy CID -> ten setcachedevice2 operands.
    public double[] metrics(double... inputs) throws IOException {
        if (inputs.length != 11) throw new IOException("CDevProc arguments");
        double[] values = evaluate(inputs);
        if (values.length != 10) throw new IOException("CDevProc result count");
        return values;
    }

    public double[] evaluate(double[] inputs) throws IOException {
        if (inputs.length > 64) throw new IOException("Font input limit");
        var code = new StringBuilder();
        for (double input : inputs) {
            checked(input);
            if (isInteger(input)) code.append((int)input);
            else code.append(input);
            code.append(' ');
        }
        List<Object> stack = execute(code.append(body).toString(), 2048);
        if (stack.size() > 64) throw new IOException("Font callback result limit");
        var output = new double[stack.size()];
        for (int i = 0; i < output.length; i++) output[i] = number(stack.get(i));
        return output;
    }

    // Interpreter(int) starts with fresh state, no host filesystem, fonts or device services supplied.
    private static List<Object> execute(String validated, int limit) throws IOException {
        try {
            return new Interpreter(limit).executeObjects(validated);
        } catch (RuntimeException error) {
            throw new IOException("Invalid PostScript font data", error);
        }
    }

    private static double number(Object value) throws IOException {
        if (!(value instanceof Number n)) throw new IOException("Expected numeric font operand");
        return checked(n.doubleValue());
    }

    // PLRM §3.3.2. Preserve integers exactly, including either sign of zero.
    private static boolean isInteger(double value) {
        return Double.compare(Math.abs(value), Math.abs((int)value)) == 0;
    }

    private static double checked(double x) throws IOException {
        if (!Double.isFinite(x) || Math.abs(x) > Integer.MAX_VALUE) throw new IOException("CDevProc range");
        return x;
    }

    /** PLRM 3rd ed. §5.9.2, fig. 5.7. Coordinates are in character space. */
    public record Metric(double wx, double wy, double vx, double vy) {}
    public record Table(Map<Integer,Metric> entries, boolean computed) {
        public Table { entries = Map.copyOf(entries); }
    }

    private static final Pattern METRICS = Pattern.compile("/Metrics2(?=\\s|<|$)");
    private static final Pattern TOKEN = Pattern.compile("\\G\\s*(<<|>>|[{}\\[\\]]|[^\\s<>\\[\\]{}]++)");

    /** Read one literal or generated CID table. Only the initializer crosses into the VM.
     * PLRM §§3.5, 3.8, 5.9.2 and §8.2 (begin, def, for, put, forall). */
    public static Table metrics2(String header, int count) throws IOException {
        checkSize(header);
        if (count < 1 || count > 65536) throw new IOException("CIDCount");
        var key = METRICS.matcher(header);
        if (!key.find()) return new Table(Map.of(), false);
        var tokens = TOKEN.matcher(header).region(key.end(), header.length());
        if (key.find()) throw new IOException("Duplicate Metrics2");
        String first = next(tokens);
        boolean literal = first.equals("<<");
        if (!literal && (!first.matches("[0-9]{1,6}") || Integer.parseInt(first) > 65536
                || !next(tokens).equals("dict"))) throw new IOException("Metrics2 dictionary");
        String token = next(tokens);
        boolean duplicate = !literal && token.equals("dup");
        if (duplicate) token = next(tokens);
        boolean begin = duplicate && token.equals("begin");
        if (begin) token = next(tokens);
        var code = new StringBuilder(literal ? "" : begin ? "0 dict begin " : "0 dict ");
        if (duplicate && !begin) code.append("dup ");
        int depth = 0;
        boolean computed = false;
        String stop = literal ? ">>" : begin ? "end" : "def";
        for (int n = 0; !token.equals(stop); n++, token = next(tokens)) {
            if (n >= 65536) throw new IOException("Metrics2 token limit");
            if (token.equals("{")) depth++;
            if (token.equals("}")) depth--;
            if (depth < 0 || depth > 8)
                throw new IOException("Metrics2 nesting");
            if ("[]{}".contains(token)) code.append(token).append(' ');
            else if (begin && token.equals("def")) {
                // Check the numeric key before insertion, including collisions across iterations.
                code.append("1 index 0 add currentdict exch known { 0 0 div } if def ");
            } else if (!literal && !begin && token.equals("put")) {
                code.append("2 index 2 index 0 add known { 0 0 div } if put ");
            } else {
                if (!token.equals("dup") && OPERATORS.contains(token)) computed = true;
                appendNumeric(code, token);
            }
        }
        if (depth != 0) throw new IOException("Unclosed Metrics2 procedure");
        if (!literal) {
            if (begin) code.append("currentdict end ");
            code.append("count 1 ne { 0 0 div } if dup type /dicttype ne { 0 0 div } if ");
            code.append("{} forall ");
        }
        var stack = execute(code.toString(), 131072);
        if (stack.size() % 2 != 0 || stack.size()/2 > count) throw new IOException("Metrics2 size");
        var entries = new HashMap<Integer,Metric>();
        for (int i = 0; i < stack.size(); i += 2) {
            double id = number(stack.get(i));
            if (id < 0 || id >= count || !isInteger(id) || entries.containsKey((int)id))
                throw new IOException("Invalid or duplicate Metrics2 CID");
            if (!(stack.get(i+1) instanceof List<?> v) || v.size() != 4) throw new IOException("Metrics2 array");
            entries.put((int)id, new Metric(number(v.get(0)), number(v.get(1)), number(v.get(2)), number(v.get(3))));
        }
        return new Table(entries, computed);
    }

    private static String next(java.util.regex.Matcher tokens) throws IOException {
        if (!tokens.find() || tokens.end(1) - tokens.start(1) > 64) throw new IOException("Truncated Metrics2");
        return tokens.group(1);
    }
}
