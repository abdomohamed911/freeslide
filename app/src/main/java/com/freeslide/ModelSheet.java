package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * The rows of the model sheet: only the models that are really configured, and for each one the honest
 * note about what using it costs.
 *
 * Nothing is invented here: the models are the ones in the owner's chain, and the note comes from the
 * existing price rules. A model the rules do not know is shown as unknown rather than as free.
 *
 * Plain Java, no Android.
 */
public final class ModelSheet {

    /** One row: the model id, whether it is the current one, and the note under it. */
    public static final class Row {
        public final String model;
        public final boolean current;
        public final String note;

        Row(String model, boolean current, String note) {
            this.model = model;
            this.current = current;
            this.note = note;
        }
    }

    private ModelSheet() {
    }

    /**
     * The rows for a chain and the model in use.
     *
     * @param chain   the configured models, in the order they are tried
     * @param current the model in use now
     */
    public static List<Row> rows(List<String> chain, String current) {
        List<Row> out = new ArrayList<>();
        if (chain == null) return out;
        String now = current == null ? "" : current.trim();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String m : chain) {
            if (m == null) continue;
            String id = m.trim();
            if (id.isEmpty()) continue;
            if (!seen.add(id)) continue;
            out.add(new Row(id, id.equals(now), note(id)));
        }
        return out;
    }

    /** What the sheet says under a model: the price rule's own answer, or that it is unknown. */
    public static String note(String model) {
        if (model == null || model.trim().isEmpty()) return "no model";
        if (Prices.isFreeId(model)) return "free";
        if (Prices.priced(model)) return "paid, counted in credits";
        return "not in the price list, so the cost is unknown";
    }

    /** The sheet's own line: it never claims a model is free when the rules do not say so. */
    public static String header() {
        return "Only the models this phone is set up for.";
    }
}
