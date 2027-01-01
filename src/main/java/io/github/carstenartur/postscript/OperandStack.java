package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.ExecutionOverride;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Null reference denotes a numeric slot. All other slots hold non-null objects.
 *
 * PLRM §§3.4, 3.5.2 and 3.6.1 specify operand order and stack operations. The split numeric
 * storage is internal to this implementation.
 */
final class OperandStack {
    private final int hardLimit;
    private int limit;
    private double[] numbers;
    private Object[] references;
    private int size;
    private OperandTrace trace;
    OperandTrace track(){
        if(trace==null)trace=new OperandTrace(this);
        return trace;
    }
    OperandTrace trace(){return trace;}
    OperandStack(int limit) {
        this.limit=limit;hardLimit=limit;
        int capacity=Math.min(32,limit);
        numbers=new double[capacity];references=new Object[capacity];
    }
    int limit(){return limit;}
    void limit(int value){if(value<1||value>hardLimit||value<size)throw new IllegalArgumentException("rangecheck");limit=value;}
    int size() {return size;}
    boolean isEmpty() {return size==0;}
    private void reserve() {
        if(size>=limit) throw new IllegalArgumentException("stackoverflow");
        if(size==numbers.length) {
            int n=(int)Math.min(limit,Math.max((long)size+1,(long)size*2));
            numbers=Arrays.copyOf(numbers,n);references=Arrays.copyOf(references,n);
        }
    }
    void push(double value) {
        reserve();numbers[size]=value;references[size++]=null;
        if(trace!=null)trace.pushed(null);
    }
    void push(Object value) {
        if(value instanceof Double n) {push(n.doubleValue());return;}
        reserve();references[size]=java.util.Objects.requireNonNull(value);size++;
        if(trace!=null)trace.pushed(value);
    }
    private void require(int n) {
        if(size<n) throw new IllegalArgumentException("stackunderflow");
    }
    Object inspect(int depth) {
        require(depth+1);
        return valueAt(size-1-depth);
    }
    Object peek() {
        require(1);return valueAt(size-1);
    }
    // Reuse boxed byte codes and small signed operands when crossing the object API.
    // Preserve negative zero, which must not become the cached positive zero.
    private static final Double[] COMMON=new Double[384];
    static {
        for(int i=0;i<COMMON.length;i++)COMMON[i]=Double.valueOf(i-128);
    }
    private static Double boxed(double n){
        int i=(int)n;
        if(i>=-128&&i<256&&Double.compare(n,i)==0)return COMMON[i+128];
        return Double.valueOf(n);
    }
    private Object valueAt(int i) {
        return references[i]==null?boxed(numbers[i]):references[i];
    }
    Object pop() {
        require(1);Object value=valueAt(--size);references[size]=null;
        if(trace!=null)trace.removed(size);
        return value;
    }
    boolean realAtDepth(int depth){
        require(depth+1);
        int i=size-1-depth;
        if(references[i]==null)return !PsNumbers.integerRange(numbers[i]);
        Object value=ExecutionOverride.data(references[i]);
        return value instanceof PsNumbers.WholeReal||value instanceof Double d&&!PsNumbers.integerRange(d);
    }
    void pushReal(double value){
        if(PsNumbers.integerRange(value))push(new PsNumbers.WholeReal(value));
        else push(value);
    }
    double popNumber() {
        require(1);
        if(references[size-1]==null){
            --size;
            if(trace!=null)trace.removed(size);
            return numbers[size];
        }
        Object value=ExecutionOverride.data(references[size-1]);
        if(value instanceof PsNumbers.WholeReal real){discard();return real.value();}
        if(value instanceof Double number){discard();return number;}
        throw new IllegalArgumentException("typecheck");
    }
    void discard() {
        require(1);references[--size]=null;
        if(trace!=null)trace.removed(size);
    }
    void duplicate() {
        require(1);copySlot(size-1);
    }
    private void copySlot(int source){
        reserve();
        if(trace!=null)trace.copied(source);
        numbers[size]=numbers[source];references[size]=references[source];size++;
    }
    void exchange() {
        require(2);swap(size-1,size-2);
    }
    private void swap(int a,int b){
        if(trace!=null)trace.swapped(a,b);
        double n=numbers[a];numbers[a]=numbers[b];numbers[b]=n;
        Object o=references[a];references[a]=references[b];references[b]=o;
    }
    void index(int depth) {
        require(depth+1);
        copySlot(size-1-depth);
    }
    void copy(int count) {
        require(count);
        if(count>limit-size) throw new IllegalArgumentException("stackoverflow");
        int start=size-count;
        for(int i=0;i<count;i++)copySlot(start+i);
    }
    void roll(int count,int shift) {
        require(count);
        if(count==0) return;
        int n=Math.floorMod(shift,count);
        if(n==0) return;
        reverse(size-count,size-1);
        reverse(size-count,size-count+n-1);
        reverse(size-count+n,size-1);
    }
    private void reverse(int a,int b) {
        while(a<b)swap(a++,b--);
    }
    int countToMark(Object mark) {
        for(int i=size-1;i>=0;i--) if(ExecutionOverride.data(references[i])==mark) return size-1-i;
        throw new IllegalArgumentException("unmatchedmark");
    }
    void clear() {
        if(trace!=null)trace.cleared();
        Arrays.fill(references,0,size,null);size=0;
    }
    void validateLifetime(VmObjectLifetime lifetime,long checkpoint,Object boundary,Runnable tick){
        for(int i=0;i<size;i++){
            tick.run();
            Object reference=references[i];
            if(reference!=null&&reference!=boundary&&lifetime.newerThan(checkpoint,reference))
                throw new IllegalArgumentException("invalidrestore");
        }
    }
    List<Object> snapshot() {
        var result=new ArrayList<Object>(size);
        for(int i=0;i<size;i++) result.add(valueAt(i));
        return List.copyOf(result);
    }
}
