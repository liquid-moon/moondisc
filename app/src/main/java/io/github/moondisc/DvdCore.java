// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.IOException;
import java.util.*;

/** Plays a DVD-Video disc: its menus, titles, buttons and commands. The pictures and the sound are left to the same player as for Blu-ray discs. */
class DvdCore extends Core {
    private static final int START = 0, DISC = 1, MENUS = 2, FILM = 3, FOREVER = 255;
    /** Menu numbers fixed by the format. */ private static final int TITLE_MENU = 2, ROOT_MENU = 3;

    private final DvdClip.Disc disc; private final DiscCore.Video video; private final DvdOverlay overlay; private final Ifo main; private final Ifo[] sets; private final DvdVm vm = new DvdVm();
    private final Thread clock; private volatile boolean alive = true;

    // the place on the disc
    private int domain, set, chainNo, cell, program, angle = 1;
    private Ifo.Pgc chain; /** Start of each cell in ms, and the end of the last one. */ private long[] starts = {0};
    private long[] stamps = {};
    // what is playing: cells from..to as one clip, or a wait after them
    private DvdClip clip; private int from, to; private long base, pos, stillUntil; private boolean playing, holding, blind; private long blindAt, blindPos, openedAt; private int sound;
    private DvdOverlay.Buttons buttons; private boolean pressed; private long unpress;
    private DvdVm.Go resume; private int[] kept; private long keptMs;
    private boolean plain, idle = true, choseSound, choseSub; private long second; private int lastSub = -2; private boolean lastOn;
    private final int region;

    DvdCore(Udf real, DiscCore.Video video, Subs.Listener screen, String language, String country) throws IOException {
        this.video = video;
        overlay = new DvdOverlay(screen);
        disc = new DvdClip.Disc(real);
        main = new Ifo(table(real, "VIDEO_TS"));
        if (!main.disc) throw new IOException(L.t("e_udf", "VIDEO_TS.IFO"));
        sets = new Ifo[main.sets + 1];
        for (int i = 1; i <= main.sets; i++) try { sets[i] = new Ifo(table(real, String.format(Locale.US, "VTS_%02d_0", i))); } catch (IOException e) { log("title set " + i + ": " + e); }
        scrambled();
        region = region(country);
        int lang = code(language), land = code(country);
        int[] v = {lang, 15, 62, 1, 1, 1, 0, 1, 1 << 10, 0, 0, 0, land, 15, 0x0C00, 0x7CFC, lang, 0, lang, 0, 1 << region - 1};
        System.arraycopy(v, 0, vm.s, 0, v.length);
        clock = new Thread(new Runnable() { public void run() { while (alive) try { Thread.sleep(20); tick(); } catch (InterruptedException e) { return; } catch (Throwable e) { log("clock: " + e); } } }, "disc-clock");
    }
    /** What the user wants: languages of sound, subtitles and menus, and whether subtitles start switched on. Before start. */
    void prefer(String sound, String subs, String menu, boolean on) { vm.s[16] = code(sound); vm.s[18] = code(subs); vm.s[0] = code(menu); if (on) vm.s[2] = 64; }
    /** Pictures in 1000 seconds: a disc is for one TV system. */ int rate() { return main.menu.pal || sets.length > 1 && sets[1] != null && sets[1].film.pal ? 25000 : 29970; }
    static boolean is(Udf d) throws IOException { return d.find("VIDEO_TS/VIDEO_TS.IFO") != null; }
    /** The region a player bought in this country has. */
    private static int region(String c) {
        if ("US CA".contains(c)) return 1;
        if ("TW HK MO KR TH VN MY SG ID PH LA KH MM BN".contains(c)) return 3;
        if ("AU NZ MX AR BR CL CO PE VE EC UY PY BO CR PA GT CU DO HN NI SV".contains(c)) return 4;
        if ("RU UA BY KZ UZ IN PK BD LK NP AF MN KP".contains(c)) return 5;
        return c.equals("CN") ? 6 : 2;
    }
    private static int code(String s) { return s.length() < 2 ? 0x656E : s.charAt(0) << 8 | s.charAt(1); }
    private static byte[] table(Udf d, String name) throws IOException { try { byte[] b = d.bytes("VIDEO_TS/" + name + ".IFO"); if (b.length > 0x300 && b[0] == 'D') return b; } catch (IOException e) { if (d.find("VIDEO_TS/" + name + ".BUP") == null) throw e; } return d.bytes("VIDEO_TS/" + name + ".BUP"); }

