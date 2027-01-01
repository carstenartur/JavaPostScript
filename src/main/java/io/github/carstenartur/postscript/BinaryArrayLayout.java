package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import static io.github.carstenartur.postscript.BinaryObjectWriter.BinaryRecord;

/**
 * Relocate literal array bodies after graph discovery, preserving overlapping cells.
 *
 * PLRM §3.14.2 and Fig. 3.3 measure array offsets in bytes from the first top-level object.
 * Relocate views sharing storage together before converting cell indices to offsets.
 */
final class BinaryArrayLayout {
    private record View(int first, int size, int body) {}
    private final IdentityHashMap<Object,List<View>> storage = new IdentityHashMap<>();
    private final List<List<View>> groups = new ArrayList<>();

    void add(PsArray array, int body) {
        if (array.isEmpty()) return;
        var views = storage.computeIfAbsent(array.storageIdentity(), ignored -> {
            List<View> group = new ArrayList<>();
            groups.add(group);
            return group;
        });
        views.add(new View(array.storageOffset(), array.size(), body));
    }

    List<BinaryRecord> pack(List<BinaryRecord> records, Runnable tick) {
        if (groups.stream().noneMatch(group -> group.size() > 1)) return records;
        int[] destination = new int[records.size()];
        var order = new ArrayList<Integer>();
        order.add(0);
        for (var views : groups) {
            views.sort(Comparator.comparingInt(View::first));
            int start = 0, end = -1, base = 0;
            for (var view : views) {
                tick.run();
                if (view.first() >= end) {
                    start = end = view.first();
                    base = order.size();
                }
                for (int j = 0; j < view.size(); j++) {
                    tick.run();
                    int index = view.body() + j;
                    destination[index] = base + view.first() + j - start;
                    if (view.first() + j >= end) {
                        order.add(index);
                        end++;
                    }
                }
            }
        }
        // Unmoved procedure and ordinary list bodies retain their internal order.
        for (int i = 1; i < records.size(); i++) {
            if (destination[i] == 0) {
                destination[i] = order.size();
                order.add(i);
            }
        }
        var result = new ArrayList<BinaryRecord>(order.size());
        for (int index : order) {
            tick.run();
            var r = records.get(index);
            if ((r.type() & 127) == 9) {
                int address = r.length() == 0 ? 0 : 8 * destination[r.value() / 8];
                r = new BinaryRecord(r.type(), r.tag(), r.length(), address);
            }
            result.add(r);
        }
        return result;
    }
}
