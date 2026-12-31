// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import bdjrt.awt.Image;
import java.io.IOException;
import java.util.*;

/** Plays a Video CD: its tracks, and from version 2.0 on its menus, which the format calls playback control. */
class VcdCore extends Core {
    /** "No such place" in the disc's lists. */ private static final int NONE = 0xFFFF;
    /** One track with a film. */
    private static final class Track { int first, count; VcdClip.Range range; /** Where it begins when the tracks are played as one, in ms. */ long start; /** Entry points in ms from the start of the track. */ final List<Long> marks = new ArrayList<Long>(); }
    /** One of the disc's lists: what to play, and where to go on. */
    private static final class Entry { int kind, at, number, previous = NONE, next = NONE, back = NONE, normal = NONE, late = NONE, first = 1, loops = 1; /** Playing time of each item in ms, 0 = to its end; waits in ms, -1 = for ever. */ long part, wait; int[] items = {}, to = {}; /** Places of the choices on the screen, 0 to 255 each way: x0, y0, x1, y1. */ int[][] areas; boolean choice() { return kind != 0x10; } }

    private final Udf real; private final Raw raw; private final DvdClip.Disc disc; private final DiscCore.Video video; private final Subs.Listener screen; private final DvdOverlay overlay;
    private final List<Track> tracks = new ArrayList<Track>(); /** First sector of the menu pictures. */ private int pictures; private byte[] about = {}, lists; private final Map<Integer, Entry> known = new HashMap<Integer, Entry>(); /** What the addresses in the lists are multiplied by. */ private int step = 8;
    private int menu = NONE; /** See DvdClip; kept from film to film. */ private int side;
    private final Thread clock; private volatile boolean alive = true;

    // the place on the disc
    private Entry list; private int item, chosen, round; private boolean plain, idle = true;
    /** What is playing: a track, or a menu picture when null. */ private Track track; private VcdClip clip; private long base, pos, stopAt; private boolean playing, holding, blind; private long blindAt, blindPos, openedAt, until;
    private Entry shown; private int shownChoice = -1;

    static boolean is(Udf d) throws IOException { return d.find("VCD/INFO.VCD") != null; }

    VcdCore(Udf d, DiscCore.Video video, Subs.Listener screen) throws IOException {
        real = d; raw = d instanceof Iso9660 ? ((Iso9660) d).raw() : null; if (raw == null) throw new IOException(L.t("e_vcd"));
        this.video = video; this.screen = screen; overlay = new DvdOverlay(screen); disc = new DvdClip.Disc(d);
        try { about = d.bytes("VCD/INFO.VCD"); if (about.length < 56) about = new byte[56]; step = Math.max(1, about[51] & 255); pictures = msf(about, 48); } catch (IOException e) { log("info: " + e); }
        Udf.Node dir = d.find("MPEGAV"); List<Udf.Node> films = new ArrayList<Udf.Node>(); if (dir != null) for (Map.Entry<String, Udf.Node> e : d.list(dir).entrySet()) if (!e.getValue().dir && e.getKey().matches("(AVSEQ|MUSIC)\\d+\\.(DAT|MPG)")) films.add(e.getValue());
        Collections.sort(films, new Comparator<Udf.Node>() { public int compare(Udf.Node a, Udf.Node b) { return Integer.compare(Iso9660.place(a), Iso9660.place(b)); } });
        for (Udf.Node f : films) { Track t = new Track(); t.first = Iso9660.place(f); t.count = (int) Math.min(1 << 20, (f.size + 2047) / 2048); if (t.count > 0) tracks.add(t); }
        if (tracks.isEmpty()) throw new IOException(L.t("e_missing", "MPEGAV"));
        long at = 0; for (Track t : tracks) { try { t.range = VcdClip.look(raw, t.first, t.count); } catch (IOException e) { log("track: " + e); t.range = new VcdClip.Range(raw, t.first, t.count); t.range.picture = VcdClip.FILM; } t.start = at; at += t.range.ms(); }
        marks(); for (String n : new String[]{"EXT/PSD_X.VCD", "VCD/PSD.VCD"}) try { if (d.find(n) == null) continue; lists = d.bytes(n); known.clear(); if (whole()) break; lists = null; } catch (IOException e) { log(n + ": " + e); lists = null; }
        known.clear(); if (lists != null) { Entry e = entry(0); for (int guard = 0; e != null && guard < 100 && menu == NONE; guard++) { if (e.choice()) menu = e.at; e = entry(e.next); } }
        log(tracks.size() + " tracks, " + at / 1000 + " s, " + (lists == null ? "no menus" : "lists of " + lists.length + " bytes, menu at " + (menu == NONE ? "-" : "" + menu)));
        clock = new Thread(new Runnable() { public void run() { while (alive) try { Thread.sleep(20); tick(); } catch (InterruptedException e) { return; } catch (Throwable e) { log("clock: " + e); } } }, "disc-clock");
    }
    protected void log(String s) { }
    /** The disc has nothing more to play. */ protected void ended() { }
    Udf disc() { return disc; }
    /** Pictures in 1000 seconds. */ int rate() { return tracks.get(0).range.pal ? 25000 : 29970; }