    /** Discs with scrambled recordings are not supported. A look at a few places of every recording. */
    private void scrambled() throws IOException {
        for (int i = 0; i < sets.length; i++) for (int kind = 0; kind < 2; kind++) {
            DvdClip.Vob v = i == 0 ? kind == 0 ? vob(DISC, 0) : null : vob(kind == 0 ? MENUS : FILM, i);
            int n = v == null ? 0 : v.sectors();
            byte[] b = new byte[2048];
            for (int k = 0; k < 6 && n > 0; k++) for (int j = 1; j < 9; j += 3) { int at = (int) ((long) n * k / 6) + j; if (at >= n) continue; v.peek(at, b); if (DvdClip.scrambled(b, 0)) throw new IOException(L.t("e_css")); }
        }
    }
    private DvdClip.Vob vob(int domain, int set) throws IOException {
        List<Udf.Node> l = new ArrayList<Udf.Node>();
        if (domain != FILM) { Udf.Node n = disc.find("VIDEO_TS/" + (domain == MENUS ? String.format(Locale.US, "VTS_%02d_0", set) : "VIDEO_TS") + ".VOB"); if (n != null) l.add(n); }
        else for (int i = 1; i < 10; i++) { Udf.Node n = disc.find(String.format(Locale.US, "VIDEO_TS/VTS_%02d_%d.VOB", set, i)); if (n == null) break; l.add(n); }
        return l.isEmpty() ? null : new DvdClip.Vob(disc, l);
    }

    protected void log(String s) { }
    /** The disc has nothing more to play. */ protected void ended() { }

    Udf disc() { return disc; }
    @Override synchronized String saved() {
        if (plain || idle || domain != FILM || chain == null || clip == null || chainNo < 1) return null; StringBuilder s = new StringBuilder("dvd," + set + "," + chainNo + "," + cell + "," + pos); for (int i = 0; i < 16; i++) s.append(',').append(vm.g[i]); for (int i = 1; i < 12; i++) s.append(',').append(vm.s[i]); return s.toString();
    }
    private DvdVm.Go back(String place) {
        if (place == null || !place.startsWith("dvd,")) return null; String[] s = place.split(","); if (s.length != 32) return null; int[] v = new int[s.length]; try { for (int i = 1; i < v.length; i++) v[i] = Integer.parseInt(s[i]); } catch (NumberFormatException e) { return null; }
        if (v[1] < 1 || v[1] >= sets.length || sets[v[1]] == null || v[2] < 1 || v[2] > sets[v[1]].chains.length) return null; System.arraycopy(v, 5, vm.g, 0, 16); System.arraycopy(v, 21, vm.s, 1, 11);
        kept = new int[]{v[1], v[2], v[3], vm.s[4], vm.s[5], vm.s[6], vm.s[7], vm.s[8]}; keptMs = v[4]; return new DvdVm.Go(DvdVm.RESUME, 0, 0, 0);
    }
    void start() { start(null); } /** place = where to go on, or null. */ synchronized void start(String place) { clock.start(); if ((main.regions >> region - 1 & 1) != 0) log("the disc is meant for other regions"); DvdVm.Go g = back(place); go(g != null ? g : new DvdVm.Go(DvdVm.FIRST, 0, 0, 0)); }
    void stop() { alive = false; clock.interrupt(); synchronized (this) { video.close(); overlay.clear(); } }

