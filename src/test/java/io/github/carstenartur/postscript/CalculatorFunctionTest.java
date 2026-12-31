package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.CalculatorFunction.Block;
import io.github.carstenartur.postscript.CalculatorFunction.Instruction;
import io.github.carstenartur.postscript.CalculatorFunction.Literal;
import io.github.carstenartur.postscript.CalculatorFunction.Operator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static io.github.carstenartur.postscript.CalculatorFunction.Operator.*;
import static org.junit.jupiter.api.Assertions.*;

class CalculatorFunctionTest {
    private static final List<Double> RANGE=List.of(-1e12,1e12);

    private static Literal n(double x){return new Literal(x);}
    private static Block block(Instruction... code){return new Block(List.of(code));}
    private static CalculatorFunction function(Instruction... code){
        return new CalculatorFunction(RANGE,RANGE,block(code));
    }
    private static void rejects(String message,Instruction... code){
        var error=assertThrows(IllegalArgumentException.class,()->function(code).component(0,0));
        assertTrue(error.getMessage().contains(message),error::getMessage);
    }

    @ParameterizedTest
    @CsvSource({"abs,-3,3","neg,3,-3","ceiling,-2.8,-2","floor,-2.2,-3","round,-2.5,-2","round,0.49999999999999994,0",
            "truncate,-2.8,-2","truncate,2.8,2","cvi,1.9,1","cvr,2,2","cos,180,-1",
            "sin,90,1","ln,1,0","log,100,2","sqrt,81,9","not,3,-4"})
    void unary(String op,double input,double expected){
        assertEquals(expected,function(Operator.named(op)).component(input,0),1e-12);
    }

    @ParameterizedTest
    @CsvSource({"add,4,2,6","sub,4,2,2","mul,4,2,8","div,9,2,4.5","exp,2,5,32",
            "atan,1,0,90","atan,-1,0,270","idiv,-9,2,-4","mod,-9,2,-1",
            "and,5,3,1","or,5,3,7","xor,5,3,6","bitshift,1,3,8","bitshift,-1,-1,2147483647",
            "bitshift,4,32,0","bitshift,4,-32,0"})
    void binary(String op,double left,double right,double expected){
        assertEquals(expected,function(n(right),Operator.named(op)).component(left,0),1e-12);
    }

    @ParameterizedTest
    @CsvSource({"ge,1,1,1","gt,1,1,0","lt,2,3,1","le,2,1,0","eq,5,5,1","ne,5,5,0"})
    void compareAndSelect(String op,double a,double b,int expected){
        var fn=function(n(b),Operator.named(op),block(n(1)),block(n(0)),IFELSE);
        assertEquals(expected,fn.component(a,0));
    }

    @Test void logicAndBranching(){
        assertEquals(7,function(TRUE,FALSE,OR,block(n(2),ADD),IF).component(5,0));
        assertEquals(5,function(FALSE,TRUE,AND,block(POP),IF).component(5,0));
        assertEquals(5,function(TRUE,TRUE,XOR,NOT,block(n(3),ADD),IF).component(2,0));
        assertEquals(9,function(TRUE,FALSE,NE,block(n(3),MUL),IF).component(3,0));
    }

    @Test void stackOrder(){
        assertEquals(8,function(DUP,ADD).component(4,0));
        assertEquals(-2,function(n(3),EXCH,SUB).component(5,0));
        assertEquals(6,function(n(1),COPY,ADD).component(3,0));
        assertEquals(6,function(n(2),n(1),INDEX,ADD,ADD).component(2,0));
        assertEquals(3,function(n(2),n(3),n(3),n(-1),ROLL,POP,EXCH,POP).component(1,0));
        assertEquals(4,function(n(0),n(1),ROLL).component(4,0));
    }

    @Test void domainAndOutputClipping(){
        var fn=new CalculatorFunction(List.of(0d,1d,0d,2d),List.of(0d,2d),block(ADD));
        assertEquals(2,fn.component(7,7,0));
        assertArrayEquals(new double[]{1.5},fn.evaluate(new double[]{-5,1.5}));
        assertThrows(IllegalArgumentException.class,()->fn.evaluate(new double[1]));
        assertThrows(IllegalArgumentException.class,()->function(DUP).evaluate(new double[]{1}));
        assertEquals("{ add }",fn.pdfProgram());
        assertThrows(IllegalArgumentException.class,()->Operator.named("ADD"));
    }

    @Test void arithmeticErrors(){
        rejects("undefinedresult",n(0),DIV);
        rejects("undefinedresult",n(0),ATAN);
        rejects("undefinedresult",n(0),MOD);
        rejects("undefinedresult",POP,n(Integer.MIN_VALUE),n(-1),IDIV);
        rejects("undefinedresult",n(1),SUB,SQRT);
        rejects("rangecheck",POP,n(3e9),CVI);
        rejects("rangecheck",n(1.5),MOD);
        rejects("rangecheck",n(-3e9),IDIV);
        rejects("typecheck",FALSE,ADD);
        rejects("typecheck",block(POP),IF);
        rejects("typecheck",TRUE,n(0),IF);
    }

    @Test void stackLimitsAndBadCounts(){
        rejects("stackunderflow",POP,POP);
        rejects("rangecheck",n(-1),INDEX);
        rejects("rangecheck",n(1),INDEX);
        rejects("rangecheck",n(-1),COPY);
        rejects("rangecheck",n(2),COPY);
        rejects("rangecheck",n(-1),n(0),ROLL);
        rejects("rangecheck",n(2),n(0),ROLL);
        rejects("calculator output",DUP);
        rejects("limitcheck: calculator stack",Collections.nCopies(64,DUP).toArray(Instruction[]::new));
    }

    @Test void workAndRecursionLimits(){
        var ops=new ArrayList<Instruction>();
        for(int i=0;i<64;i++){ops.add(DUP);ops.add(POP);}
        assertEquals(7,function(ops.toArray(Instruction[]::new)).component(7,0));
        ops.add(NEG);
        rejects("limitcheck: calculator work",ops.toArray(Instruction[]::new));
        Block nested=block();
        for(int i=0;i<8;i++)nested=block(TRUE,nested,IF);
        rejects("limitcheck: calculator recursion",TRUE,nested,IF);
    }
}
