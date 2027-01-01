package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Locale;

/**
 * Isolated, bounded PDF/PostScript Type 4 calculator, with no dictionaries,
 * files, graphics, arbitrary name lookup or looping operators.
 *
 * ISO 32000-1:2008 §7.10.5, Table 42 defines the PDF operator subset. PLRM §3.10 supplies the
 * function conventions. The local extensions for tint procedures stay inside the interpreter.
 */
public record CalculatorFunction(List<Double> domain,List<Double> range,Block body) implements ContinuousShading.Function {
    public sealed interface Instruction permits Literal,Block,Operator,PointAccess,Table,ArrayOp {}
    // PostScript tint procedures can use small local arrays and frozen numeric tables.
    // These are never emitted as PDF calculator operators.
    record Table(List<Double> samples) implements Instruction {
        Table {samples=List.copyOf(samples);}
    }
    enum ArrayOp implements Instruction { ARRAY, GET, PUT }
    enum PointAccess implements Instruction { GET }
    static double adapt(Block block,double[][] points,double value){
        var stack=new Stack();
        for(double[] point:points)stack.push(point);
        stack.push(value);
        stack.run(block,0);
        if(stack.size!=1)throw new IllegalArgumentException("rangecheck: TransformPQR output");
        return stack.num();
    }
    public record Literal(double value) implements Instruction {}
    public record Block(List<Instruction> instructions) implements Instruction {
        public Block {instructions=List.copyOf(instructions);}
    }
    public enum Operator implements Instruction {
        ABS,ADD,ATAN,CEILING,COS,CVI,CVR,DIV,EXP,FLOOR,IDIV,LN,LOG,MOD,MUL,NEG,ROUND,SIN,SQRT,SUB,TRUNCATE,
        AND,BITSHIFT,EQ,FALSE,GE,GT,LE,LT,NE,NOT,OR,TRUE,XOR,IF,IFELSE,COPY,DUP,EXCH,INDEX,POP,ROLL;
        static Operator named(String name){
            try{var op=valueOf(name.toUpperCase(Locale.ROOT));if(!op.name().toLowerCase(Locale.ROOT).equals(name))throw new IllegalArgumentException();return op;}
            catch(IllegalArgumentException ex){throw new IllegalArgumentException("unsupported: calculator operator "+name);}
        }
    }
    public CalculatorFunction {domain=List.copyOf(domain);range=List.copyOf(range);}
    @Override public double component(double input,int channel){return eval(input,0,channel);}
    @Override public double component(double x,double y,int channel){return eval(x,y,channel);}
    private double eval(double x,double y,int channel){
        var stack=new Stack();stack.push(Math.clamp(x,domain.get(0),domain.get(1)));
        if(domain.size()==4)stack.push(Math.clamp(y,domain.get(2),domain.get(3)));
        stack.run(body,0);if(stack.size!=range.size()/2)throw new IllegalArgumentException("rangecheck: calculator output");
        return bounded(number(stack.values[channel]),channel);
    }
    /** Evaluate an isolated tint transform with any bounded number of input components. */
    double[] evaluate(double[] inputs){
        if(inputs.length*2!=domain.size()||inputs.length>32)throw new IllegalArgumentException("rangecheck: calculator input");
        var stack=new Stack();for(int i=0;i<inputs.length;i++)stack.push(Math.clamp(inputs[i],domain.get(2*i),domain.get(2*i+1)));
        stack.run(body,0);if(stack.size!=range.size()/2)throw new IllegalArgumentException("rangecheck: calculator output");
        double[] result=new double[stack.size];for(int i=0;i<result.length;i++)result[i]=bounded(number(stack.values[i]),i);return result;
    }
    @Override public int estimate(){return count(body);}
    private static int count(Block block){int n=block.instructions.size();for(var item:block.instructions)if(item instanceof Block child)n+=count(child);return Math.max(1,n);}
    /** Serialize only already validated calculator instructions; never source from arbitrary executable PostScript. */
    public String pdfProgram(){var out=new StringBuilder();write(body,out);return out.toString();}
    private static void write(Block block,StringBuilder out){
        out.append("{ ");
        for(var instruction:block.instructions)switch(instruction){
            case Literal n->out.append(java.math.BigDecimal.valueOf(n.value).stripTrailingZeros().toPlainString()).append(' ');
            case Table ignored->throw new IllegalArgumentException("unsupported: PostScript tint table in PDF Type 4");
            case ArrayOp ignored->throw new IllegalArgumentException("unsupported: PostScript tint arrays in PDF Type 4");
            case PointAccess ignored->throw new IllegalArgumentException("PQR access outside color adaptation");
            case Operator op->out.append(op.name().toLowerCase(Locale.ROOT)).append(' ');
            case Block child->{write(child,out);out.append(' ');}
        }
        out.append('}');
    }
    private static double number(Object o){if(o instanceof Double d)return d;throw new IllegalArgumentException("typecheck: calculator");}
    private static int integer(Object o){double d=number(o);if(!PsNumbers.integral(d)||d<Integer.MIN_VALUE||d>Integer.MAX_VALUE)throw new IllegalArgumentException("rangecheck: calculator integer");return (int)d;}
    private static boolean bool(Object o){if(o instanceof Boolean b)return b;throw new IllegalArgumentException("typecheck: calculator boolean");}
    private static Block block(Object o){if(o instanceof Block b)return b;throw new IllegalArgumentException("typecheck: calculator procedure");}
    private static final class Stack {
        final Object[] values=new Object[64];int size,work;
        int maximumWork=128;
        void push(Object o){
            if(size==values.length)throw new IllegalArgumentException("limitcheck: calculator stack");
            if(o instanceof Double d&&!Double.isFinite(d))throw new IllegalArgumentException("undefinedresult: calculator");
            values[size++]=o;
        }
        Object pop(){if(size==0)throw new IllegalArgumentException("stackunderflow: calculator");var o=values[--size];values[size]=null;return o;}
        double num(){return number(pop());}
        int intValue(){return integer(pop());}
        Object at(int i){if(i<0||i>=size)throw new IllegalArgumentException("rangecheck: calculator stack");return values[size-1-i];}
        void run(Block body,int depth){
            if(depth>8)throw new IllegalArgumentException("limitcheck: calculator recursion");
            for(var instruction:body.instructions){
                if(++work>maximumWork)throw new IllegalArgumentException("limitcheck: calculator work");
                switch(instruction){
                    case Table table->push(table);
                    case ArrayOp op->{maximumWork=256;array(op);}
                    case Literal n->push(n.value);
                    case Block b->push(b);
                    case PointAccess ignored->{
                        int index=intValue();
                        if(!(pop() instanceof double[] point))throw new IllegalArgumentException("typecheck: PQR point");
                        if(index<0||index>=point.length)throw new IllegalArgumentException("rangecheck: PQR point");
                        push(point[index]);
                    }
                    case Operator op->execute(op,depth);
                }
            }
        }
        private void array(ArrayOp op){
            if(op==ArrayOp.ARRAY){
                int length=intValue();
                if(length<0||length>32)throw new IllegalArgumentException("rangecheck: calculator array");
                push(new Double[length]);return;
            }
            Double value=op==ArrayOp.PUT?num():null;
            int index=intValue();
            Object target=pop();
            if(target instanceof Table table&&op==ArrayOp.GET){
                if(index<0||index>=table.samples.size())throw new IllegalArgumentException("rangecheck: table index");
                push(table.samples.get(index));return;
            }
            if(!(target instanceof Double[] cells))throw new IllegalArgumentException("typecheck: calculator array");
            if(index<0||index>=cells.length)throw new IllegalArgumentException("rangecheck: calculator index");
            if(op==ArrayOp.PUT)cells[index]=value;
            else push(number(cells[index]));
        }
        private void execute(Operator op,int depth){
            switch(op){
                case ABS->push(Math.abs(num()));case NEG->push(-num());
                case CEILING->push(Math.ceil(num()));case FLOOR->push(Math.floor(num()));
                case ROUND->push(PsNumbers.round(num()));case TRUNCATE-> {double a=num();push(a<0?Math.ceil(a):Math.floor(a));}
                case CVI->{double a=num();if(a<Integer.MIN_VALUE||a>Integer.MAX_VALUE)throw new IllegalArgumentException("rangecheck: calculator cvi");push((double)(int)a);}
                case CVR->push(num());
                case COS->push(Math.cos(Math.toRadians(num())));case SIN->push(Math.sin(Math.toRadians(num())));
                case LN->push(Math.log(num()));case LOG->push(Math.log10(num()));case SQRT->push(Math.sqrt(num()));
                case ADD,SUB,MUL,DIV,EXP,ATAN->{double b=num(),a=num();push(switch(op){case ADD->a+b;case SUB->a-b;case MUL->a*b;case DIV->a/b;case EXP->Math.pow(a,b);case ATAN->{if(a==0&&b==0)throw new IllegalArgumentException("undefinedresult: calculator atan");double deg=Math.toDegrees(Math.atan2(a,b));yield deg<0?deg+360:deg;}default->throw new IllegalStateException();});}
                case IDIV,MOD->{int b=intValue(),a=intValue();if(b==0||a==Integer.MIN_VALUE&&b==-1&&op==Operator.IDIV)throw new IllegalArgumentException("undefinedresult: calculator division");push((double)(op==Operator.IDIV?a/b:a%b));}
                case BITSHIFT->{int b=intValue(),a=intValue();push((double)(b>=32||b<=-32?0:b>=0?a<<b:a>>>-b));}
                case TRUE->push(true);case FALSE->push(false);
                case EQ,NE->{Object b=pop(),a=pop();boolean equal=a instanceof Double x&&b instanceof Double y?PsNumbers.equal(x,y):a.equals(b);push(op==Operator.EQ?equal:!equal);}
                case GE,GT,LE,LT->{double b=num(),a=num();push(switch(op){case GE->a>=b;case GT->a>b;case LE->a<=b;case LT->a<b;default->throw new IllegalStateException();});}
                case NOT->{Object a=pop();if(a instanceof Boolean b)push(!b);else push((double)~integer(a));}
                case AND,OR,XOR->{Object b=pop(),a=pop();if(a instanceof Boolean x&&b instanceof Boolean y)push(op==Operator.AND?x&&y:op==Operator.OR?x||y:x^y);else {int x=integer(a),y=integer(b);push((double)(op==Operator.AND?x&y:op==Operator.OR?x|y:x^y));}}
                case DUP->push(at(0));case EXCH->{Object b=pop(),a=pop();push(b);push(a);}
                case POP->pop();case INDEX->{int i=intValue();push(at(i));}
                case COPY->{int n=intValue();if(n<0||n>size||n>values.length-size)throw new IllegalArgumentException("rangecheck: calculator copy");int from=size-n;for(int i=0;i<n;i++)push(values[from+i]);}
                case ROLL->{int j=intValue(),n=intValue();if(n<0||n>size)throw new IllegalArgumentException("rangecheck: calculator roll");if(n>0){j=Math.floorMod(j,n);Object[] temp=java.util.Arrays.copyOfRange(values,size-n,size);for(int i=0;i<n;i++)values[size-n+(i+j)%n]=temp[i];}}
                case IF->{Block b=block(pop());if(bool(pop()))run(b,depth+1);}
                case IFELSE->{Block b=block(pop()),a=block(pop());run(bool(pop())?a:b,depth+1);}
            }
        }
    }
}
