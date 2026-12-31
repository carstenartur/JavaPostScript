package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;

/** Path construction, enumeration and conversion (PLRM §4.4). */
final class PathOperators {
    private final State state;

    private final LanguageLevel level;

    PathOperators(State state,LanguageLevel level){
        this.level=level;
        this.state=state;
    }

    private void pushPoint(GraphicsModel.Matrix transform,GraphicsModel.Point p){state.pushCoordinates(transform.apply(p.x(),p.y()));}

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case NEWPATH -> state.graphics.clear();
            case PATHFORALL -> {
                var close=procedure(state.pop());var curve=procedure(state.pop());var line=procedure(state.pop());var move=procedure(state.pop());
                if(state.noAccessObjects.contains(move)||state.noAccessObjects.contains(line)
                        ||state.noAccessObjects.contains(curve)||state.noAccessObjects.contains(close))throw error("invalidaccess");
                state.graphics.checkPathAccess();
                var path=state.graphics.normalizedPath();
                if(path.isEmpty())return;
                var inverse=state.graphics.inverseMatrix();
                state.looping(()->{for(var segment:path){
                    state.tick();
                    switch(segment){
                        case GraphicsModel.Move m->{pushPoint(inverse,m.point());state.runProcedure(move,depth+1);}
                        case GraphicsModel.Line l->{pushPoint(inverse,l.point());state.runProcedure(line,depth+1);}
                        case GraphicsModel.Curve c->{pushPoint(inverse,c.first());pushPoint(inverse,c.second());pushPoint(inverse,c.end());state.runProcedure(curve,depth+1);}
                        case GraphicsModel.Close ignored->state.runProcedure(close,depth+1);
                    }
                }});
            }
            case FLATTENPATH -> state.graphics.flattenPath();
            case REVERSEPATH -> state.graphics.reversePath();
            case SETFLAT -> state.graphics.flatness(state.stack.popNumber());
            case CURRENTFLAT -> state.stack.pushReal(state.graphics.flatness());
            case PATHBBOX -> {for(double coordinate:state.graphics.pathBounds()) state.stack.pushReal(coordinate);}
            case CURRENTPOINT -> state.pushCoordinates(state.graphics.currentPoint());
            case RMOVETO -> {double y=state.stack.popNumber(),x=state.stack.popNumber();state.graphics.relativeMove(x,y);}
            case RLINETO -> {double y=state.stack.popNumber(),x=state.stack.popNumber();state.graphics.relativeLine(x,y);}
            case MOVETO -> { double y=state.stack.popNumber(),x=state.stack.popNumber(); state.graphics.move(x,y); }
            case LINETO -> { double y=state.stack.popNumber(),x=state.stack.popNumber(); state.graphics.line(x,y); }
            case CURVETO,RCURVETO -> {
                double y3=state.stack.popNumber(),x3=state.stack.popNumber(),y2=state.stack.popNumber(),x2=state.stack.popNumber(),y1=state.stack.popNumber(),x1=state.stack.popNumber();
                if(opcode==Opcode.RCURVETO)state.graphics.relativeCurve(x1,y1,x2,y2,x3,y3);
                else state.graphics.curve(x1,y1,x2,y2,x3,y3);
            }
            case ARC,ARCN -> {
                double to=state.stack.popNumber(),from=state.stack.popNumber(),radius=state.stack.popNumber(),y=state.stack.popNumber(),x=state.stack.popNumber();
                state.graphics.arc(x,y,radius,from,to,opcode==Opcode.ARCN,state.remaining);
            }
            case ARCT, ARCTO -> {
                double radius=state.stack.popNumber(),y2=state.stack.popNumber(),x2=state.stack.popNumber(),y1=state.stack.popNumber(),x1=state.stack.popNumber();
                var tangents=state.graphics.tangentArc(x1,y1,x2,y2,radius);
                if(opcode==Opcode.ARCTO)for(double value:tangents){
                    if(level==LanguageLevel.COMPATIBILITY)state.push(value);
                    else state.stack.pushReal(value);
                }
            }
            case CLOSEPATH -> state.graphics.close();
            case STROKEPATH -> {
                var path=state.graphics.normalizedPath();
                if(path.isEmpty())state.graphics.clear();
                else state.graphics.replacePath(state.userPaths.strokeOutline(path));
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
