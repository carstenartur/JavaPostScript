package io.github.carstenartur.postscript;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VmObjectLifetimeTest {
 @Test void newObject(){var l=new VmObjectLifetime();long c=l.checkpoint();var a=l.allocated(new ArrayList<>());assertThrows(IllegalArgumentException.class,()->l.validate(c,List.of(a),()->{}));}
 @Test void oldObject(){var l=new VmObjectLifetime();var a=l.allocated(new ArrayList<>());long c=l.checkpoint();l.validate(c,List.of(a),()->{});}
 @Test void identity(){var l=new VmObjectLifetime();var a=l.allocated(new ArrayList<>());long c=l.checkpoint();var b=l.allocated(new ArrayList<>());l.validate(c,List.of(a),()->{});assertThrows(IllegalArgumentException.class,()->l.validate(c,List.of(b),()->{}));}
 @Test void oldBacking(){var l=new VmObjectLifetime();var a=l.allocated(new PsArray(new Object[]{1}));long c=l.checkpoint();var v=l.view(a.subList(0,1),a);l.validate(c,List.of(v),()->{});}
 @Test void newBacking(){var l=new VmObjectLifetime();long c=l.checkpoint();var a=l.allocated(new PsArray(new Object[]{1}));var v=l.view(a.subList(0,1),a);assertThrows(IllegalArgumentException.class,()->l.validate(c,List.of(v),()->{}));}
}
