// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Command;
import io.github.carstenartur.postscript.Interpreter.Procedure;
import io.github.carstenartur.postscript.Interpreter.State;
import io.github.carstenartur.postscript.OperandTrace.Entry;
import io.github.carstenartur.postscript.OperandTrace.Snapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic cases for the stack operators and shared views in PLRM §§3.4, 3.6.1 and 8.2. */
class OperandTraceTest {
    private final State vm=new Interpreter(100000).new State();
    private final OperandStack stack=vm.stack;
    private final OperandTrace trace=stack.track();

    private Snapshot snapshot(){
        return trace.snapshot(vm::typeName,vm::typeName,vm.noAccessObjects::contains);
    }
    private List<Integer> ids(){
        return snapshot().entries().stream().map(Entry::id).toList();
    }
    private void run(int step,int offset,Object item){
        trace.begin(step,offset);
        vm.runSingle(item instanceof String name?Command.of(name):item,0);
    }

    @Test void exchangesIdenticalNumbersAndTracksConsumedInputs(){
        run(0,0,12d);
        run(1,3,12d);
        Snapshot before=snapshot();
        assertEquals(List.of(2,1),ids());
        run(2,6,"exch");
        assertEquals(List.of(12d,12d),stack.snapshot());
        assertEquals(List.of(1,2),ids());
        assertEquals(before.entries().getLast(),snapshot().entries().getFirst());
        assertTrue(snapshot().consumed().isEmpty());
        run(3,11,"mul");
        Snapshot product=snapshot();
        assertEquals(List.of(1,2),product.consumed());
        assertEquals(new Entry(3,3,11,"integertype","integertype",0,0,-1,-1,List.of(1,2)),
                product.entries().getFirst());
        assertEquals(144d,stack.peek());
        run(4,15,2d);
        run(5,17,"div");
        assertEquals("realtype",snapshot().entries().getFirst().type());
        assertEquals(List.of(4,3),snapshot().consumed());
        assertEquals(List.of(1,2),product.consumed());
        assertThrows(UnsupportedOperationException.class,product.entries()::clear);
        assertThrows(UnsupportedOperationException.class,product.entries().getFirst().parents()::clear);
        assertThrows(UnsupportedOperationException.class,product.consumed()::clear);
    }

    @Test void dupIndexAndStackCopyCreateNewOccurrences(){
        run(0,0,7d);
        run(1,2,"dup");
        assertEquals(List.of(2,1),ids());
        assertEquals(List.of(1),snapshot().entries().getFirst().parents());
        run(2,6,1d);
        run(3,8,"index");
        assertEquals(List.of(4,2,1),ids());
        assertEquals(List.of(1),snapshot().entries().getFirst().parents());
        run(4,14,2d);
        run(5,16,"copy");
        assertEquals(List.of(7,6,4,2,1),ids());
        assertEquals(List.of(4),snapshot().entries().get(0).parents());
        assertEquals(List.of(2),snapshot().entries().get(1).parents());
        assertEquals(List.of(5),snapshot().consumed());
    }

    @Test void rollMovesTicketLabelsWithEveryValue(){
        var values=new ArrayList<Integer>();
        for(int i=1;i<=95;i++){stack.push((double)i);values.add(i);}
        var random=new Random(317);
        for(int i=0;i<200;i++){
            int n=1+random.nextInt(values.size()),shift=random.nextInt();
            trace.begin(i,-1);
            stack.roll(n,shift);
            java.util.Collections.rotate(values.subList(values.size()-n,values.size()),shift);
            for(int j=0;j<values.size();j++){
                var expected=values.get(values.size()-1-j);
                assertEquals(expected.intValue(),trace.idAt(j));
                assertEquals(expected.doubleValue(),stack.inspect(j));
            }
        }
        run(200,20,3d);
        run(201,22,1d);
        int top=trace.idAt(2);
        run(202,24,"roll");
        assertEquals(top,trace.idAt(2));
        assertEquals(List.of(97,96),snapshot().consumed());
    }

    @Test void aliasAndIntervalHaveSeparateOccurrenceObjectAndStorageIds(){
        run(0,0,3d);
        run(1,2,"array");
        run(2,8,"dup");
        Entry copy=snapshot().entries().getFirst(),original=snapshot().entries().getLast();
        assertNotEquals(copy.id(),original.id());
        assertEquals(original.objectId(),copy.objectId());
        assertNotEquals(0,copy.objectId());
        run(3,12,1d);
        run(4,14,2d);
        run(5,16,"getinterval");
        Entry sub=snapshot().entries().getFirst();
        assertNotEquals(sub.objectId(),original.objectId());
        assertEquals(original.storageId(),sub.storageId());
        assertTrue(sub.storageId()>0);
        assertEquals(1,sub.start());
        assertEquals(2,sub.length());
        run(6,28,0d);
        run(7,30,42d);
        run(8,33,"put");
        assertEquals(original,snapshot().entries().getFirst());
        assertEquals(42d,((PsArray)stack.peek()).get(1));
    }