    // ---- the disc's tables
    private static int two(byte[] b, int o) { return (b[o] >> 4 & 15) * 10 + (b[o] & 15); }
    /** Sector number from minutes, seconds and frames. */
    private static int msf(byte[] b, int o) { return (two(b, o) * 60 + two(b, o + 1)) * 75 + two(b, o + 2) - 150; }
    /** Entry points of the tracks: places the makers wanted to be found, like chapters. */
    private void marks() {
        try { byte[] b = real.bytes("VCD/ENTRIES.VCD"); int n = b.length < 12 ? 0 : Math.min(500, DvdClip.u16(b, 10)); for (int i = 0; i < n && 16 + i * 4 <= b.length; i++) { int at = msf(b, 13 + i * 4); marks.add(at); for (Track t : tracks) if (at >= t.first && at < t.first + t.count) t.marks.add((at - t.first) * t.range.ms() / t.count); } } catch (IOException e) { log("entries: " + e); }
        for (Track t : tracks) if (!t.marks.isEmpty() && t.marks.get(0) < 1000) t.marks.set(0, 0L); else t.marks.add(0, 0L); /* tracks begin with a few empty sectors */
    }
    private final List<Integer> marks = new ArrayList<Integer>();
    /** Whether the lists can be read from the first one on. */
    private boolean whole() { return entry(0) != null && entry(0).kind != 0x1F; }
    private static long wait(int v) { return v == 255 ? -1 : v <= 60 ? v * 1000L : (v - 60) * 10000L + 60000; }
    /** One list; at counts in steps. Null = there is none. */
    private Entry entry(int at) {
        if (lists == null || at >= 0xFFFD || at < 0) return null; Entry e = known.get(at); if (e != null) return e; int o = at * step; byte[] b = lists;
        try {
            e = new Entry(); e.at = at; e.kind = b[o] & 255;
            if (e.kind == 0x10) { int n = b[o + 1] & 255; e.number = DvdClip.u16(b, o + 2) & 0x7FFF; e.previous = DvdClip.u16(b, o + 4); e.next = DvdClip.u16(b, o + 6); e.back = DvdClip.u16(b, o + 8); e.part = DvdClip.u16(b, o + 10) * 1000L / 15; e.wait = wait(b[o + 12] & 255); e.items = numbers(b, o + 14, n); }
            else if (e.kind == 0x18 || e.kind == 0x1A) {
                int n = b[o + 2] & 255; e.first = b[o + 3] & 255; e.number = DvdClip.u16(b, o + 4) & 0x7FFF; e.previous = DvdClip.u16(b, o + 6); e.next = DvdClip.u16(b, o + 8); e.back = DvdClip.u16(b, o + 10); e.normal = DvdClip.u16(b, o + 12); e.late = DvdClip.u16(b, o + 14); e.wait = wait(b[o + 16] & 255); e.loops = b[o + 17] & 127; e.items = numbers(b, o + 18, 1); e.to = numbers(b, o + 20, n);
                if (e.kind == 0x1A) { e.areas = new int[n][]; for (int i = 0; i < n; i++) { int q = o + 20 + n * 2 + 16 + i * 4; int[] r = {b[q] & 255, b[q + 1] & 255, b[q + 2] & 255, b[q + 3] & 255}; if (r[2] > r[0] && r[3] > r[1]) e.areas[i] = r; } for (int[] r : e.areas) if (r == null) { e.areas = null; break; } }
            } else if (e.kind != 0x1F) return null;
        } catch (IndexOutOfBoundsException x) { return null; }
        known.put(at, e); return e;
    }
    private static int[] numbers(byte[] b, int o, int n) { int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = DvdClip.u16(b, o + i * 2); return a; }

