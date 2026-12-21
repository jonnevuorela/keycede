package dev.jonnevuorela.keycede;

import android.view.KeyEvent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Friendly names for keycodes, and the keys that are never captured. */
final class KeyLabels {
    /** Keys needed to navigate any TV app; they keep working normally at all times. */
    private static final Set<Integer> PROTECTED = new HashSet<>(Arrays.asList(
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_SLEEP,
            KeyEvent.KEYCODE_WAKEUP
    ));

    private KeyLabels() {
    }

    static boolean isProtected(int keyCode) {
        return PROTECTED.contains(keyCode);
    }

    static String labelFor(int keyCode) {
        String raw = KeyEvent.keyCodeToString(keyCode);
        if (raw == null || raw.isEmpty()) {
            return "Button " + keyCode;
        }
        if (raw.startsWith("KEYCODE_")) {
            raw = raw.substring("KEYCODE_".length());
        }
        if (raw.equals("UNKNOWN") || raw.equals("NULL") || raw.matches("\\d+")) {
            return "Button " + keyCode;
        }
        String[] words = raw.split("_");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            if (word.equals("TV") || word.equals("HDMI") || word.equals("USB") || word.equals("HD")
                    || word.equals("DVR") || word.equals("CC")) {
                out.append(word);
            } else {
                out.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.US));
            }
        }
        if (out.length() == 0) {
            return "Button " + keyCode;
        }
        return out.toString();
    }
}
