// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.File;
import java.lang.reflect.Field;
import java.util.*;

/**
 * The interface without a phone: every language, the remote control, long lists.
 * Usage: UiTest path/to/app/src/main/res regular-font bold-font [folder for pictures]
 */
public class UiTest {
    static int bad;
    static void check(String what, boolean ok) { if (!ok) bad++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
    static Object get(Object o, String field) throws Exception { Field x = o.getClass().getDeclaredField(field); x.setAccessible(true); return x.get(o); }
    static void set(Ui u, String field, Object v) throws Exception { Field x = Ui.class.getDeclaredField(field); x.setAccessible(true); x.set(u, v); }
    static void shot(Ui u, FakeHost h, String name) throws Exception { Screen.shot(u, 960, 540, null); }

    /** Whether the chosen row is on the screen. */
    static boolean visible(Ui u) throws Exception {
        for (Object o : (List<?>) get(u, "hits")) if (get(o, "id").equals(get(u, "focus"))) { float t = (Float) get(o, "y"); return t >= 40 && t + (Float) get(o, "h") <= 541; }
        return false;
    }

    public static void main(String[] a) throws Exception {
        File res = new File(a[0]), pictures = a.length > 3 ? new File(a[3]) : null;
        Screen.regular = Screen.font(a[1]); Screen.bold = Screen.font(a[2]);
        Words.check(res);
        for (String x : Words.LANGUAGES) languages(res, x, pictures);
        Words.use(res, "");
        remote();
        System.out.println("failed: " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }

    /** Every page in one language: all buttons on the screen, none on top of another, no text cut off. */
    static void languages(File res, String language, File pictures) throws Exception {
        Words.use(res, language);
        String name = language.isEmpty() ? "en" : language.substring(1);
        Screen.shortened.clear();
        boolean fits = true;
        for (int k = 0; k < 2; k++) {
            boolean tv = k == 1; int w = tv ? 960 : 780, high = tv ? 540 : 360;
            FakeHost h = new FakeHost(); Ui u = new Ui(h, tv, !tv);
            h.net = new Net(new Net.Back() { public void changed() { } public void save(List<Net.Server> l) { } }, new ArrayList<Net.Server>());
            File to = pictures == null ? null : new File(pictures, name + (tv ? "-tv-" : "-phone-"));
            u.home(); Screen.shot(u, w, high, file(to, "home")); fits &= apart(u, w, high);
            h.drive = "Slim Portable DVD Writer"; Screen.shot(u, w, high, file(to, "drive")); fits &= apart(u, w, high); h.drive = null;
            for (String p : new String[]{"net", "files", "more", "exit"}) {
                if (p.equals("more") || p.equals("exit")) {
                    u.playing("Film"); set(u, "mode", 2); h.s.dur = 8160000; h.s.pos = 3725000; h.s.playlist = 800; h.s.chapters = new long[]{0, 500000, 4000000};
                    h.s.audio = new String[]{"DTS-HD " + L.t("surround")}; h.s.subs = new String[]{"PGS"};
                }
                set(u, "panel", p); set(u, "focus", "p0"); Screen.shot(u, w, high, file(to, p)); fits &= apart(u, w, high);
            }
            set(u, "info", true); set(u, "panel", null); set(u, "controls", false); u.info(Arrays.asList(new String[]{L.t("st_video"), "H.264   1920×1080   23.976 fps"}, new String[]{L.t("st_decode"), L.t("by_chip")}, new String[]{L.t("st_sound"), "TrueHD   7.1 → " + L.t("stereo")}, new String[]{"FPS", "21.4   " + L.t("lost_pictures", 11), "!"}, new String[]{L.t("st_read"), "67 Mbps   " + L.t("buffer_s", 6.5)}, new String[]{L.t("st_menu"), "24 fps"}, new String[]{"CPU", "23%"}, new String[]{"GPU", "41%"})); Screen.shot(u, w, high, file(to, "info")); set(u, "info", false);
            set(u, "mode", 0); set(u, "panel", "set"); set(u, "focus", "p0"); set(u, "scroll", 0f); Screen.shot(u, w, high, file(to, "set")); fits &= apart(u, w, high);
            for (Settings.Item i : Settings.ALL) { set(u, "item", i); set(u, "panel", "pick"); set(u, "focus", "p0"); set(u, "scroll", 0f); Screen.shot(u, w, high, file(to, "set-" + i.key)); fits &= apart(u, w, high); }
            set(u, "panel", null); u.failed(L.t("e_maybe_smb1")); Screen.shot(u, w, high, file(to, "failed")); fits &= apart(u, w, high);
        }
        check(name + ": buttons fit", fits);
        check(name + ": nothing cut off " + Screen.shortened, Screen.shortened.isEmpty());
    }
    private static File file(File to, String page) { return to == null ? null : new File(to.getPath() + page + ".png"); }
    private static boolean apart(Ui u, int w, int h) throws Exception {
        List<float[]> l = new ArrayList<>(); boolean ok = true;
        for (Object o : (List<?>) get(u, "hits")) {
            String id = (String) get(o, "id"); if (!id.matches("open|browse|net|back|share|drive")) continue;
            float[] r = {(Float) get(o, "x"), (Float) get(o, "y"), (Float) get(o, "w"), (Float) get(o, "h")};
            if (r[0] < 0 || r[1] < 0 || r[0] + r[2] > w || r[1] + r[3] > h || id.matches("open|browse|net") && r[0] < 168) { ok = false; System.out.println("     outside: " + id + " " + Arrays.toString(r)); }
            for (float[] q : l) if (r[0] < q[0] + q[2] && q[0] < r[0] + r[2] && r[1] < q[1] + q[3] && q[1] < r[1] + r[3]) { ok = false; System.out.println("     overlap: " + id); }
            l.add(r);
        }
        return ok;
    }

    /** Lists longer than the screen, skipping trailers, and Back. */
    static void remote() throws Exception {
        File big = java.nio.file.Files.createTempDirectory("many").toFile();
        for (int i = 0; i < 40; i++) new File(big, String.format("film%02d.iso", i)).createNewFile();
        FakeHost h = new FakeHost(); Ui u = new Ui(h, true, false);
        u.home(); shot(u, h, "0"); u.key(Ui.LEFT); shot(u, h, "1"); u.key(Ui.LEFT); shot(u, h, "2");
        check("left reaches the button for network drives: " + get(u, "focus"), !get(u, "focus").equals("r0"));
        for (int i = 0; i < 3; i++) { Ui.Recent r = new Ui.Recent(); r.name = "f" + i; r.uri = "u" + i; h.r.add(r); } u.home(); shot(u, h, "_");
        check("a film can be held on the start page", u.holds()); u.key(Ui.MORE); shot(u, h, "_"); check("holding OK asks: " + get(u, "panel"), "forget".equals(get(u, "panel")) && get(u, "focus").equals("p1")); u.key(Ui.UP); u.key(Ui.OK); shot(u, h, "_");
        check("and takes it off the list: " + get(u, "focus"), h.r.size() == 2 && h.r.get(0).name.equals("f1") && get(u, "focus").equals("r0"));
        set(u, "panel", "set"); set(u, "focus", "p5"); shot(u, h, "_"); u.key(Ui.OK); shot(u, h, "_"); check("the length of a jump starts at 10 s: " + get(u, "focus"), get(u, "focus").equals("p1")); u.key(Ui.DOWN); u.key(Ui.DOWN); u.key(Ui.OK); shot(u, h, "_");
        check("a setting can be changed: " + h.log, h.log.toString().contains("set:jump=30") && Settings.JUMP.now() == 30 && get(u, "panel").equals("set") && get(u, "focus").equals("p5")); u.key(Ui.BACK); shot(u, h, "_"); check("back leaves the page", get(u, "panel") == null); Settings.store.put("jump", 10); h.r.clear();
        check("disc languages", Settings.LANGUAGES.length == 39 && Settings.language(Settings.SUB_LANG, "zho").equals("zho")); Settings.store.put("sub_lang", 3); check("a chosen language: " + Settings.language(Settings.SUB_LANG, "zho") + " " + Settings.language(Settings.SUB_LANG, "zh"), Settings.language(Settings.SUB_LANG, "zho").equals("jpn") && Settings.language(Settings.SUB_LANG, "zh").equals("ja")); Settings.store.put("sub_lang", 0);
        set(u, "dir", big);
        set(u, "panel", "files"); set(u, "focus", "p0"); set(u, "scroll", 0f); shot(u, h, "3"); boolean all = true;
        for (int i = 0; i < 40; i++) { u.key(Ui.DOWN); shot(u, h, "_"); all &= visible(u); } check("40 x down reaches the last film: " + get(u, "focus"), get(u, "focus").equals("p39"));
        check("the chosen row always stays on screen", all); shot(u, h, "4last");
        for (int i = 0; i < 40; i++) { u.key(Ui.UP); shot(u, h, "_"); all &= visible(u); } check("and back up: " + get(u, "focus"), get(u, "focus").equals("p0") && all);
        for (int i = 0; i < 5; i++) { u.key(Ui.DOWN); shot(u, h, "_"); } h.log.setLength(0); u.key(Ui.OK);
        check("OK opens it: " + h.log, h.log.toString().contains("file"));
        set(u, "panel", "files"); set(u, "focus", "p0"); set(u, "scroll", 0f); shot(u, h, "_"); u.key(Ui.RIGHT); shot(u, h, "5page");
        check("right turns a page: " + get(u, "focus"), !get(u, "focus").equals("p0") && visible(u));
        for (int i = 0; i < 9; i++) u.key(Ui.RIGHT); shot(u, h, "_");
        check("paging ends at the last film: " + get(u, "focus"), get(u, "focus").equals("p39") && visible(u));
        for (int i = 0; i < 25; i++) u.key(Ui.UP); shot(u, h, "_");
        check("keys faster than drawing: " + get(u, "focus"), get(u, "focus").equals("p14") && visible(u));
        u.home(); set(u, "mode", 2);
        h.s = new DiscCore.State(); h.s.dur = 90000; h.s.pos = 5000; h.s.playing = true; h.s.chapters = new long[]{0, 30000, 60000}; u.playing("t"); shot(u, h, "_");
        h.log.setLength(0); u.key(Ui.OK);
        check("OK skips to the next trailer: " + h.log, h.log.toString().equals("seek30000 ")); h.s.pos = 70000;
        h.log.setLength(0); u.key(Ui.OK);
        check("and past the last one: " + h.log, h.log.toString().equals("seek89800 ")); h.s.pos = 5000; h.menu = true;
        h.log.setLength(0); u.key(Ui.OK);
        check("with a menu on screen OK goes to the disc: " + h.log, h.log.toString().startsWith("disc")); h.menu = false; h.s.dur = 0;
        h.log.setLength(0); u.key(Ui.OK);
        check("nothing playing, OK goes to the disc: " + h.log, h.log.toString().startsWith("disc"));
        u.playing("t"); h.s.dur = 7200000; h.menu = true;
        h.log.setLength(0); u.key(Ui.BACK);
        check("back on a menu goes to the disc first: " + h.log, h.log.toString().startsWith("disc") && get(u, "panel") == null); h.t += 1000; u.tick();
        check("then says how to leave: " + get(u, "toast"), get(u, "toast").toString().equals(L.t("back_again"))); u.key(Ui.BACK);
        check("second back asks: " + get(u, "panel"), "exit".equals(get(u, "panel")));
        for (boolean tv : new boolean[]{true, false}) {
            FakeHost d = new FakeHost(); Ui q = new Ui(d, tv, !tv); Screen.shot(q, 960, 540, null); q.playing("t"); set(q, "panel", "more"); Screen.shot(q, 960, 540, null);
            java.lang.reflect.Method rows = Ui.class.getDeclaredMethod("rows", String.class); rows.setAccessible(true); int plain = ((List<?>) rows.invoke(q, "more")).size(); d.three = true;
            check("3D is offered on 3D discs only", ((List<?>) rows.invoke(q, "more")).size() == plain + 1);
            q.ask3d("Film"); Screen.shot(q, 960, 540, System.getProperty("pictures") == null ? null : new File(System.getProperty("pictures"), "ask3d-" + tv + ".png")); check("asks before a 3D disc starts, last answer first: " + get(q, "focus"), "eyes".equals(get(q, "panel")) && get(q, "focus").equals("p1"));
            d.log.setLength(0); q.key(Ui.UP); q.key(Ui.OK); check("the answer: " + d.log, d.log.toString().contains("eyes0") && get(q, "panel") == null);
            q.playing("t"); d.t += 100000; q.tick(); d.trouble = L.t("net_lost"); check("a lost network is drawn", q.tick()); Screen.shot(q, 960, 540, System.getProperty("pictures") == null ? null : new File(System.getProperty("pictures"), "lost-" + tv + ".png")); d.trouble = null; check("and taken away again", q.tick());
            q.ask3d("Film"); d.log.setLength(0); q.key(Ui.BACK); check("back leaves the disc: " + d.log, d.log.toString().contains("close"));
        }
        Ui v = new Ui(h, false, true); h.menu = false; h.s.dur = 90000; h.s.pos = 5000; h.s.playing = true; v.playing("t");
        h.log.setLength(0); v.key(Ui.NEXT);
        check("next key skips a trailer, on a phone too: " + h.log, h.log.toString().equals("seek30000 ")); h.s.dur = 7200000; h.s.pos = 5000;
        h.log.setLength(0); v.key(Ui.NEXT);
        check("in a film it is the next chapter: " + h.log, h.log.toString().equals("seek30000 "));
        u.home();
        set(u, "panel", "files"); set(u, "dir", big); set(u, "focus", "p0"); set(u, "scroll", 0f); shot(u, h, "_"); u.key(Ui.NEXT);
        check("next key turns a page in lists: " + get(u, "focus"), get(u, "focus").equals("p8"));
    }
}
