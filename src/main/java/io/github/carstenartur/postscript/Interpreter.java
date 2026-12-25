package io.github.carstenartur.postscript;

import java.util.*;

/** Experimental bounded interpreter for a small numeric PostScript subset. */
public final class Interpreter {
    private final Deque<Double> stack = new ArrayDeque<>();
    private final int limit;
    public Interpreter(int limit) {
        if (limit <= 0) throw new IllegalArgumentException("limit");
        this.limit = limit;
    }
    public List<Double> execute(String source) {
        Objects.requireNonNull(source);
        if (source.length() > 1_000_000) throw new IllegalArgumentException("input limit");
        stack.clear();
        for (Lexer.Token lexeme : Lexer.scan(source, limit)) {
            if (lexeme.kind() != Lexer.Kind.NUMBER && lexeme.kind() != Lexer.Kind.NAME)
                throw new IllegalArgumentException("unsupported token at " + lexeme.offset());
            String token = lexeme.text();
            switch (token) {
                case "add" -> binary((a,b) -> a+b);
                case "sub" -> binary((a,b) -> a-b);
                case "mul" -> binary((a,b) -> a*b);
                case "div" -> binary((a,b) -> a/b);
                case "neg" -> { require(1); push(-stack.pop()); }
                case "dup" -> { require(1); push(stack.peek()); }
                case "exch" -> { require(2); double b=stack.pop(), a=stack.pop(); push(b); push(a); }
                case "pop" -> { require(1); stack.pop(); }
                case "clear" -> stack.clear();
                default -> {
                    if (!token.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?"))
                        throw new IllegalArgumentException("unsupported token: " + token);
                    push(Double.parseDouble(token));
                }
            }
        }
        return List.copyOf(stack.reversed());
    }
    private void require(int n) {
        if (stack.size() < n) throw new IllegalArgumentException("stackunderflow");
    }
    private void push(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("undefinedresult");
        if (stack.size() >= limit) throw new IllegalArgumentException("stackoverflow");
        stack.push(value);
    }
    private void binary(java.util.function.DoubleBinaryOperator op) {
        require(2);
        double b=stack.pop(), a=stack.pop();
        push(op.applyAsDouble(a,b));
    }
}
