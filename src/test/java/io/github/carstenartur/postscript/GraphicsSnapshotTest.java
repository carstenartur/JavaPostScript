package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GraphicsSnapshotTest {
    @Test void capturesStateWithoutExecutingOrPainting() {
        var ticks = new AtomicInteger();
        var state = new GraphicsState(ticks::incrementAndGet);
        state.rgb(.25, .5, .75);
        state.width(3);
        state.lineCap(1);
        state.lineJoin(2);
        state.miterLimit(6);
        state.dash(List.of(4.0, 2.0), -1);
        state.setMatrix(new Matrix(1, 0, 0, 1, 10, 20));
        state.move(0, 0);
        state.curve(1, 2, 3, 4, 5, 6);
        state.close();
        state.clip(true);
        int before = ticks.get();
        var snapshot = GraphicsSnapshot.json(state);
        assertEquals(before, ticks.get());
        assertEquals(0, state.drawingCount());
        assertFalse(snapshot.contains("\n"));
        assertTrue(snapshot.contains("\"matrix\":[1.0,0.0,0.0,1.0,10.0,20.0]"));
        assertTrue(snapshot.contains("\"rgb\":[0.25,0.5,0.75]"));
        assertTrue(snapshot.contains("\"width\":3.0,\"cap\":1,\"join\":2,\"miter\":6.0"));
        assertTrue(snapshot.contains("\"phase\":-1.0,\"dashCount\":2,\"dash\":[4.0,2.0]"));
        assertTrue(snapshot.contains("\"evenOdd\":true,\"path\":\"M10.0 20.0C11.0 22.0 13.0 24.0 15.0 26.0Z\""));
        state.save();
        state.setMatrix(Matrix.identity());
        state.rectClip(new double[]{0, 0, 1, 1});
        var nested = GraphicsSnapshot.json(state);
        assertTrue(nested.contains("\"clipCount\":2"));
        assertTrue(nested.contains("M0.0 0.0L1.0 0.0"));
        assertTrue(nested.contains("M10.0 20.0C"));
        state.restore();
        assertEquals(snapshot, GraphicsSnapshot.json(state));
    }

    @Test void omitsEntireIntersectionOrDashIfTooLarge() {
        var state = new GraphicsState(() -> {});
        state.rectClip(new double[]{0, 0, 1, 1});
        state.move(0, 0);
        for (int i = 0; i < 1020; i++) state.line(i, 1);
        state.clip(false);
        state.dash(Collections.nCopies(65, 1.0), 0);
        var snapshot = GraphicsSnapshot.json(state);
        assertTrue(snapshot.contains("\"clipCount\":2,\"clips\":null"));
        assertTrue(snapshot.contains("\"dashCount\":65,\"dash\":null"));
        assertTrue(snapshot.length() < 512);
    }

    @Test void distinguishesUnclippedEmptyAndDeepIntersections() {
        var state = new GraphicsState(() -> {});
        assertTrue(GraphicsSnapshot.json(state).contains("\"clipCount\":0,\"clips\":[]"));
        state.clip(false);
        assertTrue(GraphicsSnapshot.json(state).contains("\"clipCount\":1,\"clips\":[{\"evenOdd\":false,\"path\":\"\"}]"));
        for (int i = 0; i < 32; i++) state.clip(false);
        assertTrue(GraphicsSnapshot.json(state).contains("\"clipCount\":33,\"clips\":null"));
    }
}