    // ---- going somewhere
    void start() { start(null); }
    /** place = where to go on, or null. */
    synchronized void start(String place) {
        clock.start(); if (place != null && place.startsWith("vcd,")) try {
            String[] s = place.split(","); int at = Integer.parseInt(s[1]), i = Integer.parseInt(s[2]); long ms = Long.parseLong(s[3]); if (s.length > 4) side = Math.max(0, Math.min(2, Integer.parseInt(s[4])));
            if (at < 0) { plain = true; whole(ms, true); return; } Entry e = entry(at); if (e != null && !e.choice() && i >= 0 && i < e.items.length) { list = e; item = i; if (play(ms)) return; }
        } catch (RuntimeException e) { log("place: " + e); }
        if (lists == null) { plain = true; whole(0, true); } else go(0);
    }
    void stop() { alive = false; clock.interrupt(); synchronized (this) { video.close(); overlay.clear(); show(null); } }
    private void halt() { idle = true; clip = null; holding = false; video.close(); show(null); ended(); }

    /** Goes to a list. False when there is none; then nothing changes. */
    private boolean go(int at) {
        for (int guard = 0; guard < 200; guard++) {
            Entry e = entry(at); if (e == null) return false; if (e.kind == 0x1F) { halt(); return true; }
            plain = false; list = e; item = 0; round = 0; holding = false; if (e.choice()) menu = at; chosen = e.normal != NONE && index(e, e.normal) >= 0 ? index(e, e.normal) : 0; log("list " + e.number + (e.choice() ? ", " + e.to.length + " choices" : ", " + e.items.length + " items"));
            if (play(0)) return true; if (e.choice()) { log("nothing to show"); clip = null; hold(-1); return true; } int next = e.next; if (entry(next) == null) { halt(); return true; } at = next;
        }
        halt(); return true;
    }
    private static int index(Entry e, int to) { for (int i = 0; i < e.to.length; i++) if (e.to[i] == to) return i; return -1; }
    /** Plays the present item of the list, or the next one that exists. */
    private boolean play(long ms) {
        for (; item < list.items.length; item++, ms = 0) {
            int id = list.items[item]; Track t = null; long from = 0; VcdClip.Range r = null;
            if (id >= 2 && id <= 99) { if (id - 2 < tracks.size()) t = tracks.get(id - 2); }
            else if (id >= 100 && id < 600) { if (id - 100 < marks.size()) { int at = marks.get(id - 100); for (Track x : tracks) if (at >= x.first && at < x.first + x.count) { t = x; from = (at - x.first) * x.range.ms() / x.count; } } }
            else if (id >= 1000 && id < 2980) try { r = VcdClip.look(raw, pictures + (id - 1000) * 150, length(id - 1000)); if (r.width == 0) r = null; } catch (IOException e) { log("picture " + (id - 999) + ": " + e); }
            if (t != null) { base = 0; open(t, t.range, Math.max(from, ms), true, list.part > 0 ? Math.max(from, ms) + list.part : Long.MAX_VALUE); return true; }
            if (r != null) { base = 0; open(null, r, 0, true, Long.MAX_VALUE); return true; }
            log("item " + id + " is not there");
        }
        return false;
    }
    /** Sectors of a menu picture or short film: those that belong together are marked in the disc's table. */
    private int length(int n) { int c = 1; while (56 + n + c < about.length && (about[56 + n + c] & 0x20) != 0) c++; return c * 150; }
    /** All tracks as one film, without the disc's lists. */
    private void whole(long ms, boolean run) { Track t = tracks.get(0); for (Track x : tracks) if (x.start <= ms) t = x; list = null; base = t.start; open(t, t.range, ms - t.start, run, Long.MAX_VALUE); }
    private void open(Track t, VcdClip.Range r, long ms, boolean run, long end) {
        track = t; clip = new VcdClip(r, overlay); clip.side = side; ms = Math.max(0, Math.min(ms, Math.max(0, clip.ms - 100))); pos = base + ms; stopAt = end; idle = holding = blind = false; playing = run; openedAt = System.nanoTime();
        video.open(disc.add(clip), ms, run, r.sound ? DvdClip.SOUND + 0xC0 : 0, DvdClip.ZERO / 2);
    }

