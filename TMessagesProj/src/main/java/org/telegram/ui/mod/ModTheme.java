package org.telegram.ui.mod;

import android.graphics.Color;

/**
 * Semantic color tokens for the unofficial Android client fork.
 *
 * The initial palette intentionally follows Telegram's familiar visual
 * language. UI integration is performed incrementally by existing screens.
 */
public final class ModTheme {

    private ModTheme() {
        // Utility class.
    }

    public static final class Light {
        public static final int ACCENT = Color.rgb(51, 144, 236);
        public static final int BACKGROUND = Color.rgb(255, 255, 255);
        public static final int SURFACE = Color.rgb(255, 255, 255);
        public static final int SECONDARY_SURFACE = Color.rgb(244, 244, 245);
        public static final int PRIMARY_TEXT = Color.rgb(0, 0, 0);
        public static final int SECONDARY_TEXT = Color.rgb(112, 117, 121);
        public static final int DIVIDER = Color.rgb(231, 232, 234);
        public static final int OUTGOING_MESSAGE = Color.rgb(238, 255, 222);

        private Light() {
        }
    }

    public static final class Dark {
        public static final int ACCENT = Color.rgb(111, 181, 255);
        public static final int BACKGROUND = Color.rgb(15, 15, 15);
        public static final int SURFACE = Color.rgb(33, 33, 33);
        public static final int SECONDARY_SURFACE = Color.rgb(43, 43, 43);
        public static final int PRIMARY_TEXT = Color.rgb(245, 245, 245);
        public static final int SECONDARY_TEXT = Color.rgb(153, 153, 153);
        public static final int DIVIDER = Color.rgb(54, 54, 54);
        public static final int OUTGOING_MESSAGE = Color.rgb(43, 69, 54);

        private Dark() {
        }
    }
}
