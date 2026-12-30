package com.freeslide;

import android.view.View;
import android.view.WindowInsets;

/**
 * Edge-to-edge insets, in one place, for every screen.
 *
 * From Android 15 an app is drawn behind the status and navigation bars whether it asks to be or not, so
 * every screen has to make room for them itself. The room is the bars' own insets plus whatever the
 * keyboard takes, and it is applied to the screen's root so nothing ends up under a bar or under the
 * keyboard.
 */
public final class Insets {

    private Insets() {
    }

    /** Give the root the padding its window's insets ask for. Safe to call on any API level. */
    public static void apply(final View root) {
        if (root == null) return;
        final int basePadLeft = root.getPaddingLeft();
        final int basePadTop = root.getPaddingTop();
        final int basePadRight = root.getPaddingRight();
        final int basePadBottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left = basePadLeft;
            int top = basePadTop;
            int right = basePadRight;
            int bottom = basePadBottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                left += bars.left;
                top += bars.top;
                right += bars.right;
                bottom += bars.bottom;
            } else {
                left += insets.getSystemWindowInsetLeft();
                top += insets.getSystemWindowInsetTop();
                right += insets.getSystemWindowInsetRight();
                bottom += insets.getSystemWindowInsetBottom();
            }
            v.setPadding(left, top, right, bottom);
            return insets;
        });
        root.requestApplyInsets();
    }
}