    // ---- time
    private synchronized void tick() { try { step(); } finally { show(list != null && list.choice() && !idle ? list : null); if (++beats % 4 == 0) seen = look(); } }
    private void hold(long ms) { holding = true; until = ms < 0 ? Long.MAX_VALUE : System.nanoTime() + ms * 1000000L; idle = false; }
    private void step() {
        long now = System.nanoTime(); if (idle) return;
        if (holding) { if (playing && now >= until) { holding = false; after(); } return; }
        if (clip == null) return; long at; boolean end;
        if (!blind) {
            long p = video.position(); if (p == -2 || p == -1 && now - openedAt > 8000000000L) { blind = true; blindAt = now; blindPos = pos - base; return; } // no picture: keep time without it
            if (p < 0) return; at = p; end = video.finished();
        } else { at = blindPos + (playing ? (now - blindAt) / 1000000 : 0); end = at >= clip.ms; }
        at = Math.min(at, clip.ms); pos = base + at; if (!end && at < stopAt) return;
        if (list == null) { int i = tracks.indexOf(track) + 1; if (i >= tracks.size()) { halt(); return; } whole(tracks.get(i).start, true); return; }
        if (list.choice()) { if (track != null && (list.loops == 0 || ++round < list.loops)) { play(0); return; } if (!end) video.pause(true); hold(list.wait); return; }
        if (list.wait != 0) { if (!end) video.pause(true); hold(list.wait); return; } after();
    }
    /** What follows an item and its waiting time. */
    private void after() {
        if (list.choice()) { int to = entry(list.late) != null ? list.late : entry(list.normal) != null ? list.normal : NONE; if (to == NONE) hold(-1); else go(to); return; }
        item++; if (play(0)) return; if (!go(list.next)) halt();
    }

