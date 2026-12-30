package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * One reading of the screen as a single object, instead of a pile of parallel facts.
 *
 * The element numbers, the picture and the prompt all come from the same reading, so they carry the same
 * id and the same time. That is what makes a stale number refusable and what lets the model be told how
 * old the picture is, instead of being left to assume it is looking at the phone right now.
 *
 * The reading also carries its own element list and a fingerprint of it. A list that lives in a shared
 * field can be replaced under a command that was built from it; a list that belongs to the reading cannot.
 * The fingerprint is what an action is checked against: not "was the screen read again", which happens
 * on every command, but "is the list this command was built from still the list on the phone".
 */
public final class Observation {

    public final long id;
    public final long capturedAtMs;
    public final int rotationDegrees;
    public final int width;
    public final int height;
    public final String foregroundPackage;
    public final int elements;

    /** The numbered element lines this reading produced, in the order the model was given them. */
    public final List<String> list;
    /** The same elements as fields, so a target can be checked against the reading it came from. */
    public final List<Element> elementList;

    /** One element of a reading, with what a resolver needs and nothing about what is in a password field. */
    public static final class Element {
        public final int id;
        public final String text;
        public final String description;
        public final String className;
        public final boolean clickable;
        public final boolean editable;
        public final boolean focused;
        public final boolean scrollable;
        public final int left, top, right, bottom;
        /** The actions the node offers, by name: click, long_click, scroll, set_text, focus. */
        public final List<String> actions;

        public Element(int id, String text, String description, String className, boolean clickable,
                       boolean editable, boolean focused, boolean scrollable,
                       int left, int top, int right, int bottom, List<String> actions) {
            this.id = id;
            this.text = text == null ? "" : text;
            this.description = description == null ? "" : description;
            this.className = className == null ? "" : className;
            this.clickable = clickable;
            this.editable = editable;
            this.focused = focused;
            this.scrollable = scrollable;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.actions = actions == null ? new ArrayList<>() : new ArrayList<>(actions);
        }

        /** The words on this element, for matching. */
        public String label() {
            if (!text.isEmpty()) return text;
            return description;
        }

        public int width() {
            return right - left;
        }

        public int height() {
            return bottom - top;
        }

        public boolean has(String action) {
            return actions.contains(action);
        }
    }
    /** Where the reading came from: {@link #TREE} or {@link #PICTURE}. */
    public final String source;
    /** A fingerprint of {@link #list}, so a command can be checked against the list it came from. */
    public final String fingerprint;
    /** The element text as the model reads it, empty when the reading was reused rather than taken. */
    public final String body;

    public static final String TREE = "tree";
    public static final String PICTURE = "picture";

    public Observation(long id, long capturedAtMs, int rotationDegrees, int width, int height,
                       String foregroundPackage, int elements) {
        this(id, capturedAtMs, rotationDegrees, width, height, foregroundPackage, elements,
                new ArrayList<>(), TREE, "", "");
    }

    public Observation(long id, long capturedAtMs, int rotationDegrees, int width, int height,
                       String foregroundPackage, int elements, List<String> list, String source,
                       String fingerprint, String body) {
        this(id, capturedAtMs, rotationDegrees, width, height, foregroundPackage, elements, list, source,
                fingerprint, body, null);
    }

    public Observation(long id, long capturedAtMs, int rotationDegrees, int width, int height,
                       String foregroundPackage, int elements, List<String> list, String source,
                       String fingerprint, String body, List<Element> elementList) {
        this.id = id;
        this.capturedAtMs = capturedAtMs;
        this.rotationDegrees = rotationDegrees;
        this.width = width;
        this.height = height;
        this.foregroundPackage = foregroundPackage == null ? "" : foregroundPackage;
        this.elements = elements;
        this.list = list == null ? new ArrayList<>() : new ArrayList<>(list);
        this.source = source == null || source.isEmpty() ? TREE : source;
        this.fingerprint = fingerprint == null ? "" : fingerprint;
        this.body = body == null ? "" : body;
        this.elementList = elementList == null ? new ArrayList<>() : new ArrayList<>(elementList);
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
        if (!TREE.equals(source)) sb.append(", read from a ").append(source);
        return sb.toString();
    }

    /** True when this reading is too old to press anything from. */
    public boolean olderThan(long nowMs, long limitMs) {
        return nowMs - capturedAtMs > limitMs;
    }

    /** How many of the elements carry words the model can read, which is what a picture is for. */
    public int labelled() {
        int n = 0;
        for (String line : list) {
            if (line != null && line.indexOf('"') >= 0) n++;
        }
        return n;
    }

    /** The fingerprint of a list, stable across readings of the same screen. */
    public static String fingerprintOf(List<String> list) {
        if (list == null || list.isEmpty()) return "empty";
        StringBuilder sb = new StringBuilder();
        for (String s : list) sb.append(s).append('\n');
        return Integer.toHexString(sb.toString().hashCode()) + ":" + list.size();
    }
}
