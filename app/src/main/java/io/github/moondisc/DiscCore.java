// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.util.*; import org.videolan.*; import org.videolan.bdjo.Bdjo;
/** The player side of BD-J: titles, playlists, registers, and the events a menu waits for. */
abstract class DiscCore extends Core implements Libbluray.Host {
    /** Plays one clip at a time; positions are milliseconds from the start of the clip file. */
    interface Video { void open(String stream, long startMs, boolean playing, int audioPid, long first); /** Changes the audio track without stopping; false = not possible, open again. */ boolean audio(int pid); void pause(boolean on); void close(); /** Position, or -1 while the clip has not started. -2 when it cannot be shown. */ long position(); boolean finished(); }
    /** Players that can show both eyes are told where the second one is, before open. */ interface Eyes { void second(String stream, boolean rightFirst); }
    /** Tell discs that this is a 3D player with a 3D screen. */ static volatile boolean stereo;
    private final File root; private final Video video; private final TitleInfo[] titles; private final int[] psr = new int[128], gpr = new int[4096]; private final Map<Integer, BdFiles.Playlist> cache = new HashMap<Integer, BdFiles.Playlist>();
    private BdFiles.Playlist list; private int item, nextMark, chapter = 0xffff; private long base, wait; private boolean playing, armed, blind; private long blindAt, blindPos, pos; private volatile boolean alive = true; private Thread clock; private int openAudio; /** Nobody picked a track yet: follow the language. */ private boolean autoAudio = true, autoSub = true; private int lastPts;
    DiscCore(File root, Video video, String lang, String country) throws IOException {
        this.root = root; this.video = video; byte[] ix = BdFiles.read(new File(root, "BDMV/index.bdmv")); titles = BdFiles.titles(ix); boolean uhd = ix[5] >= '3';
        int[] init = {0, 1, 1, 0xff, 2, 0x0fff0fff, 3, 1, 4, 0xffff, 5, 0xffff, 10, 0xffff, 12, 0xff, 13, 0xff, 14, 0xffff, 15, 0x11111111, 16, code(lang), 17, code(lang), 18, code(lang), 19, code(country), 20, uhd ? 2 : 1, 21, 0, 29, 3, 30, 0x1ffff, 31, uhd ? 0x0310 : 0x30200, 36, 0xffff, 37, 0xffff, 42, 0xffff, 44, 0xff}; for (int i = 0; i < init.length; i += 2) psr[init[i]] = init[i + 1]; if (uhd) psr[25] = psr[26] = psr[27] = -1; /* a player and screen for HDR, as libbluray does; otherwise discs ask for another TV */ if (stereo && !uhd) { psr[21] = 1; psr[22] = 1; psr[23] = 0x6403; psr[24] = 0x1ff; psr[31] = 0x130240; } for (int i = 48; i < 62; i++) psr[i] = -1;
    }
    /** What the user wants: languages of sound, subtitles and menus, and whether subtitles start switched on. Before start. */
    void prefer(String sound, String subs, String menu, boolean on) { psr[16] = code(sound); psr[17] = code(subs); psr[18] = code(menu); if (on) psr[2] |= 0x80000000; }
    private static int code(String s) { int c = 0; for (int i = 0; i < s.length(); i++) c = c << 8 | s.charAt(i); return c; }
    @Override String saved() {
        if (plain) synchronized (this) { return list == null || armed ? null : "plain," + pos / 45; } Hdmv h = hdmv; if (bdj || h == null) return null; int[] at = h.place(); if (at == null) return null;
        synchronized (this) { if (list == null || armed) return null; StringBuilder s = new StringBuilder("hdmv," + at[0] + "," + at[1] + "," + list.id + "," + item); for (int i = 0; i <= 12; i++) s.append(',').append(psr[i]); for (int i = 36; i <= 44; i++) s.append(',').append(psr[i]); for (int i = 0; i < gpr.length; i++) if (gpr[i] != 0) s.append(',').append(i).append(',').append(gpr[i]); return s.toString(); }
    }
    private boolean back(String place) {
        if (place != null && place.startsWith("plain,")) try { long ms = Long.parseLong(place.substring(6)); if (!playMain()) return false; userSeek(ms); return true; } catch (NumberFormatException e) { return false; } if (place == null || !place.startsWith("hdmv,")) return false; int[] was = psr.clone(); try {
            String[] s = place.split(","); int[] v = new int[s.length]; for (int i = 1; i < v.length; i++) v[i] = Integer.parseInt(s[i]); int k = 5; for (int i = 0; i <= 12; i++) psr[i] = v[k++]; for (int i = 36; i <= 44; i++) psr[i] = v[k++]; for (; k + 1 < v.length; k += 2) gpr[v[k] & 4095] = v[k + 1];
            TitleInfo t = title(psr[4]); if (t != null && t.isHdmv()) { autoAudio = autoSub = false; Hdmv h = hdmv(); if (h != null && h.back(v[1], v[2], v[3], v[4], psr[8] & 0xFFFFFFFFL)) return true; }
        } catch (RuntimeException e) { log(true, "core", "place: " + e); } log(false, "core", "the place cannot be taken again"); System.arraycopy(was, 0, psr, 0, was.length); java.util.Arrays.fill(gpr, 0); autoAudio = autoSub = true; return false;
    }
    void start(File persistent, File bindingUnit) throws IOException { start(persistent, bindingUnit, null); } /** place = where to go on, or null. */ void start(File persistent, File bindingUnit, String place) throws IOException {
        String id = "00000000000000000000000000000000"; File f = new File(root, "CERTIFICATE/id.bdmv"); if (f.isFile()) id = BdFiles.discId(BdFiles.read(f))[0]; Libbluray.host = this; Libbluray.init(1, id, root.getPath(), persistent.getPath(), bindingUnit.getPath());
        clock = new Thread(new Runnable() { public void run() { while (alive) { try { Thread.sleep(20); tick(); if (hdmv != null) hdmv.tick(); } catch (InterruptedException e) { return; } catch (Throwable e) { log(true, "clock", String.valueOf(e)); } } } }, "disc-clock"); clock.start(); if (!back(place) && play(0xffff) == 0 && play(0) == 0) playMain();
    }
    void stop() { leaveHdmv(); alive = false; clock.interrupt(); Libbluray.shutdown(); closeList(); }
    /** The subtitle track to show; pid 0 = none. first = time stamp of the clip's first picture, 45 kHz. */
    protected void subtitle(int pid, boolean on, boolean hdr, long first) { }
    /** Position in the clip, about every 20 ms while playing. */
    protected void clipTime(long ms) { }
    /** Sound from a file of its own, m = null when there is none any more; soon = something else may follow at once. first as in open. */ protected void music(BdFiles.Music m, long first, boolean moves, boolean soon) { } protected void musicMoves(boolean on) { }
    private void music() { BdFiles.Item t = list.items[item]; int n = t.music.length == 0 ? 0 : psr[1] >= 1 && psr[1] <= t.music.length ? psr[1] - 1 : 0; BdFiles.Music m = t.music.length == 0 ? null : t.music[n]; long from = 0; if (m != null) try { from = BdFiles.clipStart(BdFiles.read(new File(root, "BDMV/CLIPINF/" + m.clip + ".clpi"))); } catch (Exception e) { log(true, "core", "clip " + m.clip + ": " + e); m = null; } music(m, from, playing, false); }
    private long first; private int pid(int kind, int number) { if (list == null) return 0; int[] p = list.items[item].pids[kind]; return p.length == 0 ? 0 : p[number >= 1 && number <= p.length ? number - 1 : 0]; }
    private void showSubtitle() { int n = psr[2] & 0xfff; boolean any = list != null && n >= 1 && n <= list.items[item].pids[2].length; subtitle(any ? pid(2, n) : 0, psr[2] < 0, list != null && list.hdr, first); }
    private int byLanguage(StreamInfo[] s, int code) { for (int i = 0; i < s.length; i++) if (s[i] != null && s[i].getLang() != null && s[i].getLang().length() == 3 && code(s[i].getLang()) == code) return i + 1; return 1; }
    private void defaults() { StreamInfo[][] s = list.items[item].streams; if (autoAudio && s[1].length > 0) psr[1] = byLanguage(s[1], psr[16]); if (autoSub && s[2].length > 0) psr[2] = psr[2] & ~0xfff | byLanguage(s[2], psr[17]); }
    /** What the player's own controls show. Times in ms. */
    static final class State { int playlist = -1, title, audioNow, subNow; long pos, dur; /** Length without repeats: a menu can be one short clip, listed hundreds of times. */ long once; boolean playing; long[] chapters = new long[0]; String[] audio = new String[0], subs = new String[0]; }
    synchronized State state() {
        State s = new State(); s.title = psr[4]; if (list == null) return s; s.playlist = list.id; s.pos = pos / 45; s.dur = list.duration / 45; s.once = list.once() / 45; s.playing = playing; s.chapters = new long[list.chapters.size()]; for (int i = 0; i < s.chapters.length; i++) s.chapters[i] = list.mark[list.chapters.get(i)] / 45;
        StreamInfo[][] t = list.items[item].streams; s.audio = new String[t[1].length]; for (int i = 0; i < s.audio.length; i++) s.audio[i] = language(t[1][i].getLang()) + "   " + audioName(t[1][i].getCodingTypeValue()) + channels(t[1][i].getFormat()); s.subs = new String[t[2].length]; for (int i = 0; i < s.subs.length; i++) s.subs[i] = language(t[2][i].getLang());
        s.audioNow = s.audio.length == 0 ? 0 : psr[1] >= 1 && psr[1] <= s.audio.length ? psr[1] : 1; int n = psr[2] & 0xfff; s.subNow = psr[2] < 0 && n <= s.subs.length ? n : 0; return s;
    }
    private static String channels(int f) { return f == 1 ? " " + L.t("mono") : f == 3 ? " " + L.t("stereo") : f == 6 || f == 12 ? " " + L.t("surround") : ""; }
    private static final String[] LANG = {"eng", "en", "jpn", "ja", "kor", "ko", "fra fre", "fr", "deu ger", "de", "spa", "es", "ita", "it", "por", "pt", "rus", "ru", "tha", "th", "vie", "vi", "ind", "in", "msa may", "ms", "nld dut", "nl", "pol", "pl", "ces cze", "cs", "slk slo", "sk", "hun", "hu", "dan", "da", "fin", "fi", "nor nob", "no", "swe", "sv", "isl ice", "is", "tur", "tr", "ara", "ar", "heb", "iw", "hin", "hi", "ell gre", "el", "ukr", "uk", "ron rum", "ro", "bul", "bg", "hrv", "hr", "slv", "sl", "cat", "ca", "est", "et", "lav", "lv", "lit", "lt"};
    static String language(String c) { if (c == null || c.length() < 2) return L.t("unlabelled"); String k = c.equals("zho") || c.equals("chi") ? "zh" : c; if (c.length() > 2) for (int i = 0; i < LANG.length; i += 2) if (LANG[i].contains(c)) k = LANG[i + 1]; String s = new Locale(k).getDisplayLanguage(); return s.length() == 0 ? c : s.substring(0, 1).toUpperCase(Locale.getDefault()) + s.substring(1); }
    void chooseAudio(int n) { writeReg(1, 1, n, -1); } /** 0 = off. */ void chooseSubtitle(int n) { if (n == 0) writeReg(1, 2, 0, 0x80000000); else writeReg(1, 2, 0x80000000 | n, 0x80000fff); }
    /** Pause and seek from the player's controls. The menu is told, as with a real player. */
    void userPause(boolean on) { synchronized (this) { if (list == null || armed || playing == !on) return; playing = !on; video.pause(on); musicMoves(!on); blindAt = System.nanoTime(); blindPos = pos; } event(Libbluray.BDJ_EVENT_RATE, on ? 0 : 90000); }
    void userSeek(long ms) { seek(-1, -1, Math.max(0, ms) * 90); }
    /** The longest playlist, normally the film. -1 when there is none. */
    int mainPlaylist() { File[] f = new File(root, "BDMV/PLAYLIST").listFiles(); List<BdFiles.Playlist> all = new ArrayList<BdFiles.Playlist>(); if (f != null) { java.util.Arrays.sort(f); for (File x : f) { String n = x.getName().toLowerCase(Locale.ROOT); if (n.matches("\\d{5}\\.mpls")) { BdFiles.Playlist l = load(Integer.parseInt(n.substring(0, 5))); if (l != null) all.add(l); } } } BdFiles.Playlist m = BdFiles.film(all); return m == null ? -1 : m.id; }
    /** Plays the film without the disc's menu. */
    boolean playMain() { int id = mainPlaylist(); if (id < 0 || load(id) == null) return false; leaveHdmv(); stopBdj(); plain = true; return selectPlaylist(id, -1, -1, -1) == 1 && selectRate(1, 1) == 1; }
    private volatile boolean plain; /** A film played without a menu has ended. */ protected void ended() { }
    /** Next audio track; returns a description, or null when there is no choice. */
    String nextAudio() { StreamInfo[] s; int n; synchronized (this) { if (list == null || (s = list.items[item].streams[1]).length < 2) return null; n = psr[1] >= s.length ? 1 : psr[1] + 1; } writeReg(1, 1, n, -1); return n + "/" + s.length + " " + s[n - 1].getLang() + " " + format(s[n - 1]); }
    String nextSubtitle() { StreamInfo[] s; int n; synchronized (this) { if (list == null || (s = list.items[item].streams[2]).length == 0) return null; n = psr[2] >= 0 ? 1 : (psr[2] & 0xfff) + 1; } if (n > s.length) { writeReg(1, 2, 0, 0x80000000); return L.t("off"); } writeReg(1, 2, 0x80000000 | n, 0x80000fff); return n + "/" + s.length + " " + s[n - 1].getLang(); }
    private static String format(StreamInfo s) { return audioName(s.getCodingTypeValue()); }
    static String audioName(int t) { switch (t & 255) { case 0x80: case 0xA0: return "LPCM"; case 3: return "MPEG"; case 0x81: return "Dolby Digital"; case 0x82: return "DTS"; case 0x83: return "TrueHD"; case 0x84: return "Dolby Digital Plus"; case 0x85: case 0x86: return "DTS-HD"; default: return ""; } }
    /** One press of the BD remote, in the player core's key numbers. */
    /** Menus without Java say where their buttons are. Java menus do not, and only know the keys of a remote control. */
    @Override boolean point(float x, float y) { return hdmv != null && hdmv.active() && hdmv.point(x, y); }
    void key(int k) { boolean h = hdmv != null && hdmv.active(); if (k == 10) { if (bdj && !h && psr[4] == 0 && list != null) return; /* starting a menu again from itself leaves some of them empty */ if (h) hdmv.suspend(); play(0); return; } if (h) { hdmv.key(k); return; } if (!bdj) return; Libbluray.processEvent(Libbluray.BDJ_EVENT_VK_KEY, k | 0x80000000); Libbluray.processEvent(Libbluray.BDJ_EVENT_VK_KEY, k | 0x40000000); Libbluray.processEvent(Libbluray.BDJ_EVENT_VK_KEY, k | 0x20000000); }
    /** Lets HDMV menus read their graphics from the disc's clips. */
    boolean places() { return !bdj; }
    Udf disc; private Hdmv hdmv; private volatile boolean bdj; private boolean holding; private long holdAt;
    private Hdmv hdmv() { if (hdmv == null) try { hdmv = new Hdmv(new Hdmv.Player() {
        public int reg(int n) { return n < 0 ? psr[n & 127] : gpr[n & 4095]; } public void set(int n, int v) { writeReg(n < 0 ? 1 : 0, n & 4095 & (n < 0 ? 127 : 4095), v, -1); } public void title(int n) { if (DiscCore.this.play(n) == 0) log("title " + n + " cannot be played"); } public boolean validTitle(int n) { TitleInfo t = DiscCore.this.title(n); return t != null; }
        public boolean play(int l, int i, int m) { return selectPlaylist(l, i, m, -1) == 1 && selectRate(1, 1) == 1; }
        public boolean restore(int l, int i, long time) { BdFiles.Playlist x = load(l); if (x == null || i < 0 || i >= x.items.length) return false; long at = x.items[i].title + Math.max(0, time - x.items[i].in); return selectPlaylist(l, -1, -1, at * 2) == 1 && selectRate(1, 1) == 1; }
        public void stopList() { closeList(); } public void link(int i, int m) { seek(i, m, -1); } public void still(boolean on) { synchronized (DiscCore.this) { if (list != null && playing == on) { playing = !on; video.pause(on); blindAt = System.nanoTime(); blindPos = pos; } } } public void sound(int id) { soundEffect(id); } public void show() { bdjrt.awt.Toolkit.host.show(); } public Udf disc() { return disc; }
        public Object[] graphics() { synchronized (DiscCore.this) { if (list == null) return null; BdFiles.Item t = list.items[item]; int n = t.menuPid.length; if (n == 0) return null; int k = psr[0] >= 1 && psr[0] <= n ? psr[0] - 1 : 0; return t.menuClip[k] == null ? null : new Object[]{"BDMV/STREAM/" + t.menuClip[k] + ".m2ts", t.menuPid[k]}; } }
        public boolean hdr() { return DiscCore.this.hdr(); } public void log(String s) { DiscCore.this.log(false, "core", s); } }, BdFiles.read(new File(root, "BDMV/MovieObject.bdmv"))); } catch (Exception e) { log(true, "core", "MovieObject: " + e); } return hdmv; }
    private void leaveHdmv() { if (hdmv != null) hdmv.leave(); } private void stopBdj() { if (bdj) { event(Libbluray.BDJ_EVENT_STOP, 0); bdj = false; } }
    private void event(int e, int p) { if (bdj) Libbluray.processEvent(e, p); }
    private TitleInfo title(int n) { return n == 0xffff ? titles[titles.length - 1] : n >= 0 && n < titles.length - 1 ? titles[n] : null; }
    /** Starts a title of any kind, following simple HDMV jumps. */
    int play(int n) {
        TitleInfo t = title(n); if (t == null || !t.isBdj() && !t.isHdmv()) return 0; psr[4] = n; plain = false; if (t.isBdj()) { if (hdmv != null && hdmv.active()) { leaveHdmv(); closeList(); } bdj = true; event(Libbluray.BDJ_EVENT_START, n); return 1; }
        stopBdj(); Hdmv h = hdmv(); return h != null && h.start(t.getHdmvOID()) ? 1 : 0;
    }
    private synchronized BdFiles.Playlist load(int id) { BdFiles.Playlist l = cache.get(id); if (l == null) try { l = BdFiles.playlist(BdFiles.read(new File(root, String.format(Locale.US, "BDMV/PLAYLIST/%05d.mpls", id))), id); cache.put(id, l); } catch (Exception e) { log(true, "core", "playlist " + id + ": " + e); } return l; }
    private synchronized void closeList() { if (list != null) { video.close(); music(null, 0, false, true); } list = null; playing = armed = false; subtitle(0, false, false, 0); }
    public int selectPlaylist(int id, int playitem, int mark, long time) {
        if (id < 0) { if (bdj) closeList(); return 1; } /* a menu that was just stopped may still close its own list */ BdFiles.Playlist l = load(id); if (l == null || l.items.length == 0) return 0; long at = 0; if (playitem > 0 && playitem < l.items.length) at = l.items[playitem].title; if (mark >= 0 && mark < l.mark.length) at = l.mark[mark]; if (time >= 0) at = time / 2;
        synchronized (this) { closeList(); list = l; armed = true; locate(Math.min(at, Math.max(0, l.duration - 1))); defaults(); psr[6] = id; psr[7] = item; } log(false, "core", "playlist " + id + " at " + at / 45 + " ms"); event(Libbluray.BDJ_EVENT_PLAYLIST, id); event(Libbluray.BDJ_EVENT_PLAYITEM, item); chapters(true); return 1;
    }
    /** Sets item, position and next mark for a time in the playlist. */
    private void locate(long t) { item = 0; while (item + 1 < list.items.length && t >= list.items[item + 1].title) item++; pos = t; nextMark = 0; while (nextMark < list.mark.length && list.mark[nextMark] <= t) nextMark++; psr[8] = (int) (list.items[item].in + t - list.items[item].title); }
    private void chapters(boolean always) { int c = 0; long p; synchronized (this) { if (list == null) return; p = pos; for (int m : list.chapters) if (list.mark[m] <= p) c++; } if (c == 0 || c == chapter && !always) return; chapter = c; psr[5] = c; event(Libbluray.BDJ_EVENT_CHAPTER, c); }
    private void openItem() {
        BdFiles.Item i = list.items[item]; first = i.in; try { first = BdFiles.clipStart(BdFiles.read(new File(root, "BDMV/CLIPINF/" + i.clip + ".clpi"))); } catch (Exception e) { log(true, "core", "clip " + i.clip + ": " + e); }
        music(); base = (i.in - first) / 45; blind = holding = false; wait = System.nanoTime(); if (video instanceof Eyes) ((Eyes) video).second(i.second == null ? null : "BDMV/STREAM/" + i.second + ".m2ts", list.rightFirst); video.open("BDMV/STREAM/" + i.clip + ".m2ts", Math.max(0, base + (pos - i.title) / 45), playing, openAudio = pid(1, psr[1]), first); showSubtitle();
    }
    public int selectRate(float rate, int reason) { boolean mark = false; synchronized (this) { if (list == null || !bdj && !armed) return 1; if (reason == 2) return 1; if (reason == 1 && armed) { armed = false; playing = rate >= .5f; openItem(); mark = true; } else { boolean p = rate >= .5f; if (p != playing) { playing = p; if (!armed) { video.pause(!p); musicMoves(p); blindAt = System.nanoTime(); blindPos = pos; } } } } if (mark) chapters(true); return 1; }
    public long seek(int playitem, int mark, long time) {
        synchronized (this) { if (list == null) return -1; long t = pos; if (playitem >= 0) { if (playitem >= list.items.length) return -1; t = list.items[playitem].title; } if (mark >= 0) { if (mark >= list.mark.length) return -1; t = list.mark[mark]; } if (time >= 0) t = time / 2; locate(Math.max(0, Math.min(t, list.duration - 1))); if (!armed) openItem(); psr[7] = item; }
        event(Libbluray.BDJ_EVENT_SEEK, (int) pos); event(Libbluray.BDJ_EVENT_PLAYITEM, item); chapters(false); return pos * 2;
    }
    public synchronized long tellTime() { return pos * 2; }
    String about() { return "list " + (list == null ? "none" : "" + list.id) + " title " + psr[4] + " armed " + armed + " playing " + playing + " hold " + holding + " blind " + blind + " pos " + pos / 45; }
    /** Moves the playlist clock and tells the menu what was reached. */
    private void tick() {
        List<int[]> ev = new ArrayList<int[]>(); synchronized (this) {
            if (list == null || armed) return; BdFiles.Item i = list.items[item]; if (holding && (i.still != 1 || System.nanoTime() - holdAt < i.stillSeconds * 1000000000L)) return; long len = i.out - i.in, at; boolean end;
            if (!blind) { long p = video.position(); if (p == -2 || p == -1 && System.nanoTime() - wait > 8000000000L) { blind = true; blindAt = System.nanoTime(); blindPos = pos; return; } if (p < 0) return; clipTime(p); at = Math.max(0, (p - base) * 45); end = video.finished() || at >= len; } else { at = blindPos - i.title + (playing ? (System.nanoTime() - blindAt) * 45 / 1000000 : 0); end = at >= len; } // no picture: keep time without it
            if (end && i.still != 0 && !holding && !plain) { holding = true; holdAt = System.nanoTime(); video.pause(true); pos = i.title + len; return; } if (holding) { holding = false; end = true; }
            if (end) at = len; long t = i.title + Math.min(at, len); if (t < pos && !end) t = pos; pos = t; psr[8] = (int) (i.in + t - i.title); while (nextMark < list.mark.length && list.mark[nextMark] <= pos) ev.add(new int[]{Libbluray.BDJ_EVENT_MARK, nextMark++});
            if (end) { if (item + 1 < list.items.length) { item++; psr[7] = item; pos = list.items[item].title; openItem(); ev.add(new int[]{Libbluray.BDJ_EVENT_PLAYITEM, item}); } else { int id = list.id; list = null; playing = false; video.pause(true); music(null, 0, false, true); ev.add(new int[]{Libbluray.BDJ_EVENT_END_OF_PLAYLIST, id}); } }
            else if (++lastPts % 25 == 0) ev.add(new int[]{Libbluray.BDJ_EVENT_PTS, psr[8]});
        }
        for (int[] e : ev) { event(e[0], e[1]); if (e[0] == Libbluray.BDJ_EVENT_PLAYITEM && hdmv != null) hdmv.clipChanged(); } chapters(false); if (!ev.isEmpty() && ev.get(ev.size() - 1)[0] == Libbluray.BDJ_EVENT_END_OF_PLAYLIST) { TitleInfo t = title(psr[4]); if (plain) ended(); else if (hdmv != null && hdmv.active()) hdmv.ended(); }
    }
    /** True when the playing clip is HDR, so the menu is too. */
    synchronized boolean hdr() { return list != null && list.hdr; }
    synchronized int currentPlaylist() { return list == null ? -1 : list.id; }
    public TitleInfo[] getTitleInfos() { return titles; } public int selectTitle(int n) { return play(n); } public int selectAngle(int a) { return a == 1 ? 1 : 0; } public int soundEffect(int id) { return 0; } public long getUOMask() { return 0; } public void setUOMask(boolean a, boolean b) { } public void setKeyInterest(int m) { } public int setVirtualPackage(String p, boolean b) { return 0; }
    public PlaylistInfo getPlaylistInfo(int id) {
        BdFiles.Playlist l = load(id); if (l == null) return null; TIMark[] m = new TIMark[l.mark.length]; for (int i = 0; i < m.length; i++) m[i] = new TIMark(i, l.markType[i], l.mark[i] * 2, 0, 0, l.markItem[i]); TIClip[] c = new TIClip[l.items.length]; for (int i = 0; i < c.length; i++) { StreamInfo[][] s = l.items[i].streams; c[i] = new TIClip(i, s[0], s[1], s[2], s[3], s[5], s[4]); } return new PlaylistInfo(id, l.duration * 2, 1, m, c);
    }
    public int readReg(int isPsr, int n) { return isPsr != 0 ? psr[n & 127] : gpr[n & 4095]; }
    public int writeReg(int isPsr, int n, int v, int mask) { int[] r = isPsr != 0 ? psr : gpr; if (n < 0 || n >= r.length) return -1; if (isPsr != 0 && n == 1) autoAudio = false; if (isPsr != 0 && n == 2 && (mask & 0xfff) != 0) autoSub = false; int old = r[n]; r[n] = old & ~mask | v & mask; if (isPsr != 0 && r[n] != old) { synchronized (this) { if (n == 1 && list != null && !armed && pid(1, psr[1]) != openAudio) { log(false, "core", "audio " + psr[1]); if (pid(1, psr[1]) >= 0 && openAudio >= 0 && video.audio(pid(1, psr[1]))) openAudio = pid(1, psr[1]); else openItem(); } else if (n == 2) { log(false, "core", "subtitle " + (psr[2] & 0xfff) + (psr[2] < 0 ? " on" : " off")); showSubtitle(); } } if (n == 1) event(Libbluray.BDJ_EVENT_AUDIO_STREAM, r[n]); else if (n == 2) event(Libbluray.BDJ_EVENT_SUBTITLE, r[n]); else if (n == 14) event(Libbluray.BDJ_EVENT_SECONDARY_STREAM, r[n]); else if (n == 102) event(Libbluray.BDJ_EVENT_PSR102, r[n]); } return 0; }
    public int cacheBdRomFile(String path, String to) { try { InputStream in = new FileInputStream(new File(root, path)); try { File d = new File(to); d.getParentFile().mkdirs(); OutputStream o = new FileOutputStream(d); try { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { o.close(); } } finally { in.close(); } return 0; } catch (IOException e) { return -1; } }
    public String[] listBdFiles(String p, boolean bdRomOnly) { return new File(root, p).list(); }
    public Bdjo getBdjo(String name) { try { return BdFiles.bdjo(BdFiles.read(new File(root, "BDMV/BDJO/" + name))); } catch (Exception e) { log(true, "core", name + ": " + e); return null; } }
}