    // ---- choosing
    @Override Boolean menu() { return !idle && list != null && list.choice(); }
    private void press(int n) { if (n < 0 || n >= list.to.length) return; chosen = n; int to = list.to[n]; if (to >= 0xFFFD ? !go(list.normal) && !go(list.late) : !go(to)) log("choice " + (n + 1) + " leads nowhere"); }
    @Override synchronized boolean point(float x, float y) {
        if (list == null || !list.choice() || list.areas == null) return false; float px = (x - 240) * 256 / 1440, py = y * 256 / 1080;
        for (int i = 0; i < list.areas.length; i++) { int[] r = list.areas[i]; if (px >= r[0] && px <= r[2] && py >= r[1] && py <= r[3]) { press(i); return true; } } return false;
    }
    @Override synchronized void key(int k) {
        if (k == Ui.TOP || k == Ui.MENU) { if (lists == null) return; if (list != null && k == Ui.MENU && go(list.back)) return; if (menu != NONE) go(menu); else go(0); return; }
        if (idle || list == null) return; if (!list.choice()) { if (holding && k == Ui.OK) { holding = false; after(); } return; }
        if (k < 10) { press(k - list.first); return; } if (k == Ui.OK) { press(chosen); return; } int n = list.to.length; if (n == 0) return;
        if (list.areas == null) { if (k == Ui.DOWN || k == Ui.RIGHT) chosen = (chosen + 1) % n; else if (k == Ui.UP || k == Ui.LEFT) chosen = (chosen + n - 1) % n; return; }
        int[] a = list.areas[chosen]; int best = -1; long least = Long.MAX_VALUE; boolean tall = k == Ui.UP || k == Ui.DOWN; int way = k == Ui.DOWN || k == Ui.RIGHT ? 1 : -1;
        for (int i = 0; i < n; i++) { int[] r = list.areas[i]; int dx = r[0] + r[2] - a[0] - a[2], dy = r[1] + r[3] - a[1] - a[3], along = (tall ? dy : dx) * way, aside = Math.abs(tall ? dx : dy); if (i == chosen || along <= 0 || aside > along * 3) continue; long d = along + 2L * aside; if (d < least) { least = d; best = i; } }
        if (best >= 0) chosen = best;
    }
    /** Marks the choice: a frame where the disc says where its choices are, otherwise the number in a corner. */
    private void show(Entry e) {
        if (e == shown && (e == null || chosen == shownChoice)) return; shown = e; shownChoice = chosen; List<Subs.Pic> l = new ArrayList<Subs.Pic>();
        if (e != null && e.to.length > 0) {
            if (e.areas != null) { int[] r = e.areas[chosen]; int x = 240 + r[0] * 1440 / 256, y = r[1] * 1080 / 256, w = Math.max(24, (r[2] - r[0] + 1) * 1440 / 256), h = Math.max(24, (r[3] - r[1] + 1) * 1080 / 256); l.add(new Subs.Pic(frame(w, h), x, y)); }
            else l.add(new Subs.Pic(number(chosen + e.first), 1500, 60));
        }
        screen.changed(l, false);
    }
    private static final int LIGHT = 0xFFFFC83C, DARK = 0xC0000000;
    private static Image frame(int w, int h) { int[] p = new int[w * h]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int d = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y)); p[y * w + x] = d < 2 || d >= 8 && d < 10 ? DARK : d < 8 ? LIGHT : 0; } return new Image(w, h, p); }
    /** Rows of the digits 0 to 9, three points wide. */ private static final int[] DIGITS = {075557, 022222, 071747, 071717, 055711, 074717, 074757, 071111, 075757, 075717};
    private static Image number(int n) {
        String s = String.valueOf(n); int z = 14, w = (s.length() * 4 + 1) * z, h = 7 * z; int[] p = new int[w * h]; Arrays.fill(p, DARK);
        for (int i = 0; i < s.length(); i++) for (int y = 0; y < 5; y++) for (int x = 0; x < 3; x++) if ((DIGITS[s.charAt(i) - '0'] >> (4 - y) * 3 >> 2 - x & 1) != 0) for (int k = 0; k < z * z; k++) p[((y + 1) * z + k / z) * w + (i * 4 + x + 1) * z + k % z] = LIGHT;
        return new Image(w, h, p);
    }

    // ---- the player's own controls
    /** Looked at by the interface all the time, so it must never wait for the disc. */ private volatile DiscCore.State seen = new DiscCore.State(); private int beats;
    DiscCore.State state() { return seen; }
    private DiscCore.State look() {
        DiscCore.State s = new DiscCore.State(); if (idle || clip == null) return s; s.playing = playing && !holding; s.pos = pos;
        if (list == null) { Track z = tracks.get(tracks.size() - 1); s.title = 1; s.playlist = 0; s.dur = s.once = z.start + z.range.ms(); List<Long> l = new ArrayList<Long>(); for (Track t : tracks) for (long m : t.marks) l.add(t.start + m); s.chapters = longs(l); }
        else if (track == null || list.choice()) { s.playlist = 1000 + list.at; s.dur = clip.ms; return s; }
        else { s.title = s.playlist = tracks.indexOf(track) + 1; s.dur = s.once = clip.ms; s.chapters = longs(track.marks); }
        if (!clip.sounds.isEmpty()) { boolean mono = track.range.mono; String name = DiscCore.audioName(3) + " " + L.t(mono ? "mono" : "stereo"); s.audio = mono ? new String[]{name} : new String[]{name, L.t("side_left"), L.t("side_right")}; s.audioNow = mono ? 1 : side + 1; } return s;
    }
    private static long[] longs(List<Long> l) { long[] a = new long[l.size()]; for (int i = 0; i < a.length; i++) a[i] = l.get(i); return a; }
    int currentPlaylist() { return seen.playlist; }
    @Override synchronized String saved() { return idle || clip == null || track == null || list != null && list.choice() ? null : "vcd," + (list == null ? -1 : list.at) + "," + item + "," + pos + "," + side; }
    synchronized void userPause(boolean on) { if (idle || playing == !on) return; if (!blind) video.pause(on); else { blindPos = pos - base; blindAt = System.nanoTime(); } playing = !on; }
    synchronized void userSeek(long ms) { if (idle || clip == null || track == null) return; if (list == null) whole(Math.max(0, ms), true); else open(track, track.range, ms, true, stopAt); }
    synchronized void chooseAudio(int n) { side = Math.max(0, Math.min(2, n - 1)); if (clip != null) clip.side = side; } void chooseSubtitle(int n) { }
    synchronized boolean playMain() { plain = true; whole(0, true); return true; }
    synchronized String about() { return "list " + (list == null ? "-" : list.number + " item " + item) + " track " + (track == null ? "-" : "" + (tracks.indexOf(track) + 2)) + " pos " + pos + " holding " + holding + " blind " + blind + " choice " + chosen; }
}
