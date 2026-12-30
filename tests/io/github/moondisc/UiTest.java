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
            h.drive = "Slim Portable DVD Writer"; Screen.shot(u, w, high, file(to, "drive")); fits &= apart(u, w, high); h.drive = "Mass Storage Device"; h.sure = false; Screen.shot(u, w, high, file(to, "maybe")); fits &= apart(u, w, high); h.drive = null; h.sure = true;
            for (String p : new String[]{"net", "files", "kind", "more", "exit", "remote"}) {
                if (p.equals("more") || p.equals("exit") || p.equals("remote")) {
                    u.playing("Film"); set(u, "mode", 2); h.s.dur = 8160000; h.s.pos = 3725000; h.s.playlist = 800; h.s.chapters = new long[]{0, 500000, 4000000};
                    h.s.audio = new String[]{"DTS-HD " + L.t("surround")}; h.s.subs = new String[]{"PGS"};
                }
                set(u, "panel", p); set(u, "focus", "p0"); Screen.shot(u, w, high, file(to, p)); fits &= apart(u, w, high);
            }
            h.s.title = 1; set(u, "panel", null); set(u, "controls", true); set(u, "focus", "menu"); Screen.shot(u, w, high, file(to, "controls")); h.s.title = 0;
            set(u, "info", true); set(u, "panel", null); set(u, "controls", false); u.info(Arrays.asList(new String[]{L.t("st_video"), "H.264   1920×1080   23.976 fps"}, new String[]{L.t("st_decode"), L.t("by_chip")}, new String[]{L.t("st_sound"), "TrueHD   7.1 → " + L.t("stereo")}, new String[]{"FPS", "21.4   " + L.t("lost_pictures", 11), "!"}, new String[]{L.t("st_read"), "67 Mbps   " + L.t("buffer_s", 6.5)}, new String[]{L.t("st_menu"), "24 fps"}, new String[]{L.t("st_memory"), "148 / 536 MB   " + L.t("device_memory", 76)}, new String[]{"CPU", "23%"}, new String[]{"GPU", "41%"})); Screen.shot(u, w, high, file(to, "info")); set(u, "info", false);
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
            int[][] tv1 = {{22, 1920, 1080, 60000}, {23, 1920, 1080, 50000}, {24, 1600, 900, 60000}}, tv2 = {{1, 3840, 2160, 60000}, {2, 1920, 1080, 24000}, {3, 1920, 1080, 60000}}, tv3 = {{1, 1920, 1080, 60000}, {2, 1920, 2205, 60000}, {3, 1920, 2205, 23976}}, eyes = {{1, 1920, 1080, 60000}, {2, 3840, 1080, 60000}};
            check("the way to another screen", Stereo.pick(tv1)[0] == 22 && Stereo.pick(tv2)[0] == 3 && Stereo.pick(tv3)[0] == 3 && Stereo.pick(eyes)[0] == 2 && Stereo.pick(new int[][]{{1, 1920, 1080, 60000}, {2, 1280, 1470, 60000}})[0] == 2 && Stereo.gap(1280, 1470) == 30 && Stereo.pick(new int[][]{{1, 640, 480, 60000}}) == null);
            check("whole eyes only where they fit", Stereo.gap(1920, 2205) == 45 && Stereo.whole(3840, 1080) && !Stereo.whole(1920, 1080) && !Stereo.whole(3840, 2160) && !Stereo.whole(3120, 1440) && !Stereo.whole(1440, 3120) && !Stereo.whole(3840, 1600) && !Stereo.whole(1080, 1920));
            d.weak = true; q.ask3d("Film"); Screen.shot(q, 960, 540, System.getProperty("pictures") == null ? null : new File(System.getProperty("pictures"), "weak3d-" + tv + ".png")); check("a slow device is offered 2D first", get(q, "focus").equals("p0")); d.weak = false;
            q.ask3d("Film"); d.log.setLength(0); q.key(Ui.BACK); check("back leaves the disc: " + d.log, d.log.toString().contains("close"));
        }
        Ui v = new Ui(h, false, true); h.menu = false; h.s.dur = 90000; h.s.pos = 5000; h.s.playing = true; v.playing("t");
        h.log.setLength(0); v.key(Ui.NEXT);
        check("next key skips a trailer, on a phone too: " + h.log, h.log.toString().equals("seek30000 ")); h.s.dur = 7200000; h.s.pos = 5000;
        h.log.setLength(0); v.key(Ui.NEXT);
        check("in a film it is the next chapter: " + h.log, h.log.toString().equals("seek30000 "));
        Ui w = new Ui(h, true, false); w.playing("t"); h.s.dur = 7200000; h.s.pos = 60000; h.s.playing = true; h.menu = false;
        h.s.title = 1; h.log.setLength(0); w.key(Ui.UP); check("up does nothing in a film: " + h.log, h.log.length() == 0 && !(Boolean) get(w, "controls") && get(w, "panel") == null); set(w, "controls", false);
        w.key(Ui.MORE); check("holding OK is the pop-up key: " + h.log, h.log.toString().equals("disc11 ") && get(w, "panel") == null); h.menu = true; h.log.setLength(0); w.key(Ui.MORE); check("and once more: " + h.log, h.log.toString().equals("disc11 "));
        h.s.title = 0; h.s.dur = 60000; h.log.setLength(0); w.key(Ui.MORE); check("on the main menu it still opens More", "more".equals(get(w, "panel")) && h.log.length() == 0); set(w, "panel", null); set(w, "controls", false); h.menu = false; h.s.title = 1; h.s.dur = 7200000;
        w.key(Ui.OK); shot(w, h, "_"); w.key(Ui.RIGHT); w.key(Ui.RIGHT); check("the disc's menu is two steps from pause: " + get(w, "focus"), "menu".equals(get(w, "focus"))); h.log.setLength(0); w.key(Ui.OK); check("and opens: " + h.log, h.log.toString().equals("disc11 "));
        h.menu = true; h.s.title = 1; h.log.setLength(0); w.key(Ui.OK); h.t += 1000; h.s.pos += 1000; w.tick(); check("a picture the disc shows does not swallow OK: " + h.log, h.log.toString().equals("disc16 ") && (Boolean) get(w, "controls")); w.key(Ui.BACK); set(w, "controls", false);
        h.log.setLength(0); w.key(Ui.OK); h.drawn++; h.t += 1000; h.s.pos += 1000; w.tick(); check("a menu that answers keeps OK", !(Boolean) get(w, "controls"));
        h.s.title = 0; w.key(Ui.OK); h.t += 1000; h.s.pos += 1000; w.tick(); check("a slow main menu keeps OK as well", !(Boolean) get(w, "controls")); h.s.title = 1; h.menu = false;
        h.before = 5230000; w.key(Ui.DOWN); shot(w, h, "_"); h.log.setLength(0); w.key(Ui.OK); check("More goes back to where the film was left: " + h.log, h.log.toString().equals("seek5230000 ") && get(w, "panel") == null); h.before = 0; h.s.pos = 60000; set(w, "controls", false);
        w.key(Ui.STOP); shot(w, h, "_"); check("stop asks", "exit".equals(get(w, "panel"))); w.key(Ui.DOWN); shot(w, h, "_"); h.log.setLength(0); w.key(Ui.OK); check("in the middle: the disc's main menu: " + h.log, h.log.toString().equals("disc10 ") && get(w, "panel") == null);
        set(w, "panel", "remote"); set(w, "focus", "r10"); shot(w, h, "_"); h.log.setLength(0); w.key(Ui.DOWN); w.key(Ui.OK); w.key(Ui.RIGHT); w.key(Ui.OK); w.key(Ui.DOWN); w.key(Ui.OK); w.key(Ui.LEFT); w.key(Ui.OK); w.key(Ui.LEFT); w.key(Ui.OK); check("keys on the screen: " + h.log, h.log.toString().equals("disc403 disc404 disc406 disc405 disc9 ")); w.key(Ui.BACK); check("back closes them", get(w, "panel") == null);
        set(w, "panel", "remote"); set(w, "focus", "r10"); shot(w, h, "_"); h.log.setLength(0); w.key(Ui.OK); check("the pop-up key makes room for the menu: " + h.log, h.log.toString().equals("disc11 ") && get(w, "panel") == null);
        h.log.setLength(0); w.key(Ui.RIGHT); check("right jumps, Java or not", (Long) get(w, "scrub") > 0 && h.log.length() == 0); set(w, "scrub", -1L); set(w, "controls", false);
        h.log.setLength(0); w.key(Ui.OK); check("OK brings up the player's buttons, the film goes on: " + h.log, h.log.length() == 0 && (Boolean) get(w, "controls") && h.s.playing); shot(w, h, "_"); w.key(Ui.OK); check("OK once more pauses: " + h.log, h.log.toString().equals("pause "));
        w = new Ui(h, true, false); w.playing("t"); h.menu = true; h.s.playing = true; h.log.setLength(0); w.key(Ui.OK); w.key(Ui.UP); check("with its menu open the disc gets OK too: " + h.log, h.log.toString().equals("disc16 disc12 ")); h.menu = false;
        BdFiles.Music mu = new BdFiles.Music(); mu.in = 27000000; mu.out = 27000000 + 45 * 10000; mu.repeat = true; check("menu music goes round", Music.place(mu, 27000000, 25000) == 5000); mu.repeat = false; check("or stands at its end", Music.place(mu, 27000000, 25000) == 10000);
        short[] six = Arrays.copyOf(new short[]{1, 2, 3, 4, 1000, 6, 7, 11, 12, 13, 14, 2000, 16, 17}, 16); int wide = AudioPump.widen(six, 14, 0x70F);
        check("6.1 becomes 7.1: " + Arrays.toString(six), wide == 16 && Arrays.equals(six, new short[]{1, 2, 3, 4, 707, 707, 6, 7, 11, 12, 13, 14, 1414, 1414, 16, 17}));
        six = Arrays.copyOf(new short[]{1, 2, 3, 4, 5, 6, 1000}, 8); AudioPump.widen(six, 7, 0x13F); check("also with the pair behind", Arrays.equals(six, new short[]{1, 2, 3, 4, 707, 707, 5, 6}));
        final StringBuilder ways = new StringBuilder(); Runnable on = new Runnable() { public void run() { ways.append("on "); } }, over = new Runnable() { public void run() { ways.append("start "); } }; Ui.Recent left = new Ui.Recent(); left.name = "x"; left.uri = "u"; left.pos = 3600000; left.dur = 7200000;
        w = new Ui(h, true, false); w.home(); shot(w, h, "_"); Object at = get(w, "focus"); w.offer(left, on, over); shot(w, h, "_"); h.t += 60000; w.tick(); check("a film left in the middle: asked before opening, and without a time limit", "resume".equals(get(w, "panel")) && ways.length() == 0);
        w.key(Ui.OK); shot(w, h, "_"); w.offer(left, on, over); shot(w, h, "_"); w.key(Ui.DOWN); w.key(Ui.OK); check("on or from the start: " + ways, ways.toString().equals("on start ")); set(w, "focus", at); w.offer(left, on, over); shot(w, h, "_"); w.key(Ui.BACK); check("Back opens nothing and stays in the list", ways.length() == 9 && get(w, "panel") == null && at.equals(get(w, "focus")));
        Ui f = new Ui(h, false, true); f.playing("t"); shot(f, h, "_"); h.menu = true; h.places = false; h.s.title = 0; h.s.dur = 60000; h.s.pos = 1000; h.s.playing = true; float step = 540 * .12f;
        shot(f, h, "_"); h.log.setLength(0); f.down(400, 300); f.move(400 + step * 1.1f, 302); f.move(400 + step * 3.1f, 304); h.t += 100; f.move(400 + step * 5, 304); f.up(400 + step * 5, 304); check("a swipe is one step, however long: " + h.log, h.log.toString().equals("disc15 "));
        h.log.setLength(0); f.down(400, 300); f.move(400 + step * 1.1f, 302); h.t += 400; f.move(400 + step * 2, 302); f.move(400 + step * 3.1f, 304); h.t += 400; f.move(400 + step * 3.1f, 304 + step * 2); f.up(400 + step * 3.1f, 304 + step * 2); check("a finger that stays and goes on slowly takes more: " + h.log, h.log.toString().equals("disc15 disc15 disc13 "));
        h.log.setLength(0); f.down(400, 300); f.move(400 - step * 3, 300); h.t += 200; f.move(400 - step * 2.4f, 300); h.t += 900; f.tick(); String still = h.log.toString(); f.move(400 - step * 1.9f, 300); f.up(400 - step * 1.9f, 300); check("turning back stops it, and counts from where it turned: " + h.log, still.equals("disc14 ") && h.log.toString().equals("disc14 disc15 "));
        h.log.setLength(0); f.down(400, 300); f.move(418, 310); h.t += 100; f.up(418, 310); check("a tap may shake: " + h.log, h.log.length() == 0 || h.log.toString().equals("disc16 ")); set(f, "controls", false);
        h.log.setLength(0); f.down(400, 300); f.move(400, 270); f.up(400, 270); check("a short flick is one step: " + h.log, h.log.toString().equals("disc12 "));
        h.log.setLength(0); f.down(400, 300); f.move(400 - step * 1.1f, 300); h.t += 200; f.tick(); h.t += 600; f.tick(); h.t += 340; f.tick(); f.up(400 - step * 1.1f, 300); h.t += 900; f.tick(); check("held out there it goes on, and stops with the finger: " + h.log, h.log.toString().equals("disc14 disc14 disc14 "));
        h.log.setLength(0); f.touched(false); check("a tap is OK on a menu that knows no places: " + h.log, h.log.toString().equals("disc16 ")); h.places = true; h.log.setLength(0); f.touched(false); check("and nothing beside the buttons of one that does", h.log.length() == 0);
        f.down(400, 300); h.t += 600; f.tick(); f.up(400, 300); check("holding opens More on a main menu", "more".equals(get(f, "panel"))); set(f, "panel", null); set(f, "controls", false);
        h.menu = false; h.s.title = 1; h.s.dur = 7200000; h.s.pos = 600000; shot(f, h, "_"); h.log.setLength(0); f.down(400, 300); h.t += 600; f.tick(); f.up(400, 300); check("and the pop-up menu in the film: " + h.log, h.log.toString().equals("disc11 "));
        h.log.setLength(0); f.down(400, 300); f.move(430, 300); check("a little is nothing yet", h.log.length() == 0); f.move(460, 300); f.move(460 + 960 / 3f, 300); f.up(460 + 960 / 3f, 300); check("across the film: half a minute on for a third of the screen: " + h.log, h.log.toString().equals("seek630000 "));
        h.menu = false; h.places = true; h.s.playing = true; h.s.pos = 5000;
        long[] marks = h.s.chapters; String[] sound = h.s.audio; h.s.chapters = new long[35]; for (int i = 0; i < 35; i++) h.s.chapters[i] = i * 10010; h.s.audio = new String[0]; h.s.dur = 341341; h.s.pos = 5000;
        h.log.setLength(0); v.key(Ui.NEXT); check("one press passes 34 silent warnings: " + h.log, h.log.toString().equals("seek341141 "));
        h.log.setLength(0); h.s.pos = 200; h.s.dur = 51051; h.s.chapters = new long[]{0, 10010, 20020, 30030, 40040, 50000}; h.t += 1000; v.tick(); check("and the set that follows: " + h.log, h.log.toString().equals("seek50851 "));
        h.log.setLength(0); h.t += 20000; v.tick(); check("but not one that comes later: " + h.log, h.log.length() == 0);
        h.s.audio = new String[]{"English"}; h.s.pos = 200; h.log.setLength(0); v.key(Ui.NEXT); check("with sound it goes one by one: " + h.log, h.log.toString().equals("seek10010 ")); h.s.chapters = marks; h.s.audio = sound; h.s.dur = 7200000; h.s.pos = 5000;
        u.home();
        set(u, "panel", "files"); set(u, "dir", big); set(u, "focus", "p0"); set(u, "scroll", 0f); shot(u, h, "_"); u.key(Ui.NEXT);
        check("next key turns a page in lists: " + get(u, "focus"), get(u, "focus").equals("p8"));
    }
}
