// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.document.print.SheetPlan;
import io.github.carstenartur.postscript.render.PostScriptPage;

/** One instance per scan. Retain the sheet assignment, never a borrowed PostScript page. */
final class SheetMetadata {
    private final SheetPlan.Builder plan = new SheetPlan.Builder();
    private String latest;

    void capture(PostScriptPage page) {
        var model = page.model();
        var sides = switch (model.sides()) {
            case LONG_EDGE -> SheetPlan.Sides.DUPLEX;
            case SHORT_EDGE -> SheetPlan.Sides.TUMBLE;
            case UNSPECIFIED, SIMPLEX -> SheetPlan.Sides.SIMPLEX;
        };
        var media = model.pageSize();
        double width = media == null ? page.width() : media.width();
        double height = media == null ? page.height() : media.height();
        // Page emissions have already accounted for #copies and NumCopies.
        var position = plan.place(new SheetPlan.Media(sides, 0, 1), width, height);
        latest = "{\"number\":" + position.number() + ",\"back\":" + position.back()
                + ",\"sides\":\"" + model.sides().name() + "\",\"width\":" + width + ",\"height\":" + height + "}";
    }

    String metadata() {
        if (latest == null) throw new IllegalStateException("Missing sheet assignment");
        return latest;
    }
}
