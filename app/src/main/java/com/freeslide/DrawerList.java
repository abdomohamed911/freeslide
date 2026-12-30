package com.freeslide;

/**
 * What the drawer's chat list says when there is nothing in it.
 *
 * A fresh install has no chats, and the drawer used to show an empty area under the "Chats" heading,
 * which reads as a list that failed to load. The line is decided here rather than in the activity so
 * that a plain Java test can hold it: the drawer shows exactly this one line and no rows when there
 * are no chats, and nothing at all when there are.
 *
 * Plain Java, no Android.
 */
public final class DrawerList {

    /** The one line under "Chats" when no chat exists yet. */
    public static final String EMPTY =
            "No chats yet. Say what you want done, and the first one starts here.";

    private DrawerList() {
    }

    /** The empty-state line for this many chats: the line at zero, nothing above zero. */
    public static String emptyLine(int chats) {
        return chats <= 0 ? EMPTY : "";
    }

    /** Whether the list has anything to draw. */
    public static boolean hasRows(int chats) {
        return chats > 0;
    }
}
