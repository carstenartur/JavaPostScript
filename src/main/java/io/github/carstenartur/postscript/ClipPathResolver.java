package io.github.carstenartur.postscript;

import java.util.List;

/** Host geometry port for converting intersections and even-odd clips into path outlines. */
@FunctionalInterface
public interface ClipPathResolver {
    List<GraphicsModel.Segment> resolve(GraphicsModel.Clip clip,List<GraphicsModel.Segment> devicePath,int maxSegments);
}
