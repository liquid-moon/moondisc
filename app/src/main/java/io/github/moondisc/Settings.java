// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.util.*;
/** Everything the user can adjust: what there is, the choices, and the value of each. Values are kept as numbers; those of existing choices must not change. */
final class Settings {
    /** Where the values are kept. */ interface Store { int get(String key, int normal); void put(String key, int value); }
    static volatile Store store = new Store() { private final Map<String, Integer> m = new HashMap<String, Integer>(); public synchronized int get(String k, int n) { Integer i = m.get(k); return i == null ? n : i; } public synchronized void put(String k, int v) { m.put(k, v); } };
    /** One line of the settings page. */
    static final class Item {
        final String key, name, help; final int normal; final int[] values;
        Item(String key, String help, int normal, int... values) { this.key = key; name = "set_" + key; this.help = help; this.normal = normal; this.values = values; }
        int now() { int v = store.get(key, normal); for (int x : values) if (x == v) return v; return normal; }
        /** The explanation below the choices, null = none. */ String hint() { return help == null ? null : this == OUTPUT && direct != null ? L.t(help) + " " + (direct.isEmpty() ? L.t("direct_none") : L.t("direct_can", direct)) : L.t(help); }
        String text(int v) {
            if (this == SOUND_LANG || this == SUB_LANG || this == MENU_LANG) return v == 0 ? L.t("as_system") : DiscCore.language(LANGUAGES[v]);
            if (this == JUMP) return L.t("seconds", v); if (this == LATER) return v == 0 ? L.t("normal") : (v > 0 ? "+" : "") + v + " ms"; if (this == THREE) return v == 0 ? L.t("ask_always") : Stereo.name(v - 1);
            if (this == RESUME) return L.t(v == 0 ? "ask_always" : v == 1 ? "resume_always" : "from_start"); if (this == BUFFER) return L.t(v == 0 ? "normal" : "buffer_large"); if (this == OUTPUT) return v == 0 ? L.t("auto") : v == 1 ? L.t("stereo") : v == 2 ? L.t("surround") : L.t("direct"); if (this == HDR) return L.t(v == 1 ? "auto" : "hdr_as_sdr");
            return L.t(v == 0 ? "off" : "on");
        }
    }
    /** The formats the sound output takes undecoded, for the user to read; null = not known yet. */ static volatile String direct;
    /** Languages of discs by number, 0 = the one of the system. Only add at the end. */
    static final String[] LANGUAGES = {null, "zho", "eng", "jpn", "kor", "fra", "deu", "spa", "ita", "por", "rus", "tha", "vie", "ind", "msa", "nld", "pol", "ces", "slk", "hun", "dan", "fin", "nor", "swe", "isl", "tur", "ara", "heb", "hin", "ell", "ukr", "ron", "bul", "hrv", "slv", "cat", "est", "lav", "lit"};
    private static final String[] SHORT = {null, "zh", "en", "ja", "ko", "fr", "de", "es", "it", "pt", "ru", "th", "vi", "id", "ms", "nl", "pl", "cs", "sk", "hu", "da", "fi", "no", "sv", "is", "tr", "ar", "he", "hi", "el", "uk", "ro", "bg", "hr", "sl", "ca", "et", "lv", "lt"};
    private static int[] upTo(int n) { int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = i; return a; }
    static final Item SOUND_LANG = new Item("sound_lang", "help_lang", 0, upTo(LANGUAGES.length)), SUB_LANG = new Item("sub_lang", "help_lang", 0, upTo(LANGUAGES.length)), MENU_LANG = new Item("menu_lang", "help_lang", 0, upTo(LANGUAGES.length)), SUBS = new Item("subs", "help_subs", 0, 0, 1),
        RESUME = new Item("resume", null, 0, 0, 1, 2), JUMP = new Item("jump", null, 10, 5, 10, 15, 30, 60), SKIP = new Item("skip", "help_skip", 1, 1, 0), BUFFER = new Item("buffer", "help_buffer", 0, 0, 1),
        HDR = new Item("hdr", "help_hdr", 1, 1, 0), THREE = new Item("three", "help_three", 0, 0, 1, 2, 3, 4), RATE = new Item("rate", "help_rate", 1, 1, 0), /** TVs and boxes only. */ ENLARGE = new Item("enlarge", "help_enlarge", 0, 0, 1), OUTPUT = new Item("output", "help_output", 0, 0, 1, 2, 3), LATER = new Item("later", "help_later", 0, -300, -250, -200, -150, -100, -50, 0, 50, 100, 150, 200, 250, 300, 400, 500), INFO = new Item("info", null, 0, 1, 0);
    static final Item[] ALL = {SOUND_LANG, SUB_LANG, MENU_LANG, SUBS, RESUME, JUMP, SKIP, BUFFER, HDR, THREE, RATE, ENLARGE, OUTPUT, LATER, INFO};
    /** Those that mean something on this kind of device. */ static Item[] list(boolean tv) { if (tv) return ALL; List<Item> l = new ArrayList<Item>(Arrays.asList(ALL)); l.remove(ENLARGE); return l.toArray(new Item[0]); }
    /** A chosen language for Blu-ray (three letters) or DVD (two); normal when it is the one of the system. */
    static String language(Item i, String normal) { int n = i.now(); return n == 0 ? normal : normal.length() == 2 ? SHORT[n] : LANGUAGES[n]; }
}
