package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * Which app the owner meant, decided the same way every time.
 *
 * The report's finding: matching an app name fell back to the first installed app whose label
 * contained the query, so "cam" could open a scanner instead of the camera, and every gesture after
 * that landed in the wrong app. A name that matches more than one app is now a question, not a guess.
 */
public final class AppMatch {

    /** One launchable app: what it is called on the phone, and its package. */
    public static final class App {
        public final String pkg;
        public final String label;

        public App(String pkg, String label) {
            this.pkg = pkg;
            this.label = label == null ? "" : label;
        }
    }

    public static final class Result {
        /** The one app that was meant, or null when there is none or more than one. */
        public final String pkg;
        /** Every app the query fits, as "Name = package", when more than one fits. */
        public final List<String> candidates;

        Result(String pkg, List<String> candidates) {
            this.pkg = pkg;
            this.candidates = candidates;
        }

        public boolean ambiguous() {
            return pkg == null && !candidates.isEmpty();
        }
    }

    private AppMatch() {
    }

    public static Result resolve(String query, List<App> installed) {
        List<String> none = new ArrayList<>();
        if (query == null || query.trim().isEmpty() || installed == null || installed.isEmpty()) {
            return new Result(null, none);
        }
        String q = query.trim().toLowerCase();

        // A package name is exact or it is not the app.
        for (App a : installed) if (a.pkg.equalsIgnoreCase(q)) return new Result(a.pkg, none);
        // So is a label.
        List<App> exact = new ArrayList<>();
        for (App a : installed) if (a.label.trim().equalsIgnoreCase(q)) exact.add(a);
        if (exact.size() == 1) return new Result(exact.get(0).pkg, none);

        // Then labels that begin with what was asked for, then labels that contain it. Either way, one
        // app or a question.
        for (int pass = 0; pass < 2; pass++) {
            List<App> hits = new ArrayList<>();
            for (App a : installed) {
                String l = a.label.trim().toLowerCase();
                if (l.isEmpty()) continue;
                if (pass == 0 ? l.startsWith(q) : l.contains(q)) hits.add(a);
            }
            if (hits.size() == 1) return new Result(hits.get(0).pkg, none);
            if (hits.size() > 1) {
                List<String> names = new ArrayList<>();
                for (App a : hits) names.add(a.label.trim() + " = " + a.pkg);
                return new Result(null, names);
            }
        }
        return new Result(null, none);
    }
}