    @Test void sharedViewsAndCyclesDoNotRequireDereferencingContents(){
        var a=new PsArray(new Object[4]);
        a.set(0,a);
        var proc=new Procedure(List.of());
        proc.replaceBody(a);
        stack.push(proc);
        stack.push(new PackedArray(a.subList(1,3)));
        var s=new PsString(10);
        stack.push(s);
        stack.push(s.view(3,4));
        var entries=snapshot().entries();
        assertEquals(entries.get(0).storageId(),entries.get(1).storageId());
        assertEquals(3,entries.get(0).start());
        assertEquals(entries.get(2).storageId(),entries.get(3).storageId());
        assertEquals(1,entries.get(2).start());
        assertEquals("packedarraytype",entries.get(2).type());
        assertNotEquals(entries.get(0).storageId(),entries.get(2).storageId());
        assertEquals(0,trace.objectId(42d));
        var plain=new Procedure(List.of(7d));
        var original=plain.binaryBody();
        stack.push(plain);
        snapshot();
        assertSame(original,plain.binaryBody());
    }

    @Test void redactionSuppressesViewMetadataAndSkipsDescription(){
        var value=new PsString(12);
        stack.push(value);
        Entry e=trace.snapshot(vm::typeName,o->fail("must not inspect content"),o->o==value).entries().getFirst();
        assertEquals("<restricted>",e.value());
        assertEquals(0,e.objectId());
        assertEquals(0,e.storageId());
        assertEquals(-1,e.length());
        assertEquals(-1,e.start());
    }

    @Test void oversizedViewDoesNotPinTheOriginalBackingStore(){
        var tiny=new PsString(4*1024*1024+1).view(0,1);
        stack.push(tiny);
        assertEquals(0,trace.objectId(tiny));
        assertTrue(snapshot().truncated());
        stack.discard();
        run(1,10,7d);
        assertFalse(snapshot().truncated());
        for(int i=0;i<4096;i++)assertNotEquals(0,trace.objectId(new Interpreter.Dictionary()));
        assertEquals(0,trace.objectId(new Interpreter.Dictionary()));
        assertTrue(snapshot().truncated());
    }

    @Test void stackHistoryIsBoundedAndNeverAliasesExpiredLabels(){
        for(int i=0;i<5000;i++)stack.push((double)i);
        assertTrue(snapshot().truncated());
        assertEquals(16,snapshot().entries().size());
        assertEquals(5000,trace.idAt(0));
        assertEquals(0,trace.idAt(4096));
        for(int i=0;i<4998;i++)stack.discard();
        assertEquals(16,snapshot().consumed().size());
        assertEquals(List.of(0,0),ids());
        stack.duplicate();
        assertTrue(snapshot().truncated());
        assertTrue(snapshot().entries().getFirst().parents().isEmpty());
        stack.clear();
        assertTrue(snapshot().entries().isEmpty());
        trace.begin(5001,9);
        stack.push(2d);
        assertEquals(List.of(5002),ids());
        assertFalse(snapshot().truncated());
        assertTrue(snapshot().consumed().isEmpty());
        assertTrue(snapshot().entries().getFirst().parents().isEmpty());
    }

    @Test void observerIsOptionalAndDoesNotAlterExceptionBoundaries(){
        var small=new OperandStack(2);
        small.push(1d);
        assertNull(small.trace());
        var active=small.track();
        assertSame(active,small.track());
        assertEquals(1,active.idAt(0));
        active.begin(7,40);
        active.deriveFrom(1);
        small.push(new PsString(3));
        assertThrows(IllegalArgumentException.class,small::duplicate);
        assertThrows(IllegalArgumentException.class,small::popNumber);
        var picture=active.snapshot(vm::typeName,vm::typeName,o->false);
        assertEquals(List.of(1),picture.entries().getFirst().parents());
        assertTrue(picture.consumed().isEmpty());
        assertEquals(2,small.size());
        small.clear();
        assertEquals(List.of(2,1),active.snapshot(vm::typeName,vm::typeName,o->false).consumed());
    }
}
