// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
// Follows the way libbluray runs HDMV menus, Copyright (C) 2010-2021 libbluray authors and VideoLAN
package io.github.moondisc;
import bdjrt.awt.*; import java.io.IOException; import java.util.*;
/** Menus of discs without Java: runs the navigation commands and draws the button pages. Follows libbluray's hdmv_vm.c and graphics_controller.c. */
final class Hdmv {
    /** What the menu needs from the player. Register numbers of the player (not the disc's own) have the top bit set. */
    interface Player { int reg(int n); void set(int n, int v); void title(int n); boolean validTitle(int n); boolean play(int list, int item, int mark); boolean restore(int list, int item, long time); void stopList(); void link(int item, int mark); void still(boolean on); void sound(int id); void show(); Udf disc(); /** File and packet id of the menu graphics of the playing clip; null = none. */ Object[] graphics(); boolean hdr(); void log(String s); }
    private static final class Obj { boolean resume; int[] c; } private static final int P = 0x80000000, POS = 1 << 17;
    private final Player p; private final Obj[] objects; private Obj object, playing, suspended; private int pc, playingPc, suspendedPc; private boolean ig; private long rnd = System.nanoTime(); private final LinkedList<int[]> events = new LinkedList<int[]>(); private static final int END = 1, TITLE = 2, PLAY = 3, LINK_PI = 4, LINK_MK = 5, STOP = 6, STILL = 7, PAGE = 8, ENABLE = 9, DISABLE = 10, POPUP_OFF = 11, IG_END = 12, RESTORE = 13;
    private volatile boolean active; private int badLists;
    Hdmv(Player p, byte[] f) throws IOException {
        this.p = p; if (f.length < 50 || f[0] != 'M' || f[1] != 'O') throw new IOException("MovieObject.bdmv"); int o = 48, n = u16(f, o); o += 2; objects = new Obj[n]; for (int i = 0; i < n; i++) { Obj x = objects[i] = new Obj(); x.resume = f[o] < 0; int c = u16(f, o + 2); o += 4; x.c = commands(f, o, c); o += c * 12; }
    }
    private static int u16(byte[] b, int o) { return (b[o] & 255) << 8 | b[o + 1] & 255; } private static int i32(byte[] b, int o) { return u16(b, o) << 16 | u16(b, o + 2); }
    private static int[] commands(byte[] f, int o, int n) { int[] c = new int[n * 3]; for (int i = 0; i < c.length; i++) c[i] = i32(f, o + i * 4); return c; }
    // ---- called by the player
    synchronized boolean start(int id) { active = true; clearPage(); if (id < 0 || id >= objects.length) return false; events.clear(); playing = null; ig = false; object = objects[id]; pc = 0; run(); return true; }
    /** The command that plays the film: number of the object and of the line in it. Null while a menu runs. */
    synchronized int[] place() { if (!active || playing == null || object != null) return null; for (int i = 0; i < objects.length; i++) if (objects[i] == playing) return new int[]{i, playingPc}; return null; }
    /** Takes that place again, with the registers as they were. */
    synchronized boolean back(int id, int line, int list, int item, long time) { if (id < 0 || id >= objects.length || line < 0 || line >= objects[id].c.length / 3) return false; active = true; clearPage(); events.clear(); suspended = null; object = null; ig = false; if (!p.restore(list, item, time)) { active = false; return false; } playing = objects[id]; playingPc = line; load(); restoring = true; return true; }
    synchronized void leave() { active = false; object = playing = suspended = null; ig = false; events.clear(); clearPage(); } boolean active() { return active; }
    /** The playlist came to its end. */
    synchronized void ended() { if (!active) return; clearPage(); if (playing != null) { resumeFromPlay(); run(); } }
    /** Before the main menu is called up during a film, so that the menu can go back to it. */
    synchronized void suspend() { if (object == null && playing != null) { if (playing.resume) { save(); suspended = playing; suspendedPc = playingPc; } playing = null; } else if (object != null) { object = null; ig = false; } }
    synchronized boolean key(int k) { if (!active || set == null) return false; if (k == 11) { popup(!popupOn); run(); return true; } input(k); run(); return true; }
    /** A touch: chooses the button there and presses it. False when there is none. */
    synchronized boolean point(float px, float py) {
        if (!active || set == null || set.popup && !popupOn || !drawn) return false; Page g = page(); if (g == null) return false; float x = px * set.w / 1920, y = py * set.h / 1080, near = 25; int size = 0; Button hit = null, still = null;
        for (int i = 0; i < g.groups.length; i++) { Button b = active(g, i); if (b == null) continue; int w = 0, h = 0; for (int k = 0; k < 6; k += 2) { byte[] o = b.a[k] >= 0xffff ? null : set.objects.get(b.a[k]); if (o != null) { w = Math.max(w, u16(o, 0)); h = Math.max(h, u16(o, 2)); } } if (w == 0) continue; if (b.dead()) { if (x >= b.x && x < b.x + w && y >= b.y && y < b.y + h && (still == null || w * h < still.w * still.h)) { still = b; b.w = w; b.h = h; } continue; } float dx = Math.max(0, Math.max(b.x - x, x - b.x - w)), dy = Math.max(0, Math.max(b.y - y, y - b.y - h)), d = Math.max(dx, dy); if (d < near || d == near && hit != null && w * h < size) { near = d; size = w * h; hit = b; } }
        if (hit == null && still != null) { // a picture that stands for a choice made with the arrow keys: go one step towards it
            Button c = g.find(psr(10)); if (c == null || in != null || out != null) return false; float ax = x - c.x - 40, ay = y - c.y - 20; int k = Math.abs(ax) > Math.abs(ay) ? ax > 0 ? 15 : 14 : ay > 0 ? 13 : 12, to = k == 15 ? c.right : k == 14 ? c.left : k == 13 ? c.down : c.up; if (to == c.id || to == 0xffff) return false; input(k); run(); return true;
        }
        if (hit == null) return false; touch(); if (in != null || out != null) return true; int before = psr(10); boolean other = hit.id != before; if (other) select(hit.id); if (hit.auto) { if (other) render(0xffff, true); } else { render(hit.id, false); if (hit.soundActivate < 255) p.sound(hit.soundActivate); execute(hit); } run(); if (other && set != null && page() == g && psr(10) == hit.id && hit.alone() && g.find(before) != null) { select(before); render(0xffff, false); } return true;
    }
    /** Timers and animations; also picks up graphics that finished loading. */
    synchronized void tick() { if (!active) return; Set2 s = loaded; if (s != null) { loaded = null; if (s.serial == serial) { set = s; dirty = true; selectPage(0, false); render(0xffff, true); } } if (set != null) { animate(); timers(); } if (object != null) run(); flush(); }
    // ---- registers
    private int read(int r) { return (r & P) != 0 ? p.reg(r) : p.reg(r & 4095); } private int psr(int n) { return p.reg(P | n); } private void psr(int n, int v) { p.set(P | n, v); }
    private void save() { for (int i = 0; i < 5; i++) psr(36 + i, psr(4 + i)); for (int i = 0; i < 3; i++) psr(42 + i, psr(10 + i)); savedEnabled = enabled == null ? null : enabled.clone(); }
    private void resetSaved() { psr(36, 0xffff); psr(37, 0xffff); psr(38, 0); psr(39, 0); psr(40, 0); psr(42, 0xffff); psr(43, 0); psr(44, 0xff); }
    // ---- commands
    private void event(int... e) { events.add(e); }
    private void run() {
        for (int guard = 0; guard < 200; guard++) { while (!events.isEmpty()) { handle(events.removeFirst()); if (!active) return; } if (object == null) return; for (int n = 0; n < 100000 && events.isEmpty() && object != null; n++) { if (pc < 0 || pc >= object.c.length / 3) { if (ig) event(IG_END); object = null; ig = false; break; } step(); } }
        if (object != null) { p.log("HDMV program did not stop"); object = null; ig = false; }
    }
    private static long un(int v) { return v & 0xFFFFFFFFL; }
    private void step() {
        int w = object.c[pc * 3], a = object.c[pc * 3 + 1], b = object.c[pc * 3 + 2], count = w >>> 29, group = w >>> 27 & 3, sub = w >>> 24 & 7, branch = w >>> 16 & 15, cmp = w >>> 8 & 15, op = w & 31; boolean ia = (w >>> 23 & 1) != 0, ib = (w >>> 22 & 1) != 0, sys = group == 2 && sub == 1;
        int d = count > 0 ? operand(a, ia, sys, op) : 0, s = count > 1 ? operand(b, ib, sys, op) : 0; boolean next = true;
        if (group == 0) { if (sub == 0) { if (branch == 1) pc = d - 1; else if (branch == 2) pc = POS; }
            else if (sub == 1) { if (branch == 0) next = !jump(d); else if (branch == 1) jumpTitle(d); else if (branch == 2) { if (d >= 0 && d < objects.length) { suspendObject(); next = !jump(d); } } else if (branch == 3) { if (p.validTitle(d)) { suspendObject(); event(TITLE, d); } } else if (branch == 4) { resume(); next = false; } }
            else if (sub == 2) { if (branch < 3) { if (!ig) { event(PLAY, d, branch == 1 ? s : -1, branch == 2 ? s : -1); if (playing == null) { playing = object; playingPc = pc; object = null; return; } } } else if (branch == 3) { if (ig) { event(STOP); if (resumeFromPlay()) next = false; } } else if (branch == 4 && ig) event(LINK_PI, d); else if (branch == 5 && ig) event(LINK_MK, d); } }
        else if (group == 1) { long x = un(d), y = un(s); boolean t = cmp == 1 ? (d & ~s) == 0 : cmp == 2 ? x == y : cmp == 3 ? x != y : cmp == 4 ? x >= y : cmp == 5 ? x > y : cmp == 6 ? x <= y : cmp != 7 || x < y; if (!t) pc++; }
        else if (sub == 0) { long x = un(d), y = un(s), r = x; int back = s; switch (op) { case 1: r = y; break; case 2: r = y; back = d; break; case 3: r = Math.min(0xFFFFFFFFL, x + y); break; case 4: r = Math.max(0, x - y); break; case 5: r = x == 0 || y <= 0xFFFFFFFFL / x ? x * y : 0xFFFFFFFFL; break; case 6: r = y > 0 ? x / y : 0xFFFFFFFFL; break; case 7: r = y > 0 ? x % y : 0xFFFFFFFFL; break; case 8: rnd = rnd * 6364136223846793005L + 1; r = y == 0 ? 1 : (rnd >>> 32) % y + 1; break; case 9: r = x & y; break; case 10: r = x | y; break; case 11: r = x ^ y; break; case 12: r = x | 1L << (y & 31); break; case 13: r = x & ~(1L << (y & 31)); break; case 14: r = y > 31 ? 0 : x << y & 0xFFFFFFFFL; break; case 15: r = y > 31 ? 0 : x >> y; break; }
            if ((int) r != d && !ia) store(a, (int) r); if (back != s && !ib) store(b, back); }
        else if (sub == 1) system(op, d, s);
        if (next) pc++;
    }
    private int operand(int v, boolean imm, boolean sys, int op) { if (imm) return v; if (sys && (op == 1 || op == 6)) return v & 0xf000f000 | read(v & 0xfff) & 0xfff | (read(v >>> 16 & 0xfff) & 0xfff) << 16; if (sys && op == 3) return v & 0xc0000000 | read(v & 0xfff) & 0x3fffffff; return read(v); }
    private void store(int r, int v) { if ((r & P) == 0) p.set(r & 4095, v); }
    private boolean jump(int id) { if (id < 0 || id >= objects.length) return false; event(STOP); ig = false; playing = null; pc = 0; object = objects[id]; return true; }
    private void jumpTitle(int n) { if (!p.validTitle(n)) return; suspended = null; playing = null; resetSaved(); event(TITLE, n); }
    private void suspendObject() { save(); if (ig) { if (playing == null) return; suspended = playing; suspendedPc = playingPc; playing = null; } else { if (playing != null) return; suspended = object; suspendedPc = pc; } object = null; ig = false; }
    private void resume() { if (suspended == null) { pc++; return; } Obj s = suspended; int at = suspendedPc, w = at < s.c.length / 3 ? s.c[at * 3] : 0; suspended = null; playing = null; object = null; ig = false; boolean atPlay = (w >>> 27 & 3) == 0 && (w >>> 24 & 7) == 2 && (w >>> 16 & 15) < 3; int[] r = new int[8]; for (int i = 0; i < 5; i++) r[i] = psr(36 + i); for (int i = 0; i < 3; i++) r[5 + i] = psr(42 + i); for (int i = 0; i < 5; i++) psr(4 + i, r[i]); for (int i = 0; i < 3; i++) psr(10 + i, r[5 + i]); resetSaved(); if (atPlay) { playing = s; playingPc = at; event(RESTORE, r[2], r[3], r[4]); } else { object = s; pc = at + 1; event(STOP); } }
    private boolean resumeFromPlay() { if (playing == null) return false; object = playing; pc = playingPc + 1; playing = null; ig = false; return true; }
    private void system(int op, int d, int s) {
        switch (op) {
            case 1: { if (d < 0) psr(1, d >> 16 & 0xfff); if (s < 0) psr(0, s >> 16 & 0xff); if ((s & 0x8000) != 0) psr(3, s & 0xff); int v = psr(2); if ((d & 0x8000) != 0) v = v & 0xfffff000 | d & 0xfff; psr(2, v & 0x7fffffff | (d & 0x4000) << 17); break; }
            case 3: if (ig) { event(PAGE, s & 0xc0000000 | (d & P) >>> 2 | (s & 255) << 16 | d & 0xffff); pc = POS; } else { if (d < 0) psr(10, d & 0xffff); if (s < 0) psr(11, s & 255); } break;
            case 4: if (ig) event(ENABLE, d); break; case 5: if (ig) event(DISABLE, d); break; case 7: if (ig) event(POPUP_OFF); break; case 8: if (ig) event(STILL, 1); break; case 9: if (ig) event(STILL, 0); break;
            case 6: { int v = psr(14); if (d < 0) v = v & 0xffff00ff | (d & 255) << 8; if ((d & 0x800000) != 0) v = v & 0xf0ffffff | (d >> 16 & 15) << 24; if (s < 0) v = v & 0xffffff00 | s >> 16 & 255; psr(14, v & 0x3fffffff | (d >>> 30 & 1) << 31 | (s >>> 30 & 1) << 30); break; }
        }
    }
    private void handle(int[] e) {
        switch (e[0]) {
            case TITLE: object = null; ig = false; clearPage(); p.stopList(); p.title(e[1]); break;
            case PLAY: clearPage(); if (!p.play(e[1], e[2], e[3])) { p.log("no playlist " + e[1]); if (++badLists < 10) resumeFromPlay(); } else { badLists = 0; load(); } break;
            case RESTORE: clearPage(); if (p.restore(e[1], e[2], un(e[3]))) { load(); restoring = true; } else resumeFromPlay(); break;
            case STOP: clearPage(); p.stopList(); break; case LINK_PI: p.link(e[1], -1); break; case LINK_MK: p.link(-1, e[1]); break; case STILL: p.still(e[1] == 1); break;
            case PAGE: if (set != null) setPage(e[1]); break; case ENABLE: if (set != null) enable(e[1], true); break; case DISABLE: if (set != null) enable(e[1], false); break; case POPUP_OFF: popup(false); break;
            case IG_END: if (set != null) { int b = psr(10); if ((b & 0x10000) != 0) select(b & 0xffff); else if (b == 0xffff) select(defaultButton()); render(0xffff, true); } break;
        }
    }
    // ---- menu graphics
    private static final class Button { int w, h, id, number, x, y, up, down, left, right, soundSelect, soundActivate; int[] a = new int[6]; boolean auto, repeatNormal, repeatSelected; int[] cmds; /** No neighbours: the arrow keys would never leave it again. */ boolean alone() { return (up == id || up == 0xffff) && (down == id || down == 0xffff) && (left == id || left == 0xffff) && (right == id || right == 0xffff); } /** Only a picture; its commands, if any, do nothing. */ boolean dead() { for (int c : cmds) if (c != 0) return false; return alone(); } }
    private static final class Effect { long ms; int palette; int[][] parts; } private static final class Page { int id, rate, button, palette; /** Button the page presses by itself once it is shown; 0xffff = none, 0xfffe = the chosen one. */ int press; Effect[] in, out; int[] valid; Button[][] groups; Button find(int b) { for (Button[] g : groups) for (Button x : g) if (x.id == b) return x; return null; } }
    private static final class Set2 { int serial, w = 1920, h = 1080, fps; boolean popup, done; long timeout; Page[] pages; final Map<Integer, int[]> palettes = new HashMap<Integer, int[]>(); final Map<Integer, byte[]> objects = new HashMap<Integer, byte[]>(); final LinkedHashMap<Integer, Image> cache = new LinkedHashMap<Integer, Image>(16, .75f, true); long area; java.io.ByteArrayOutputStream ics; }
    private volatile int serial; private volatile Set2 loaded; private Set2 set; private boolean popupOn, restoring, drawn, dirty, auto, fx, moving; private int[] enabled, anim, savedEnabled; private Effect[] in, out; private int effect, press = 0xffff; private long effectAt, userAt; private final List<Object[]> scene = new ArrayList<Object[]>(); private String source = "";
    private void clearPage() { serial++; loaded = null; set = null; popupOn = false; in = out = null; enabled = anim = null; userAt = 0; restoring = false; source = ""; if (drawn || !scene.isEmpty()) { scene.clear(); drawn = false; paint(); } }
    /** Called again when another clip of the same playlist begins. */
    synchronized void clipChanged() { if (!active || playing == null) return; Object[] g = p.graphics(); String s = g == null ? "" : g[0] + ":" + g[1]; if (!s.equals(source)) { clearPage(); load(); } }
    private void load() {
        final Object[] g = p.graphics(); source = g == null ? "" : g[0] + ":" + g[1]; final int id = serial; if (g == null || p.disc() == null) return; final Udf disc = p.disc(); final boolean hdr = p.hdr();
        Thread t = new Thread(new Runnable() { public void run() { try { long t0 = System.nanoTime(); Set2 s = read(disc, (String) g[0], (Integer) g[1], id, hdr); if (s != null && id == serial) { loaded = s; p.log("menu graphics: " + s.pages.length + " pages, " + s.objects.size() + " pictures, " + (s.popup ? "pop-up" : "always on") + String.format(Locale.US, ", %.0f ms", (System.nanoTime() - t0) / 1e6)); } } catch (Exception e) { p.log("menu graphics: " + e); } } }, "menu-graphics"); t.start();
    }
    private Set2 read(Udf fs, String path, int pid, int id, boolean hdr) throws IOException {
        Udf.Node n = fs.find(path); if (n == null) throw new IOException("missing " + path); Set2 s = new Set2(); s.serial = id; byte[] buf = new byte[192 * 2048], pes = null; int have = 0; long end = Math.min(n.size, 600000000L);
        for (long at = 0; at < end && id == serial; ) { int got = fs.read(n, at, buf, 0, buf.length); if (got < 192) break; at += got / 192 * 192; for (int i = 0; i + 192 <= got; i += 192) { int o = i + 4; if (((buf[o + 1] & 31) << 8 | buf[o + 2] & 255) != pid) continue; int c = buf[o + 3] >> 4 & 3, q = (c & 1) == 0 ? 188 : c == 3 ? 5 + (buf[o + 4] & 255) : 4; if (q >= 188) continue; if ((buf[o + 1] & 0x40) != 0) { pes = null; if (q > 174) continue; int l = u16(buf, o + q + 4); if (l == 0) continue; pes = new byte[l + 6]; have = 0; } if (pes == null) continue; int k = Math.min(188 - q, pes.length - have); System.arraycopy(buf, o + q, pes, have, k); have += k; if (have == pes.length) { byte[] b = pes; pes = null; for (int x = 9 + (b[8] & 255); x + 3 <= b.length; ) { int l = u16(b, x + 1); if (x + 3 + l > b.length) break; segment(s, Arrays.copyOfRange(b, x, x + 3 + l), hdr); x += 3 + l; if (s.done) return s; } } } } return null;
    }
    private void segment(Set2 s, byte[] b, boolean hdr) {
        int t = b[0] & 255; if (t == 0x14) Subs.palette(s.palettes, b, hdr); else if (t == 0x15) Subs.object(s.objects, b);
        else if (t == 0x18) { s.w = u16(b, 3); s.h = u16(b, 5); if (s.w == 0 || s.h == 0) { s.w = 1920; s.h = 1080; } s.fps = b[7] >> 4 & 15; if ((b[11] & 0x80) != 0) { s.ics = new java.io.ByteArrayOutputStream(); s.palettes.clear(); s.objects.clear(); } if (s.ics != null && s.ics.size() < CodecPlayer.MOST) s.ics.write(b, 12, b.length - 12); if ((b[11] & 0x40) != 0 && s.ics != null) try { pages(s, s.ics.toByteArray()); } catch (RuntimeException e) { p.log("menu page format: " + e); s.pages = null; } }
        else if (t == 0x80 && s.pages != null) s.done = true;
    }
    private byte[] d; private int q; private int g8() { return d[q++] & 255; } private int g16() { return g8() << 8 | g8(); } private int g24() { return g8() << 16 | g16(); }
    private synchronized void pages(Set2 s, byte[] ics) {
        d = ics; q = 3; int f = g8(); s.popup = (f & 0x40) != 0; if ((f & 0x80) == 0) q += 10; s.timeout = g24() / 90; s.pages = new Page[g8()];
        for (int i = 0; i < s.pages.length; i++) { Page g = s.pages[i] = new Page(); g.id = g8(); q += 9; g.in = effects(); g.out = effects(); g.rate = g8(); g.button = g16(); g.press = g16(); g.palette = g8(); int n = g8(); g.valid = new int[n]; g.groups = new Button[n][];
            for (int k = 0; k < n; k++) { g.valid[k] = g16(); Button[] l = g.groups[k] = new Button[g8()]; for (int m = 0; m < l.length; m++) { Button b = l[m] = new Button(); b.id = g16(); b.number = g16(); b.auto = (g8() & 128) != 0; b.x = g16(); b.y = g16(); b.up = g16(); b.down = g16(); b.left = g16(); b.right = g16(); b.a[0] = g16(); b.a[1] = g16(); b.repeatNormal = (g8() & 128) != 0; b.soundSelect = g8(); b.a[2] = g16(); b.a[3] = g16(); b.repeatSelected = (g8() & 128) != 0; b.soundActivate = g8(); b.a[4] = g16(); b.a[5] = g16(); int c = g16(); b.cmds = commands(d, q, c); q += c * 12; } } }
    }
    private Effect[] effects() { int windows = g8(); q += windows * 9; Effect[] e = new Effect[g8()]; for (int i = 0; i < e.length; i++) { Effect x = e[i] = new Effect(); x.ms = g24() / 90; x.palette = g8(); x.parts = new int[g8()][]; for (int k = 0; k < x.parts.length; k++) { int o = g16(); g8(); int f = g8(); int[] a = {o, g16(), g16(), 0, 0, -1, -1}; if ((f & 128) != 0) for (int m = 3; m < 7; m++) a[m] = g16(); x.parts[k] = a; } } return e; }
    private Page page() { int n = psr(11); if (set != null) for (Page g : set.pages) if (g.id == n) return g; return null; } private Button active(Page g, int i) { for (Button b : g.groups[i]) if (b.id == enabled[i]) return b; return null; } private static long now() { return System.nanoTime() / 1000000; }
    private int defaultButton() { Page g = page(); if (g == null || enabled == null) return 0xffff; for (int e : enabled) if (e == g.button && g.find(e) != null) return e; int cur = psr(10); for (int i = 0; i < enabled.length; i++) if (enabled[i] == cur && active(g, i) != null) return cur; for (int i = 0; i < enabled.length; i++) if (active(g, i) != null) return enabled[i]; return 0xffff; }
    private void select(int b) { Page g = page(); if (g != null) for (int i = 0; i < g.groups.length; i++) for (Button x : g.groups[i]) if (x.id == b) { anim[i] = 0; effectAt = now(); } psr(10, b); auto = false; }
    private void selectPage(int id, boolean withOut) {
        Page old = enabled == null ? null : page(); psr(11, id); Page g = page(); if (g == null) return; enabled = g.valid.clone(); anim = new int[enabled.length]; press = restoring ? 0xffff : g.press; if (restoring && savedEnabled != null && savedEnabled.length == enabled.length) enabled = savedEnabled; restoring = false; effect = 0; in = out = null; touch(); select(defaultButton()); if (withOut && old != null && old.out.length > 0) { out = old.out; effectAt = now(); } if (g.in.length > 0) { in = g.in; effectAt = now(); }
    }
    private void touch() { userAt = set != null && set.timeout > 0 && (set.popup || psr(11) != 0) ? now() + set.timeout : 0; }
    private void setPage(int v) {
        boolean pf = v < 0, still = (v & 0x40000000) != 0, bf = (v & 0x20000000) != 0; int id = v >> 16 & 255, b = v & 0xffff; if (!pf && !bf) return; if (pf) { if (id == psr(11)) return; boolean ok = false; for (Page g : set.pages) ok |= g.id == id; if (!ok) return; selectPage(id, !still); } Page g = page(); if (g == null) return;
        if (bf) { int at = -1; for (int i = 0; i < g.groups.length; i++) for (Button x : g.groups[i]) if (x.id == b) at = i; if (!pf && (at < 0 || b == psr(10))) return; if (at >= 0) { enabled[at] = b; select(b); } } render(0xffff, false);
    }
    private void enable(int b, boolean yes) { Page g = page(); if (g == null) return; int cur = psr(10); for (int i = 0; i < g.groups.length; i++) for (Button x : g.groups[i]) if (x.id == b) { if (yes) { if (enabled[i] == cur) psr(10, 0x10000 | b); enabled[i] = b; anim[i] = 0; } else { if (enabled[i] == b) enabled[i] = 0xffff; if (cur == b) psr(10, 0xffff); } return; } }
    private void popup(boolean on) { if (set == null || !set.popup) return; popupOn = on; if (on) selectPage(0, false); render(0xffff, true); }
    private void input(int k) {
        Page g = page(); if (g == null || set.popup && !popupOn || !drawn) return; touch(); if (fx || in != null || out != null) return; int cur = psr(10), next = cur, act = -1, sound = 255; Button pressed = null;
        for (int i = 0; i < g.groups.length; i++) { Button b = active(g, i); if (b == null) continue; if (k <= 9) { if (b.number == k) next = b.id; } else if (b.id == cur) { if (k == 12) next = b.up; else if (k == 13) next = b.down; else if (k == 14) next = b.left; else if (k == 15) next = b.right; else if (k == 16) { act = cur; pressed = b; sound = b.soundActivate; } } }
        if (next != cur) { boolean ok = false; for (int e : enabled) ok |= e == next; Button b = g.find(next); if (b == null || !ok && next == 0xffff) return; sound = b.soundSelect; } if (next == cur && act < 0) return; select(next); render(act < 0 ? 0xffff : act, pressed == null); if (sound < 255) p.sound(sound); if (pressed != null) execute(pressed);
    }
    private void execute(Button b) { if (b.cmds.length == 0 || object != null) return; Obj o = new Obj(); o.c = b.cmds; object = o; pc = 0; ig = true; }
    private void animate() { if (!drawn && in == null && out == null) return; long t = now(); Effect[] e = out != null ? out : in; if (e != null) { if (t < effectAt + e[effect].ms) return; effectAt += e[effect].ms; if (++effect >= e.length) { effect = 0; if (out != null) out = null; else in = null; } render(0xffff, true); } else if (moving) { Page g = page(); double f = set.fps == 1 ? 23.976 : set.fps == 2 ? 24 : set.fps == 3 ? 25 : set.fps == 6 ? 50 : set.fps == 7 ? 59.94 : 29.97; long step = g == null ? 42 : (long) (1000 / f * (g.rate + 1)); if (t >= effectAt + step) { effectAt = t - effectAt > 4 * step ? t : effectAt + step; render(0xffff, true); } } }
    private void timers() { if (userAt == 0 || now() < userAt) return; userAt = 0; if (set.popup) { popupOn = false; render(0xffff, true); } else if (psr(11) != 0) { selectPage(0, false); render(0xffff, true); } }
    private Image picture(int id, int pal) {
        if (id >= 0xffff) return null; final byte[] o = set.objects.get(id); final int[] c = set.palettes.get(pal); if (o == null || c == null) return null; int k = pal << 16 | id; Image m = set.cache.get(k); if (m != null) return m; int w = u16(o, 0), h = u16(o, 2); if (w == 0 || h == 0 || w > 4096 || h > 4096) return null; m = new Image(w, h, Subs.unpack(o, c)); m.source = new Image.Source() { public int[] pixels() { int[] x = Subs.unpack(o, c); for (int i = 0; i < x.length; i++) x[i] = Image.premultiply(x[i]); return x; } }; set.cache.put(k, m); set.area += w * (long) h; for (Iterator<Image> i = set.cache.values().iterator(); set.area > 40000000 && set.cache.size() > 1 && i.hasNext(); ) { Image x = i.next(); if (x == m) break; set.area -= x.w * (long) x.h; i.remove(); } return m;
    }
    /** Works out what the page looks like now. */
    private void render(int activated, boolean mayRun) {
        scene.clear(); dirty = true; fx = moving = false; if (set == null || set.popup && !popupOn) { drawn = false; return; } Page g = page(); if (g == null) return; Effect[] e = out != null ? out : in; if (e != null && effect < e.length) { for (int[] a : e[effect].parts) { Image m = picture(a[0], e[effect].palette); if (m != null) scene.add(a[5] < 0 ? new Object[]{m, a[1], a[2], 0, 0, m.w, m.h} : new Object[]{m, a[1], a[2], a[3], a[4], a[5], a[6]}); } drawn = true; return; }
        int cur = psr(10); Button run = null; for (int i = 0; i < g.groups.length; i++) { Button b = active(g, i); if (b == null) continue; int st = b.id == activated ? 2 : b.id == cur ? b.auto && !auto ? 2 : 1 : 0; if (b.id == cur && b.id != activated && b.auto && !auto && mayRun) run = b; int id = b.a[st * 2], last = b.a[st * 2 + 1]; boolean rep = st == 0 ? b.repeatNormal : st == 1 && b.repeatSelected; if (anim[i] >= 0) { int range = last - id; if (range > 0 && id < 0xffff && last < 0xffff) { id += anim[i] % (range + 1); anim[i]++; if (!rep) if (anim[i] > range) anim[i] = -1; else fx = true; } else anim[i] = -1; } else if (last < 0xfffe) id = last; if (anim[i] >= 0) moving = true; Image m = picture(id, g.palette); if (m != null) scene.add(new Object[]{m, b.x, b.y, 0, 0, m.w, m.h}); }
        drawn = true; if (run != null && !fx) { auto = true; execute(run); }
        else if (run == null && mayRun && !fx && press != 0xffff && object == null) { Button b = g.find(press == 0xfffe ? cur : press); boolean ok = false; if (b != null) for (int v : enabled) ok |= v == b.id; press = 0xffff; if (ok) execute(b); }
    }
    private void flush() { if (dirty) { dirty = false; paint(); } }
    private void paint() { int w = set == null ? 1920 : set.w, h = set == null ? 1080 : set.h; Graphics2D c = (Graphics2D) Component.screen.getGraphics(); c.clearRect(0, 0, 1920, 1080); for (Object[] o : scene) { Image m = (Image) o[0]; int x = (Integer) o[1], y = (Integer) o[2], sx = (Integer) o[3], sy = (Integer) o[4], sw = Math.min((Integer) o[5], m.w - sx), sh = Math.min((Integer) o[6], m.h - sy); if (sw > 0 && sh > 0) c.drawImage(m, x * 1920 / w, y * 1080 / h, (x + sw) * 1920 / w, (y + sh) * 1080 / h, sx, sy, sx + sw, sy + sh, null); } p.show(); }
}