    // ---- going somewhere
    /** Follows commands until something plays. */
    private void go(DvdVm.Go g) {
        for (int guard = 0; g != null; guard++) { if (guard > 500) { log("commands without end"); halt(); return; } try { g = follow(g); } catch (IOException e) { log("error " + e); halt(); return; } catch (RuntimeException e) { log("error " + e + " at " + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : "")); halt(); return; } }
    }
    private void halt() { idle = true; clip = null; holding = false; video.close(); overlay.clear(); buttons = null; ended(); }
    private Ifo.Looks looks() { return domain == DISC || domain == START ? main.menu : domain == MENUS ? sets[set].menu : sets[set].film; }
    private Ifo.Entry[] chains() {
        if (domain == FILM) return sets[set].chains;
        Map<Integer, Ifo.Entry[]> m = domain == DISC ? main.menus : sets[set].menus;
        Ifo.Entry[] e = m.get(vm.s[0]);
        return e != null ? e : m.isEmpty() ? new Ifo.Entry[0] : m.values().iterator().next();
    }
    /** Number of the chain that is a certain menu, or 0. */
    private int menu(int id) { Ifo.Entry[] e = chains(); for (int i = 0; i < e.length; i++) if ((e[i].id & 0x80) != 0 && (e[i].id & 15) == id) return i + 1; return 0; }

    /** One step. Returns the next one, or null when something plays or nothing more is to be done. */
    private DvdVm.Go follow(DvdVm.Go g) throws IOException {
        if (g.call && domain == FILM && chain != null) keep(g.back);
        int d = domain, s = set;
        switch (g.what) {
            case DvdVm.TOP_CELL: return play(cell);
            case DvdVm.NEXT_CELL: return play(cell + 1);
            case DvdVm.PREV_CELL: return play(Math.max(1, cell - 1));
            case DvdVm.TOP_PROGRAM: return program(program);
            case DvdVm.NEXT_PROGRAM: return program(program + 1);
            case DvdVm.PREV_PROGRAM: return program(Math.max(1, program - 1));
            case DvdVm.TOP_CHAIN: return chain(chainNo, 1);
            case DvdVm.NEXT_CHAIN: return chain == null || chain.next == 0 ? null : chain(chain.next, 1);
            case DvdVm.PREV_CHAIN: return chain == null || chain.previous == 0 ? null : chain(chain.previous, 1);
            case DvdVm.UP_CHAIN: return chain == null || chain.up == 0 ? null : chain(chain.up, 1);
            case DvdVm.TAIL: return tail();
            case DvdVm.CHAIN: return chain(g.a, 1);
            case DvdVm.PROGRAM: return program(g.a);
            case DvdVm.CELL: return play(g.a);
            case DvdVm.CHAPTER: { int[] c = chapter(vm.s[5], g.a); if (c == null) return null; vm.s[7] = g.a; return c[0] == chainNo ? program(c[1]) : chain(c[0], c[1]); }
            case DvdVm.RESUME: return back();
            case DvdVm.EXIT: halt(); return null;
            case DvdVm.TITLE: {
                if (g.a < 1 || g.a > main.titles.length) return lost(g, d, s);
                Ifo.Title t = main.titles[g.a - 1];
                if (t.set < 1 || t.set >= sets.length || sets[t.set] == null) return lost(g, d, s);
                domain = FILM; set = t.set; vm.s[4] = g.a; vm.s[5] = t.number; vm.s[7] = 1;
                return title(1);
            }
            case DvdVm.SET_TITLE: case DvdVm.SET_CHAPTER: {
                if (set < 1 || sets[set] == null) return lost(g, d, s);
                domain = FILM; vm.s[5] = g.a; vm.s[7] = g.what == DvdVm.SET_TITLE ? 1 : g.b;
                for (int i = 0; i < main.titles.length; i++) if (main.titles[i].set == set && main.titles[i].number == g.a) vm.s[4] = i + 1;
                return title(vm.s[7]);
            }
            case DvdVm.FIRST: domain = START; chain = main.first; chainNo = 0; if (chain == null) return new DvdVm.Go(main.titles.length > 0 ? DvdVm.TITLE : DvdVm.EXIT, 1, 0, 0); return enter(1);
            case DvdVm.DISC_MENU: case DvdVm.DISC_CHAIN: {
                domain = DISC; int n = g.what == DvdVm.DISC_CHAIN ? g.a : menu(g.a);
                return n == 0 ? lost(g, d, s) : chain(n, 1);
            }
            case DvdVm.SET_MENU: {
                if (g.b != 0) set = g.b;
                if (g.c != 0) vm.s[5] = g.c;
                if (set < 1 || set >= sets.length || sets[set] == null) return lost(g, d, s);
                domain = MENUS; int n = menu(g.a); if (n == 0) n = menu(ROOT_MENU);
                return n == 0 ? lost(g, d, s) : chain(n, 1);
            }
            default: return null;
        }
    }
    /** The place does not exist: stay where we are, or go on with the film. */
    private DvdVm.Go lost(DvdVm.Go g, int d, int s) { log("no such place: " + g); domain = d; set = s; return clip == null && !holding && g.what != DvdVm.TITLE ? new DvdVm.Go(main.titles.length > 0 ? DvdVm.TITLE : DvdVm.EXIT, 1, 0, 0) : g.what == DvdVm.TITLE && clip == null ? new DvdVm.Go(DvdVm.EXIT, 0, 0, 0) : null; }
    private int[] chapter(int title, int n) { if (set < 1 || sets[set] == null) return null; int[][][] c = sets[set].chapters; return title >= 1 && title <= c.length && n >= 1 && n <= c[title - 1].length ? c[title - 1][n - 1] : null; }
    private DvdVm.Go title(int part) throws IOException { int[] c = chapter(vm.s[5], part); return c != null ? chain(c[0], c[1]) : chain(1, 1); }

    private DvdVm.Go chain(int n, int program) throws IOException {
        Ifo.Entry[] e = chains();
        if (n < 1 || n > e.length) { log("no chain " + n + " of " + e.length); return new DvdVm.Go(DvdVm.EXIT, 0, 0, 0); }
        chain = e[n - 1].pgc; chainNo = n;
        if (domain == FILM) vm.s[6] = n;
        return enter(program);
    }
    private DvdVm.Go enter(int first) throws IOException {
        cell = 0; program = 1; clip = null; holding = false; buttons = null; overlay.highlight(null, 0, false);
        DvdVm.Go g = vm.run(chain.before);
        if (g != null) return g;
        log((domain == FILM ? "title " + vm.s[4] : domain == MENUS ? "menu of set " + set : domain == DISC ? "disc menu" : "start") + ", chain " + chainNo + ", " + chain.cells.length + " cells");
        measure();
        return program(first);
    }
    private DvdVm.Go program(int n) throws IOException { if (n < 1 || n > chain.programs.length) return tail(); program = n; return play(chain.programs[n - 1]); }
    /** What comes after the last cell. */
    private DvdVm.Go tail() {
        clip = null; holding = false;
        DvdVm.Go g = vm.run(chain.after);
        if (g != null && !(plain && g.what != DvdVm.CHAIN && g.what != DvdVm.NEXT_CHAIN)) return g;
        if (plain) return new DvdVm.Go(DvdVm.EXIT, 0, 0, 0);
        if (chain.next != 0) return new DvdVm.Go(DvdVm.CHAIN, chain.next, 0, 0);
        return new DvdVm.Go(DvdVm.EXIT, 0, 0, 0);
    }

    /** The right one of a block of angles. */
    private int angled(int n) { if (chain.cells[n - 1].block != 1) return n; int last = n; while (last < chain.cells.length && chain.cells[last - 1].block != 3) last++; angle = Math.max(1, Math.min(vm.s[3], last - n + 1)); return n + angle - 1; }
    /** The cell that follows, leaving out other angles. */
    private int after(int n) { if (chain.cells[n - 1].block == 0) return n + 1; while (n < chain.cells.length && chain.cells[n - 1].block != 3) n++; return n + 1; }
    private DvdVm.Go play(int n) throws IOException { if (n < 1 || n > chain.cells.length) return tail(); if (measured != chain) measure(); /* the commands before a chain may lead right to a cell of it */ cell = angled(n); open(starts[cell - 1], true); return null; }

    /** Finds out exactly when each cell begins, from the first and last unit of each. */
    private Ifo.Pgc measured; private void measure() throws IOException {
        measured = chain;
        int n = chain.cells.length; starts = new long[n + 1]; stamps = new long[n];
        DvdClip.Vob v = vob(domain == START ? DISC : domain, set); byte[] b = new byte[128];
        for (int i = 0; i < n; i++) {
            Ifo.Cell c = chain.cells[i]; long s = -1, e = -1;
            if (v != null) { v.peek(c.first, b); if (DvdClip.nav(b) && DvdClip.i32(b, 0x39) != 0xFFFFFFFFL) { s = DvdClip.i32(b, 0x39); v.peek(c.lastUnit, b); if (DvdClip.nav(b)) e = DvdClip.i32(b, 0x3D); } }
            long ms = s >= 0 && e > s ? (e - s) / 90 : c.ms;
            if (c.ms > ms + 500 && c.ms > ms * 1.01) ms = c.ms; // a still picture with longer sound
            stamps[i] = Math.max(0, s);
            boolean other = c.block > 1; // further angles share the time of the first
            if (other) { int f = i; while (f > 0 && chain.cells[f].block != 1) f--; starts[i] = starts[f]; starts[i + 1] = Math.max(starts[i + 1], starts[f] + ms); } else starts[i + 1] = starts[i] + ms;
        }
    }

    /** Opens the clip that holds a moment of the chain: from the cell there up to the next one that stops or has a command. */
    private void open(long ms, boolean run) throws IOException {
        DvdClip.Vob v = vob(domain == START ? DISC : domain, set); if (v == null) throw new IOException(L.t("e_missing", "VOB"));
        from = cell; to = cell; base = starts[from - 1]; List<DvdClip.Piece> l = new ArrayList<DvdClip.Piece>(); int guard = 0;
        for (int n = cell; ; ) {
            Ifo.Cell c = chain.cells[n - 1]; to = n;
            for (int[] r : places(c)) { DvdClip.Piece p = new DvdClip.Piece(); p.cell = n; p.first = r[0]; p.count = Math.min(r[1], v.sectors() - r[0]); p.shift = DvdClip.ZERO + (starts[n - 1] - base) * 90 - stamps[n - 1]; if (p.count > 0) l.add(p); }
            int next = after(n);
            if (c.still != 0 || c.command != 0 || next > chain.cells.length || ++guard > 255) break;
            n = angled(next);
        }
        if (l.isEmpty()) throw new IOException(L.t("e_cut"));
        Ifo.Looks k = looks(); Map<Integer, Integer> sounds = new LinkedHashMap<Integer, Integer>(); for (int i = 0; i < k.audio.length; i++) if (track(i) != 0) sounds.put(track(i), kind(k.audio[i]));
        clip = new DvdClip(v, l, starts[to] - base, k, sounds, overlay);
        clip.waits = chain.cells[to - 1].still != 0 || after(to) > chain.cells.length && chain.still != 0;
        overlay.clip(chain.palette, k.wide, k.pal);
        pos = ms; idle = holding = blind = false; playing = run; pressed = false; openedAt = System.nanoTime();
        streams();
        video.open(disc.add(clip), Math.max(0, ms - base), run, sound, DvdClip.ZERO / 2);
        place();
    }
    /** Sector ranges of a cell. Where other angles lie in between, the table of cells tells which parts are its own. */
    private List<int[]> places(Ifo.Cell c) {
        List<int[]> l = new ArrayList<int[]>();
        if (c.interleaved) for (int[] p : looks().places) if (p[0] == c.vob && p[1] == c.id && p[2] >= c.first && p[3] <= c.last) l.add(new int[]{p[2], p[3] - p[2] + 1});
        if (l.isEmpty()) l.add(new int[]{c.first, c.last - c.first + 1});
        Collections.sort(l, new Comparator<int[]>() { public int compare(int[] a, int[] b) { return a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0; } });
        return l;
    }

    // ---- sound and subtitles
    static int kind(Ifo.Sound s) { return s.kind == 0 ? 0x81 : s.kind == 4 ? 0xA0 : s.kind == 6 ? 0x82 : 3; }
    /** Packet id of a sound track of this chain, 0 when it has none. */
    private int track(int n) { Ifo.Looks k = looks(); if (n < 0 || n >= k.audio.length || (chain.audio[n] & 0x8000) == 0) return 0; int no = chain.audio[n] >> 8 & 7, kind = k.audio[n].kind; return DvdClip.SOUND + (kind == 0 ? 0x80 : kind == 6 ? 0x88 : kind == 4 ? 0xA0 : 0xC0) + no; }
    /** Subtitle stream for the shape of the picture, -1 when the chain has none. */
    private int picture(int n) { return n < 0 || n > 31 || chain.sub[n] >= 0 ? -1 : looks().wide ? chain.sub[n] >> 16 & 31 : chain.sub[n] >> 24 & 31; }
    private int spoken() {
        int n = vm.s[1]; if (track(n) != 0) return n;
        Ifo.Looks k = looks(); for (int i = 0; i < k.audio.length; i++) if (track(i) != 0 && k.audio[i].language.length() == 2 && code(k.audio[i].language) == vm.s[16] && k.audio[i].extra < 2) return i;
        for (int i = 0; i < 8; i++) if (track(i) != 0) return i;
        return -1;
    }
    private void streams() {
        int n = spoken(); if (domain == FILM && n >= 0) vm.s[1] = n; sound = n < 0 ? 0 : track(n);
        int p = vm.s[2] & 63; boolean on = (vm.s[2] & 64) != 0;
        if (domain != FILM) { overlay.select(Math.max(0, picture(0)), true); lastSub = -2; return; }
        if (picture(p) < 0) { p = 0; Ifo.Looks k = looks(); for (int i = 0; i < k.subs.length; i++) if (picture(i) >= 0 && k.subs[i].length() == 2 && code(k.subs[i]) == vm.s[18]) { p = i; break; } if (!on) vm.s[2] = 62; else vm.s[2] = p | 64; }
        overlay.select(picture(p), on);
    }
    /** Commands may have chosen other tracks. */
    private void follow() {
        if (domain != FILM || clip == null) return;
        int n = spoken(), id = n < 0 ? 0 : track(n); if (id != sound) { sound = id; log("audio " + n); if (!video.audio(id)) try { open(pos, playing); } catch (IOException e) { log("audio: " + e); } }
        int p = vm.s[2]; if (p != lastSub) { lastSub = p; streams(); }
    }

    // ---- time
    private void place() {
        int p = 1; for (int i = 0; i < chain.programs.length; i++) if (chain.programs[i] <= cell) p = i + 1; program = p;
        if (domain == FILM && set > 0) { int[][][] c = sets[set].chapters; int t = vm.s[5]; if (t >= 1 && t <= c.length) for (int i = 0; i < c[t - 1].length; i++) if (c[t - 1][i][0] == chainNo && c[t - 1][i][1] <= p) vm.s[7] = i + 1; }
    }
    private synchronized void tick() { try { step(); } finally { if (++beats % 4 == 0) seen = look(); } }
    private void step() {
        long now = System.nanoTime();
        if (now - second > 1000000000L) { second = now; vm.second(); if (vm.s[9] > 0 && --vm.s[9] == 0 && !idle) { go(new DvdVm.Go(DvdVm.CHAIN, vm.s[10], 0, 0)); return; } }
        if (pressed && now > unpress) { pressed = false; mark(); }
        if (idle || clip == null) return;
        if (holding) { overlay.time(clip.ms); buttons(clip.ms); if (holding && stillUntil != Long.MAX_VALUE && playing && now >= stillUntil) { holding = false; go(done()); } return; }
        long at; boolean end;
        if (!blind) {
            long p = video.position();
            if (p == -2 || p == -1 && now - openedAt > 8000000000L) { blind = true; blindAt = now; blindPos = pos - base; return; } // no picture: keep time without it
            if (p < 0) return;
            at = p; end = video.finished();
        } else { at = blindPos + (playing ? (now - blindAt) / 1000000 : 0); end = at >= clip.ms; }
        at = Math.min(at, clip.ms); pos = base + at;
        int n = from; for (int i = from; i <= to; i = after(i)) if (starts[i - 1] <= pos) n = i; else break; n = Math.min(to, angled(n)); if (n != cell) { cell = n; place(); }
        DvdClip was = clip; overlay.time(at); buttons(at); if (clip != was || idle) return;
        follow();
        if (!end || clip != was) return;
        cell = to; int still = chain.cells[to - 1].still; if (still == 0 && after(to) > chain.cells.length && chain.cells[to - 1].command == 0) still = chain.still;
        if (still != 0 && !plain) { holding = true; stillUntil = still == FOREVER ? Long.MAX_VALUE : now + still * 1000000000L; return; }
        go(done());
    }
    /** After the last cell of a clip. */
    private DvdVm.Go done() {
        int k = chain.cells[to - 1].command;
        if (k > 0 && k <= chain.inside.length) { DvdVm.Go g = vm.run(new long[]{chain.inside[k - 1]}); if (g != null && (!plain || g.what < DvdVm.RESUME)) return g; }
        return after(to) > chain.cells.length ? new DvdVm.Go(DvdVm.TAIL, 0, 0, 0) : new DvdVm.Go(DvdVm.CELL, after(to), 0, 0);
    }

    // ---- buttons
    private int chosen() { return vm.s[8] >> 10 & 63; }
    private void mark() { overlay.highlight(buttons, chosen(), pressed); }
    private void buttons(long at) {
        DvdOverlay.Buttons b = overlay.at(at);
        if (b != null) {
            if (b.state == 0) { if (buttons != null) { buttons = null; mark(); } }
            else if (b.state == 1 || buttons == null) {
                buttons = b; if (b.forced > 0 && b.state == 1 && b.forced != 63) vm.s[8] = b.forced << 10;
                int c = chosen(); if (c < 1 || c > b.count) vm.s[8] = 1 << 10; mark();
            } else if (b.state == 3) for (int i = 0; i < Math.min(b.count, buttons.count); i++) buttons.all[i].command = b.all[i].command;
        }
        DvdOverlay.Buttons x = buttons;
        if (x != null && at >= x.choiceEnds && x.activate > 0) { int n = x.activate == 63 ? chosen() : x.activate; x.activate = 0; press(n); }
        else if (x != null && at > x.until) { buttons = null; mark(); }
    }
    private void press(int n) {
        DvdOverlay.Buttons b = buttons; if (b == null || n < 1 || n > b.count) return;
        vm.s[8] = n << 10; pressed = true; unpress = System.nanoTime() + 300000000L; mark(); overlay.time(pos - base);
        DvdVm.Go g = vm.run(new long[]{b.all[n - 1].command});
        if (g == null && holding && chain.cells[to - 1].still != FOREVER) return;
        if (g != null) go(g); else follow();
    }
    @Override Boolean menu() { return buttons != null && !idle; }
    @Override synchronized boolean point(float x, float y) { int n = overlay.button(x, y); if (n == 0 || buttons == null) return false; press(n); return true; }
    @Override synchronized void key(int k) {
        if (k == Ui.TOP) { call(new DvdVm.Go(DvdVm.DISC_MENU, TITLE_MENU, 0, 0)); return; }
        if (k == Ui.MENU) { if (domain != FILM && kept != null) go(new DvdVm.Go(DvdVm.RESUME, 0, 0, 0)); else if (domain == FILM && set > 0 && !sets[set].menus.isEmpty()) call(new DvdVm.Go(DvdVm.SET_MENU, ROOT_MENU, 0, 0)); else call(new DvdVm.Go(DvdVm.DISC_MENU, TITLE_MENU, 0, 0)); return; }
        DvdOverlay.Buttons b = buttons;
        if (b == null) { if (holding && k == Ui.OK) { holding = false; go(done()); } return; }
        if (k < 10) { if (k >= 1 && k <= b.numbered) press(k); return; }
        int c = chosen(); if (c < 1 || c > b.count) c = 1; DvdOverlay.Button x = b.all[c - 1];
        if (k == Ui.OK) { press(c); return; }
        int n = k == Ui.UP ? x.up : k == Ui.DOWN ? x.down : k == Ui.LEFT ? x.left : k == Ui.RIGHT ? x.right : 0;
        if (n < 1 || n > b.count || n == c) return;
        vm.s[8] = n << 10; mark(); if (b.all[n - 1].auto) press(n);
    }
    /** Calls up a menu from the remote; the film can go on afterwards. */
    private void call(DvdVm.Go g) { plain = false; int d = domain, s = set; if (g.what == DvdVm.DISC_MENU) { domain = DISC; boolean any = menu(g.a) != 0; domain = d; set = s; if (!any) { if (d == FILM && set > 0 && !sets[set].menus.isEmpty()) g = new DvdVm.Go(DvdVm.SET_MENU, ROOT_MENU, 0, 0); else return; } } g.call = true; go(g); }
    private void keep(int back) { kept = new int[]{set, chainNo, back != 0 ? back : cell, vm.s[4], vm.s[5], vm.s[6], vm.s[7], vm.s[8]}; keptMs = back != 0 ? -1 : pos; }
    private DvdVm.Go back() throws IOException {
        if (kept == null) return lost(new DvdVm.Go(DvdVm.RESUME, 0, 0, 0), domain, set);
        int[] k = kept; long ms = keptMs; kept = null; domain = FILM; set = k[0]; for (int i = 0; i < 5; i++) if (i < 4 || vm.s[8] == 0) vm.s[4 + i] = k[3 + i];
        Ifo.Entry[] e = chains(); if (k[1] < 1 || k[1] > e.length) return new DvdVm.Go(DvdVm.EXIT, 0, 0, 0);
        chain = e[k[1] - 1].pgc; chainNo = k[1]; buttons = null; overlay.highlight(null, 0, false); measure();
        if (k[2] < 1 || k[2] > chain.cells.length) return tail(); if (ms >= 0 && ms >= starts[chain.cells.length] - 200) return tail();
        cell = k[2]; open(ms < 0 ? starts[cell - 1] : ms, true); return null;
    }

    // ---- the player's own controls
    /** Looked at by the interface all the time, so it must never wait for the disc. */ private volatile DiscCore.State seen = new DiscCore.State(); private int beats;
    DiscCore.State state() { return seen; }
    private DiscCore.State look() {
        DiscCore.State s = new DiscCore.State(); if (idle || chain == null || clip == null) return s;
        s.title = vm.s[4]; s.playlist = domain == FILM ? vm.s[4] : 1000 + chainNo; s.pos = pos; s.dur = starts[chain.cells.length]; s.once = domain == FILM ? s.dur : 0; s.playing = playing && !holding;
        if (domain != FILM) return s;
        s.chapters = new long[chain.programs.length]; for (int i = 0; i < s.chapters.length; i++) { int c = chain.programs[i]; s.chapters[i] = c >= 1 && c <= chain.cells.length ? starts[c - 1] : 0; }
        Ifo.Looks k = looks(); List<String> a = new ArrayList<String>(), t = new ArrayList<String>();
        for (int i = 0; i < k.audio.length; i++) if (track(i) != 0) { Ifo.Sound x = k.audio[i]; a.add(DiscCore.language(x.language) + "   " + DiscCore.audioName(kind(x)) + (x.channels == 1 ? " " + L.t("mono") : x.channels == 2 ? " " + L.t("stereo") : " " + L.t("surround")) + (x.extra == 3 || x.extra == 4 ? "   " + L.t("comments") : "")); if (track(i) == sound) s.audioNow = a.size(); }
        for (int i = 0; i < k.subs.length; i++) if (picture(i) >= 0) { t.add(DiscCore.language(k.subs[i]) + (k.subKinds[i] >= 13 && k.subKinds[i] <= 15 ? "   " + L.t("comments") : "")); if ((vm.s[2] & 64) != 0 && (vm.s[2] & 63) == i) s.subNow = t.size(); }
        s.audio = a.toArray(new String[0]); s.subs = t.toArray(new String[0]); return s;
    }
    int currentPlaylist() { return idle ? -1 : domain == FILM ? vm.s[4] : 1000 + chainNo; }
    synchronized void userPause(boolean on) { if (idle || playing == !on) return; if (!blind) video.pause(on); else { blindPos = pos - base; blindAt = System.nanoTime(); } playing = !on; }
    synchronized void userSeek(long ms) {
        if (idle || chain == null || clip == null) return; int n = chain.cells.length; ms = Math.max(0, Math.min(ms, starts[n] - 100)); int c = 1; for (int i = 1; i <= n; i = after(i)) if (starts[i - 1] <= ms) c = i; else break;
        cell = angled(c); try { open(ms, true); } catch (IOException e) { log("seek: " + e); }
    }
    synchronized void chooseAudio(int n) { Ifo.Looks k = looks(); for (int i = 0, c = 0; i < k.audio.length; i++) if (track(i) != 0 && ++c == n) { vm.s[1] = i; follow(); } }
    synchronized void chooseSubtitle(int n) { if (n == 0) vm.s[2] &= ~64; else { Ifo.Looks k = looks(); for (int i = 0, c = 0; i < k.subs.length; i++) if (picture(i) >= 0 && ++c == n) vm.s[2] = i | 64; } follow(); }
    /** The longest title is the film. */
    synchronized boolean playMain() {
        int best = 0; long most = 0; for (int i = 0; i < main.titles.length; i++) { Ifo.Title t = main.titles[i]; Ifo f = t.set > 0 && t.set < sets.length ? sets[t.set] : null; if (f == null || t.number < 1 || t.number > f.chapters.length) continue; long ms = 0; Set<Integer> seen = new HashSet<Integer>(); for (int[] c : f.chapters[t.number - 1]) if (c[0] >= 1 && c[0] <= f.chains.length && seen.add(c[0])) ms += f.chains[c[0] - 1].pgc.ms; if (ms > most) { most = ms; best = i + 1; } }
        if (best == 0) return false; plain = true; go(new DvdVm.Go(DvdVm.TITLE, best, 0, 0)); return true;
    }
    synchronized String about() { return "domain " + domain + " set " + set + " chain " + chainNo + " cell " + cell + " pos " + pos + " holding " + holding + " blind " + blind + " buttons " + (buttons == null ? 0 : buttons.count); }
}
