package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GraphicsCheckpointTest {
 @Test void state(){
   var g=new GraphicsState(()->{});g.width(2);g.move(1,2);
   var token=g.checkpoint();g.width(5);g.line(3,4);g.restoreCheckpoint(token);
   assertEquals(2,g.width());assertEquals(new GraphicsModel.Point(1,2),g.currentPoint());
 }
 @Test void stack(){
   var g=new GraphicsState(()->{});g.width(2);g.save();g.width(3);
   var token=g.checkpoint();g.restore();g.save();g.width(9);
   g.restoreCheckpoint(token);assertEquals(3,g.width());g.restore();assertEquals(2,g.width());
 }
 @Test void paintedOutputSurvives(){
   var g=new GraphicsState(()->{});var token=g.checkpoint();
   g.move(0,0);g.line(1,1);g.paint(GraphicsModel.Paint.STROKE);
   g.restoreCheckpoint(token);assertEquals(1,g.page().drawings().size());
 }
}
