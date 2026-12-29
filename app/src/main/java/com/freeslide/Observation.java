package com.freeslide;

/**
 * One reading of the screen as a single object, instead of a pile of parallel facts.
 *
 * The element numbers, the picture and the prompt all come from the same reading, so they carry the same
 * id and the same time. That is what makes a stale number refusable and what lets the model be told how
 * old the picture is, instead of being left to assume it is looking at the phone right now.
 */
public final class Observation {

    public final long id;
    public final long capturedAtMs;
    public final int rotationDegrees;
    public final int width;
    public final int height;
    public final String foregroundPackage;
    public final int elements;

    public Observation(long id, long capturedAtMs, int rotationDegrees, int width, int height,
                       String foregroundPackage, int elements) {
        this.id = id;
        this.capturedAtMs = capturedAtMs;
        this.rotationDegrees = rotationDegrees;
        this.width = width;
        this.height = height;
        this.foregroundPackage = foregroundPackage == null ? "" : foregroundPackage;
        this.elements = elements;
    }

    /** The one line the model reads before the element list. */
    public String line(long nowMs) {
        long age = Math.max(0, nowMs - capturedAtMs);
        StringBuilder sb = new StringBuilder("screen observation #").append(id)
                .append(", taken ").append(age).append(" ms ago");
        if (width > 0 && height > 0) sb.append(", ").append(width).append('x').append(height);
        if (rotationDegrees != 0) sb.append(", rotated ").append(rotationDegrees).append(" degrees");
        if (!foregroundPackage.isEmpty()) sb.append(", ").append(foregroundPackage);
        sb.append(", ").append(elements).append(" elements");
        return sb.toString();
    }

    /** True when this reading is too old to press anything from. */
    public boolean olderThan(long nowMs, long limitMs) {
        return nowMs - capturedAtMs > limitMs;
    }
}
