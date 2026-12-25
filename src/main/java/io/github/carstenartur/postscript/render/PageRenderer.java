package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.GraphicsModel.Page;

/** Output adapter; interpretation and output are independent. */
@FunctionalInterface
public interface PageRenderer<T> {
    T render(Page page, Viewport viewport);
}
