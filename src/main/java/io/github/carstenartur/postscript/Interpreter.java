package io.github.carstenartur.postscript;

import java.util.*;
import java.util.function.DoubleBinaryOperator;

/** Bounded experimental interpreter. Each execution starts with fresh state. */
public final class Interpreter {
    public record Name(String text) {}
    public record Procedure(List<Object> body) {
        public Procedure { body = List.copyOf(body); }
    }
    private record Command(String text) {}
    private final int limit;
    public Interpreter(int limit) {
        if (limit <= 0) throw new IllegalArgumentException("limit");
        this.limit = limit;
    }
    public List<Double> execute(String source) {
        return executeObjects(source).stream().map(Interpreter::number).toList();
    }
    public List<Object> executeObjects(String source) {
        var tokens = Lexer.scan(source, limit);
        var frames = new ArrayDeque<List<Object>>();
        frames.push(new ArrayList<>());
        for (var token : tokens) {
            switch (token.kind()) {
                case NUMBER -> frames.peek().add(finite(Double.parseDouble(token.text())));
                case NAME -> frames.peek().add(new Command(token.text()));
                case LITERAL_NAME -> frames.peek().add(new Name(token.text()));
                case STRING -> frames.peek().add(token.text());
                case DELIMITER -> {
                    if (token.text().equals("{")) {
                        if (frames.size() >= 128) throw error("syntax nesting limit");
                        frames.push(new ArrayList<>());
                    } else if (token.text().equals("}") && frames.size() > 1) {
                        var proc = new Procedure(frames.pop());
                        frames.peek().add(proc);
                    } else throw error("unsupported delimiter: " + token.text());
                }
            }
        }
        if (frames.size() != 1) throw error("unclosed procedure");
        var state = new State();
        state.run(frames.pop(), 0);
        return List.copyOf(state.stack.reversed());
    }
    private static IllegalArgumentException error(String message) { return new IllegalArgumentException(message); }
    private static double finite(double n) {
        if (!Double.isFinite(n)) throw error("undefinedresult");
        return n;
    }
    private static double number(Object o) {
        if (o instanceof Double n) return n;
        throw error("typecheck");
    }
    private static boolean bool(Object o) {
        if (o instanceof Boolean b) return b;
        throw error("typecheck");
    }
    private static Procedure procedure(Object o) {
        if (o instanceof Procedure p) return p;
        throw error("typecheck");
    }
    private final class State {
        final Deque<Object> stack = new ArrayDeque<>();
        final Map<String,Object> names = new HashMap<>();
        int remaining = limit;
        void tick() { if (remaining-- <= 0) throw error("execution limit"); }
        void push(Object o) {
            if (stack.size() >= limit) throw error("stackoverflow");
            stack.push(o);
        }
        Object pop() {
            if (stack.isEmpty()) throw error("stackunderflow");
            return stack.pop();
        }
        void binary(DoubleBinaryOperator op) {
            double b=number(pop()), a=number(pop());
            push(finite(op.applyAsDouble(a,b)));
        }
        void run(List<Object> body, int depth) {
            if (depth >= 128) throw error("execution nesting limit");
            for (Object item : body) {
                tick();
                if (item instanceof Command c) command(c.text(),depth);
                else push(item);
            }
        }
        void command(String name,int depth) {
            if (names.containsKey(name)) {
                Object value=names.get(name);
                if (value instanceof Procedure p) run(p.body(),depth+1);
                else push(value);
                return;
            }
            switch(name) {
                case "add" -> binary((a,b)->a+b);
                case "sub" -> binary((a,b)->a-b);
                case "mul" -> binary((a,b)->a*b);
                case "div" -> binary((a,b)->a/b);
                case "neg" -> push(finite(-number(pop())));
                case "dup" -> { Object o=pop(); push(o); push(o); }
                case "exch" -> { Object b=pop(),a=pop(); push(b); push(a); }
                case "pop" -> pop();
                case "clear" -> stack.clear();
                case "true" -> push(true);
                case "false" -> push(false);
                case "eq" -> { Object b=pop(),a=pop(); push(a.equals(b)); }
                case "lt" -> { double b=number(pop()),a=number(pop()); push(a<b); }
                case "gt" -> { double b=number(pop()),a=number(pop()); push(a>b); }
                case "def" -> {
                    Object value=pop();
                    if (!(pop() instanceof Name n)) throw error("typecheck");
                    names.put(n.text(),value);
                }
                case "exec" -> run(procedure(pop()).body(),depth+1);
                case "if" -> {
                    Procedure p=procedure(pop());
                    if (bool(pop())) run(p.body(),depth+1);
                }
                case "ifelse" -> {
                    Procedure no=procedure(pop()),yes=procedure(pop());
                    run((bool(pop())?yes:no).body(),depth+1);
                }
                case "repeat" -> {
                    Procedure p=procedure(pop());
                    double count=number(pop());
                    if (count<0 || count!=Math.rint(count) || count>Integer.MAX_VALUE) throw error("rangecheck");
                    for (int i=0;i<(int)count;i++) { tick(); run(p.body(),depth+1); }
                }
                default -> throw error("undefined: "+name);
            }
        }
    }
}
