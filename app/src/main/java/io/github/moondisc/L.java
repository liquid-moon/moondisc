// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.util.*; import java.util.concurrent.ConcurrentHashMap;
/** The words on the screen. They live in res/values*&#47;strings.xml, one file for each language. */
final class L {
    /** Finds the text for a name, or null. On a phone these are the app's resources; the tests on a PC read the files. */
    interface Words { String find(String key); }
    private static volatile Words words; private static final Map<String, String> known = new ConcurrentHashMap<String, String>();

    static void use(Words w) { words = w; known.clear(); }
    static String t(String key, Object... a) {
        String s = known.get(key); if (s == null) { Words w = words; s = w == null ? null : w.find(key); if (s == null) s = key; known.put(key, s); }
        if (a.length == 0) return s; try { return String.format(Locale.getDefault(), s, a); } catch (IllegalFormatException e) { return s; }
    }
}
