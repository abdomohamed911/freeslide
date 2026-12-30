package com.freeslide;

/**
 * What a picture may do: propose, never decide.
 *
 * The resolution order is the owner's: an accessibility node, then its text or description, then its
 * bounds, then a picture, and coordinates only when nothing else can be justified. A picture cannot see a
 * node, so what comes back from it is a proposal, and a proposal is only useful if it lands on something
 * the reading it was taken from actually contains. That is what this class checks: a name that matches one
 * element exactly, or a region that overlaps one element enough to be that element.
 *
 * When a proposal cannot be confirmed the answer is nothing, and the caller observes again or says it is
 * blocked. Nothing here can produce a tap on a guess.
 */
public final class Vision {

    /** How much of the smaller box has to be inside the other before a region is that element. */
    public static final double OVERLAP = 0.6;

    private Vision() {
    }

    /**
     * The element a proposed name means, or 0 when it is not one thing.
     *
     * Exact on the label first, then a unique element whose label contains the words. Two matches is an
     * ambiguity, and an ambiguity is never resolved by picking one.
     */
    public static int byName(String proposal, Observation obs) {
        if (obs == null || proposal == null) return 0;
        String want = proposal.trim().toLowerCase(java.util.Locale.ROOT);
        if (want.isEmpty()) return 0;
        int exact = 0;
        int contains = 0;
        int containsId = 0;
        for (Observation.Element e : obs.elementList) {
            String label = e.label().toLowerCase(java.util.Locale.ROOT).trim();
            if (label.isEmpty()) continue;
            if (label.equals(want)) {
                if (exact == 0) exact = e.id;
                else return 0;
            } else if (label.contains(want)) {
                contains++;
                containsId = e.id;
            }
        }
        if (exact > 0) return exact;
        return contains == 1 ? containsId : 0;
    }

    /**
     * The element a proposed region is, or 0 when it is not one thing.
     *
     * The region comes from a picture, so it is approximate: the element whose box overlaps it most, as
     * long as the overlap is most of the smaller of the two.
     */
    public static int byBounds(int left, int top, int right, int bottom, Observation obs) {
        if (obs == null || right <= left || bottom <= top) return 0;
        int best = 0;
        double bestOverlap = 0;
        boolean tie = false;
        for (Observation.Element e : obs.elementList) {
            double o = overlap(left, top, right, bottom, e);
            if (o > bestOverlap + 0.001) {
                bestOverlap = o;
                best = e.id;
                tie = false;
            } else if (Math.abs(o - bestOverlap) <= 0.001 && o > 0) {
                tie = true;
            }
        }
        if (bestOverlap < OVERLAP) return 0;
        return tie ? 0 : best;
    }

    static double overlap(int left, int top, int right, int bottom, Observation.Element e) {
        int w = Math.min(right, e.right) - Math.max(left, e.left);
        int h = Math.min(bottom, e.bottom) - Math.max(top, e.top);
        if (w <= 0 || h <= 0) return 0;
        double inter = (double) w * h;
        double smaller = Math.min((double) (right - left) * (bottom - top), (double) e.width() * e.height());
        if (smaller <= 0) return 0;
        return inter / smaller;
    }

    /** Coordinates are the last resort, and they need a reason written down before they are used. */
    public static boolean coordinatesJustified(String why) {
        return why != null && why.trim().length() >= 12;
    }

    /** What the model is told when a proposal could not be confirmed. */
    public static String notConfirmed(String proposal) {
        return "the picture's proposal \"" + (proposal == null ? "" : proposal.trim())
                + "\" does not match exactly one element in the reading it came from, so nothing was "
                + "pressed. Read the screen again, or name the element by its number";
    }
}
