// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.*; import android.os.*; import android.util.Log; import android.view.Surface; import android.view.SurfaceHolder; import java.io.IOException; import java.nio.ByteBuffer; import java.util.*;
/** Plays the disc's clips underneath the menu: reads the picture track itself and hands it to the device's decoder. Jumps land exactly, the same clip can start over without a gap, and nothing waits for Android's own player, which spends two seconds on every clip looking for sound. Falls back to that player (VideoPlayer) when the decoder cannot be used this way. */
final class CodecPlayer implements DiscCore.Video, DiscCore.Eyes, SurfaceHolder.Callback, Runnable {
    /** The disc itself cannot be read; another player would not help. */ private static final class Lost extends IOException { Lost(IOException e) { super(e.getMessage() == null ? e.toString() : e.getMessage(), e); } }
    /** One coded picture. */
    /** No picture of a disc is this large; damaged ones could go on forever. */ static final int MOST = 16 << 20;
    static final class Pic { byte[] d = new byte[1 << 16]; int n; long us; boolean end; }
    private static final class Job { DvdClip dvd; String second; boolean right; int id; Udf disc; String stream; long start, first; int audio; }
    private static final long SHIFT = 10000000; // keeps decoder time stamps positive
    private final Handler main = new Handler(Looper.getMainLooper()); private final SurfaceHolder holder; private final VideoPlayer.Status status; private final Subs subs; private final Thread thread; private final Object lock = new Object();
    // set by callers, under lock
    private volatile Udf disc; private Job next, last; private boolean stop, closeSoon; private long closeAt; private Surface surface; private boolean surfaceGone = true, away, dead; private volatile boolean want; private volatile int serial;
    // what the disc sees
    private volatile long posAt = -1, posNs, asked; private volatile boolean moving, ended; private volatile VideoPlayer old;
    // decoder thread only
    private Decoder codec; private String mime; private int width, height; private boolean hdr; private Job job; private volatile Reader reader; private AudioPump pump; private int input = -1, held = -1; private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo(), heldInfo = new MediaCodec.BufferInfo(); private boolean fed, started, stalled; private long shownUs, filling; private int drops; private long opened; private String indexOf; private byte[] index;
    CodecPlayer(SurfaceHolder h, VideoPlayer.Status s, Subs t) { holder = h; status = s; subs = t; h.addCallback(this); thread = new Thread(this, "disc-video"); thread.setPriority(Thread.MAX_PRIORITY - 1); thread.start(); }

    // ---- calls from the disc and the app
    private volatile int eyes; private String nextSecond; private boolean nextRight, flat; /** The device's own decoder does not take both eyes of this disc. */ private boolean noChip; private Painter painter; private boolean two, dvd; private int rate, asked1000;
    /** Asks for a screen that keeps time with the film: 24 pictures on a 60 Hz screen never move evenly. Whether it switches is up to the device and its settings. */
    private void pace(Surface s) { if (Build.VERSION.SDK_INT < 30 || rate == 0 || Settings.RATE.now() == 0) return; try { if (Build.VERSION.SDK_INT >= 31) s.setFrameRate(rate / 1000f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, 1); else s.setFrameRate(rate / 1000f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE); if (rate != asked1000) status.note(String.format(Locale.US, "asked the screen for %.3f Hz", rate / 1000f)); asked1000 = rate; } catch (RuntimeException e) { status.note("screen rate: " + e); } } /** Both eyes are on screen, in halves: menus must be drawn twice. */ volatile int split;
    public void second(String s, boolean rightFirst) { nextSecond = s; nextRight = rightFirst; }
    /** How 3D clips are shown, see Stereo; OFF plays them as normal ones. */
    void eyes(int m) { synchronized (lock) { if (eyes == m) return; boolean other = eyes == 0 || m == 0; eyes = m; flat = false; Painter p = painter; if (p != null) p.mode = m; if (split != 0 && m != 0) { split = m; status.split(); } if (!other || last == null || last.second == null || old != null) return; keep(); renew = true; if (next == null) next = last; lock.notifyAll(); } }
    private volatile boolean wide = true; private boolean renew; /** The clip on screen is HDR. */ volatile boolean dynamic;
    /** Whether HDR pictures go to the screen as they are, or in normal range. */
    void hdr(boolean on) { synchronized (lock) { if (wide == on) return; wide = on; if (!dynamic || last == null || old != null) return; keep(); renew = true; if (next == null) next = last; lock.notifyAll(); } }
    /** Seconds collected ahead of the picture, and how fast the disc was read while filling up. */
    /** What is playing and how it is going, as pairs of a name and a value; empty without a film. Called about once a second. */
    List<String[]> about() {
        List<String[]> a = new ArrayList<String[]>(); long now = System.nanoTime(); int n = shows; double fps = seenAt == 0 || now - seenAt > 5000000000L ? -1 : (n - seenShows) * 1e9 / (now - seenAt); seenAt = now; seenShows = n;
        if (old != null) { a.add(new String[]{L.t("st_decode"), L.t("by_system")}); return a; } Reader r = reader; Decoder d = codec; Job j = job; long p = picture(); if (r == null || d == null || j == null || p < 0) return a;
        String form = wantMime.equals("video/avc") ? "H.264" : wantMime.equals("video/hevc") ? "HEVC (H.265)" : j.dvd != null ? j.dvd.form() : wantMime.equals("video/mpeg2") ? "MPEG-2" : "VC-1"; double of = rate > 0 ? rate / 1000.0 : j.dvd == null ? 0 : j.dvd.pal ? 25 : 30000 / 1001.0;
        a.add(new String[]{L.t("st_video"), form + "   " + (j.dvd != null ? j.dvd.size() : wantW + "×" + wantH) + (of > 0 ? "   " + rate(of) + " fps" : "") + (two ? "   3D" : "")});
        a.add(new String[]{L.t("st_decode"), L.t(d.chip() ? "by_chip" : "by_cpu")}); AudioPump s = pump; if (s != null && s.about != null) a.add(new String[]{L.t("st_sound"), s.about + (j.dvd != null && j.dvd.side != 0 ? " → " + L.t(j.dvd.side == 1 ? "side_left" : "side_right") : "")});
        if (moving && fps >= 0) a.add(new String[]{"FPS", rate(fps) + (lost > 0 ? "   " + L.t("lost_pictures", lost) : ""), lost > 2 ? "!" : null});
        a.add(new String[]{L.t("st_read"), (speed > 0 ? String.format(Locale.US, "%.0f Mbps   ", speed) : "") + (r.last ? L.t("read_done") : L.t("buffer_s", Math.max(0, r.top / 1e6 - p / 1e3)))}); return a;
    }
    /** 23.976 stays, 25.0 becomes 25. */ static String rate(double f) { return Math.abs(f - Math.rint(f)) < 0.0005 ? "" + Math.round(f) : String.format(Locale.US, Math.abs(f * 1.001 - Math.rint(f * 1.001)) < 0.0005 ? "%.3f" : "%.1f", f); }
    private long seenAt; private int seenShows; private volatile double speed;
    void setDisc(final Udf d) { synchronized (lock) { disc = d; flat = noChip = false; ++serial; posAt = -1; moving = ended = false; next = last = null; stop = true; lock.notifyAll(); } dynamic = false; lost = 0; countedAt = 0; final VideoPlayer v = old; old = null; if (v != null) v.off(null); } /** Kinds of picture the decoder refused. */ private final Set<String> bad = Collections.synchronizedSet(new HashSet<String>()); private String kind = ""; private VideoPlayer spare;
    public void open(String s, long ms, boolean playing, int audioPid, long firstStamp) {
        final VideoPlayer v = old; old = null; final Job j = new Job(); j.second = nextSecond; j.right = nextRight; // the system player is only for the clip that needed it
        synchronized (lock) { j.id = ++serial; j.disc = disc; j.stream = s; j.start = ms; j.first = firstStamp; j.audio = audioPid; posAt = -1; asked = ms; ended = moving = false; want = playing; last = j; next = v == null ? j : null; closeSoon = false; lock.notifyAll(); }
        if (v != null) v.off(new Runnable() { public void run() { synchronized (lock) { if (j.id == serial) { next = j; lock.notifyAll(); } } } });
    }
    public boolean audio(int pid) { if (old != null) return old.audio(pid); if (!AudioDecoder.available()) return false; synchronized (lock) { newAudio = pid; if (last != null) last.audio = pid; lock.notifyAll(); } return true; } private int newAudio = -1;
    public void pause(boolean on) { if (old != null) { old.pause(on); return; } synchronized (lock) { want = !on; lock.notifyAll(); } }
    /** Holds the last picture for a moment: menus often start the same clip again right away. */
    public void close() { if (old != null) { old.close(); return; } synchronized (lock) { ++serial; posAt = -1; moving = ended = false; want = false; next = last = null; closeSoon = true; closeAt = SystemClock.uptimeMillis() + 1500; lock.notifyAll(); } }
    /** Runs on by itself between clock() calls; step() stops it when pictures stop coming. */
    private long picture() { synchronized (place) { long p = posAt; return p < 0 || !moving ? p : p + (System.nanoTime() - posNs) / 1000000; } } private final Object place = new Object();
    public long position() { if (old != null) return old.position(); long p = picture(); return p < 0 ? p : Math.max(p, Math.min(asked, p + 200)); }
    public boolean finished() { return old != null ? old.finished() : ended; }
    void pauseAll() { if (old != null) { old.pauseAll(); return; } synchronized (lock) { away = true; keep(); stop = true; lock.notifyAll(); } }
    void resumeAll() { if (old != null) { old.resumeAll(); return; } synchronized (lock) { if (away) { away = false; if (next == null && last != null) next = last; lock.notifyAll(); } } }
    void shutdown() { if (old != null) old.shutdown(); synchronized (lock) { ++serial; dead = true; lock.notifyAll(); } }
    /** Remembers the place, to go on from there. */
    private void keep() { if (last != null) { long p = picture(); synchronized (place) { moving = false; if (p >= 0) { last.start = p; asked = p; posAt = p; } } } }
    public void surfaceCreated(SurfaceHolder h) { synchronized (lock) { surface = h.getSurface(); surfaceGone = false; if (next == null && last != null && old == null) next = last; lock.notifyAll(); } }
    public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }
    public void surfaceDestroyed(SurfaceHolder h) { synchronized (lock) { keep(); surface = null; stop = true; lock.notifyAll(); long end = SystemClock.uptimeMillis() + 2000; while (!surfaceGone && !dead && SystemClock.uptimeMillis() < end) try { lock.wait(100); } catch (InterruptedException e) { return; } } }

    // ---- decoder thread
    public void run() {
        while (true) {
            Job j = null; int track = -1; synchronized (lock) {
                while (true) {
                    if (dead) break; if (stop || closeSoon && SystemClock.uptimeMillis() >= closeAt) { stop = closeSoon = false; endAll(); if (surface == null) surfaceGone = true; lock.notifyAll(); }
                    if (next != null && surface != null && !away && next.disc != null) { j = next; next = null; break; } if (newAudio >= 0) { track = newAudio; newAudio = -1; break; } if (job != null && !closeSoon) break;
                    if (closeSoon && pump != null) quiet(); try { if (closeSoon) lock.wait(50); else lock.wait(); } catch (InterruptedException e) { }
                }
                if (dead) { endAll(); surfaceGone = true; lock.notifyAll(); return; }
            }
            try { if (j != null) begin(j); else if (track >= 0 && job != null) { job.audio = track; sound(); } else step(); }
            catch (Lost t) { Job k = job; endAll(); synchronized (lock) { if (k != null && k.id == serial && next == null) { posAt = -2; moving = false; status.video(L.t("disc_lost", t.getMessage())); } } }
            catch (Throwable t) { Log.w("Moondisc", "video", t); Job k = job != null ? job : j; if (outdated(k)) { status.note("video of a clip already left: " + t); endAll(); continue; } if (good.contains(kind) && !two && again(k)) { // it works, so this was a hiccup, as when clips change quickly
                    status.note(kind + ": starting the decoder again, " + tries + ": " + why(t)); trying = false; endAll(); try { Thread.sleep(150 * tries); } catch (InterruptedException e) { } synchronized (lock) { if (k.id == serial && next == null) { k.start = Math.max(k.start, picture()); next = k; } } continue; } boolean eye = two && k != null, own = codec instanceof Decoder.Hard && mime.equals("video/wvc1") && SoftVideo.available(), soft = soft(k); boolean chip = codec instanceof Decoder.Eyes; endAll(); if (eye && chip && (!(t instanceof Slow) || Runtime.getRuntime().availableProcessors() >= 4)) { /* a fast processor may manage what is lost in handing the pictures over; one with few cores never does */ noChip = true; status.note("3D in the device's decoder failed, using the built-in one: " + why(t)); synchronized (lock) { if (k.id == serial && next == null) { k.start = Math.max(k.start, picture()); next = k; } } continue; } if (eye) { flat = true; status.note("3D failed, playing in 2D: " + t); if (t instanceof Slow) status.slow(); synchronized (lock) { if (k.id == serial && next == null) { k.start = Math.max(k.start, picture()); next = k; } } continue; } if (k != null && !own && !eye && k.dvd == null && !soft(k) && !kind.isEmpty() && !bad.contains(kind) && (trying ? way(kind) < WAYS - 1 && (wantH <= 1088 || large(wantMime)) : System.nanoTime() - opened > 10000000000L)) {
                    if (trying) { status.note(kind + ": way " + way(kind) + " failed after " + sent + " pictures, largest " + biggest + " bytes: " + why(t)); ways.put(kind, way(kind) + 1); } else status.note(kind + ": decoder stopped, starting it again: " + why(t));
                    trying = false; synchronized (lock) { if (k.id == serial && next == null) { k.start = Math.max(k.start, picture()); next = k; } } continue; }
                if (own && trying && way(kind) + 1 < vc1().size() * 2) { status.note(kind + ": way " + way(kind) + " failed after " + sent + " pictures: " + why(t)); ways.put(kind, way(kind) + 1); trying = false; synchronized (lock) { if (k.id == serial && next == null) { k.start = Math.max(k.start, picture()); next = k; } } continue; }
                if (k != null && k.dvd == null && !soft && wantMime.equals("video/mpeg2") && SoftVideo.available() && way(kind) < 1000 && !good.contains(kind)) own = true;
                if (own) ways.put(kind, 1000); if (!good.contains(kind)) bad.add(kind); if (own && k != null) { status.note("using the built-in decoder: " + t); synchronized (lock) { if (k.id == serial && next == null) { k.start = Math.max(k.start, picture()); next = k; } } continue; } if (k != null) { if (k.dvd == null && able()) fallback(k, t); else { status.note(kind + ": " + t); synchronized (lock) { if (k.id == serial && next == null) { last = null; posAt = -2; moving = false; status.video(wantH > 1088 && !large(wantMime) ? L.t("no_4k") : L.t("kind_no", kind)); } } } } }
        }
    }
    /** Decoders differ in what they accept, and some fail only when they start. Ways to set one up, tried in turn: 0 = the usual, 1 = as little as possible, 2 = another decoder of the device. */
    private static final int WAYS = 3; private static final Map<String, Integer> ways = new HashMap<String, Integer>(); private static int way(String kind) { Integer i = ways.get(kind); return i == null ? 0 : i; }
    /** The device's decoders for VC-1 with the name each gives to the format; many do not use the official one. The official ones come first. */
    private static List<String[]> vc1() {
        /* Samsung's own (c2.sec, OMX.SEC) leaves blocks standing in fades; the built-in one does not, and needs a fair processor. */ boolean own = SoftVideo.available() && Build.SUPPORTED_64_BIT_ABIS.length > 0 && Runtime.getRuntime().availableProcessors() >= 6;
        List<String[]> a = new ArrayList<String[]>(), b = new ArrayList<String[]>(); try { for (MediaCodecInfo c : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) { if (c.isEncoder() || c.getName().toLowerCase(Locale.ROOT).endsWith(".secure")) continue; if (own && c.getName().toLowerCase(Locale.ROOT).contains(".sec.")) continue; for (String t : c.getSupportedTypes()) { String l = t.toLowerCase(Locale.ROOT); if (l.equals("video/wvc1")) a.add(new String[]{c.getName(), t}); else if (l.contains("vc1") || l.contains("vc-1")) b.add(new String[]{c.getName(), t}); } } } catch (RuntimeException e) { } a.addAll(b); return a;
    }
    /** Whether the device has a decoder for 4K at all. Some 1080p projectors and boxes do not. */
    private static boolean large(String m) { return other(m, 3840, 2160, true) != null; }
    /** What the running decoder was set up with. */ private byte[][] set; private boolean trying; private int sent, biggest;
    private static String why(Throwable t) { return t + (t instanceof MediaCodec.CodecException ? " " + ((MediaCodec.CodecException) t).getDiagnosticInfo() : ""); }
    /** Kinds of picture that were shown on this device. */ private final Set<String> good = new HashSet<String>(); private int tries, triedFor; private long triedAt;
    /** Whether to simply try once more; not endlessly for the same clip. */
    private boolean again(Job k) { long now = System.nanoTime(); if (k.id != triedFor || now - triedAt > 30000000000L) tries = 0; triedFor = k.id; triedAt = now; return ++tries <= 3; }
    /** The disc or the app went on meanwhile: what fails now says nothing about the decoder. */
    private boolean outdated(Job k) { synchronized (lock) { return k == null || k.id != serial || stop || away || surface == null || dead; } }
    private boolean soft(Job k) { return codec instanceof Decoder.Soft; }
    /** A second decoder of the device for such pictures, null = there is none. */
    private static String other(String m, int w, int h) { return other(m, w, h, false); } private static String other(String m, int w, int h, boolean any) { try { String first = null; for (MediaCodecInfo c : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) { if (c.isEncoder()) continue; for (String t : c.getSupportedTypes()) if (t.equalsIgnoreCase(m) && c.getCapabilitiesForType(t).getVideoCapabilities().isSizeSupported(w, h)) { if (any) return c.getName(); if (first == null) first = c.getName(); else if (!c.getName().equals(first)) return c.getName(); } } } catch (RuntimeException e) { } return null; }
    private void endAll() { quiet(); if (reader != null) { reader.stop(); reader = null; } job = null; drop(); }
    private void drop() { input = held = -1; set = null; if (codec != null) { codec.close(); codec = null; painter = null; if (split != 0) { split = 0; status.split(); } } }
    private void quiet() { if (pump != null) { pump.stop(); pump = null; } }
    private void fallback(final Job j, Throwable t) {
        status.note("using the system player: " + t); synchronized (lock) { if (j.id != serial) return; }
        main.post(new Runnable() { public void run() { if (old != null || j.id != serial) return; if (spare == null) spare = new VideoPlayer(holder, status, subs); VideoPlayer v = spare; v.setDisc(disc); synchronized (lock) { v.surfaceNow(surface != null); old = v; next = null; } if (j.id == serial) v.open(j.stream, Math.max(j.start, picture()), want, j.audio, j.first); } });
    }
    /** Pictures shown and left out, for the log and the playback information. */ private volatile int shows, skips, lastShows, lastSkips; private long countedAt; /** Part of the pictures of the last ten seconds that came too late, in percent. */ private volatile int lost;
    /** Two pictures at a time are decoded on the processor. When that is far too slow, as on many projectors, 2D is better than a slide show. */
    private static final class Slow extends IOException { Slow(int shown, double s) { super(String.format(Locale.US, "%d pictures in %.1f s", shown, s)); } } private long eyesFrom, eyesLast; private int eyesShown, eyesSlow;
    private void keepingUp(boolean shown) throws Slow {
        long now = System.nanoTime(); if (eyesFrom == 0 || now - eyesLast > 3000000000L) { eyesFrom = eyesLast = now; eyesShown = 0; return; } eyesLast = now; if (shown) eyesShown++; double s = (now - eyesFrom) / 1e9; if (s < 6) return;
        eyesSlow = eyesShown < s * (rate > 0 ? rate / 1000.0 : 24) / 2 ? eyesSlow + 1 : 0; int n = eyesShown; eyesFrom = now; eyesShown = 0; if (eyesSlow >= 2 || n < s * (rate > 0 ? rate / 1000.0 : 24) / 4) throw new Slow(n, s); /* a quarter is hopeless, no need to look twice */
    }
    private void count(boolean shown) {
        if (shown) shows++; else skips++; long now = System.nanoTime(); if (countedAt == 0) countedAt = now; if (now - countedAt < 10000000000L) return;
        int a = shows - lastShows, b = skips - lastSkips; lost = Load.percent(b, a + b); status.note(String.format(Locale.US, "10 s: %d pictures shown, %d too late, %s", a, b, reader == null ? "" : String.format(Locale.US, "%.1f s in hand", reader.top / 1e6 - picture() / 1e3) + reader.pace() + (pump == null ? "" : pump.pace()) + (codec == null ? "" : codec.pace()))); lastShows = shows; lastSkips = skips; countedAt = now;
    }
    /** The numbers Dolby gives its profiles: Android has one bit for each. Discs use 7, which hardly any device takes. */
    static String dolby(MediaCodecInfo.CodecProfileLevel[] l) { TreeSet<Integer> n = new TreeSet<Integer>(); for (MediaCodecInfo.CodecProfileLevel p : l) if (p.profile > 0) n.add(Integer.numberOfTrailingZeros(p.profile)); return n.toString(); }
    /** What this device says about its decoders for large pictures. */
    static String decoders() {
        StringBuilder s = new StringBuilder("decoders:"); try { for (MediaCodecInfo c : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) { if (c.isEncoder()) continue; for (String t : c.getSupportedTypes()) { if (t.equalsIgnoreCase("video/dolby-vision")) { s.append("\n  ").append(c.getName()).append(" Dolby Vision, profiles ").append(dolby(c.getCapabilitiesForType(t).profileLevels)); continue; } String l3 = (c.getName() + t).toLowerCase(Locale.ROOT); if (l3.contains("mvc") || l3.contains("3d")) s.append("\n  ").append(c.getName()).append(' ').append(t).append(", 3D?"); if (!t.equalsIgnoreCase("video/hevc") && !t.equalsIgnoreCase("video/avc")) continue; MediaCodecInfo.CodecCapabilities k = c.getCapabilitiesForType(t); MediaCodecInfo.VideoCapabilities v = k.getVideoCapabilities(); boolean ten = false, hdr = false; for (MediaCodecInfo.CodecProfileLevel l : k.profileLevels) if (t.equalsIgnoreCase("video/hevc")) { ten |= l.profile == 2; hdr |= l.profile == 0x1000 || l.profile == 0x2000; } boolean big = v.isSizeSupported(3840, 2160); s.append("\n  ").append(c.getName()).append(' ').append(t.substring(6)).append(big ? ", 4K up to " + v.getSupportedFrameRatesFor(3840, 2160).getUpper().intValue() + " fps" : ", no 4K").append(ten ? ", 10 bit" : "").append(hdr ? ", HDR10" : "").append(", ").append(v.getBitrateRange().getUpper() / 1000000).append(" Mbps"); if (t.equalsIgnoreCase("video/avc") && v.isSizeSupported(1920, 1080)) s.append(v.areSizeAndRateSupported(1920, 1080, 47.952) ? ", both eyes" : ", not both eyes"); } } for (String[] v : vc1()) s.append("\n  ").append(v[0]).append(" as ").append(v[1]); } catch (RuntimeException e) { s.append(' ').append(e); } return s.toString();
    }
    /** Whether any decoder here claims this kind of picture; if none does, the system player cannot help either. */
    private boolean able() { try { MediaFormat f = MediaFormat.createVideoFormat(wantMime, wantW, wantH); if (wantHdr && Build.VERSION.SDK_INT >= 24) f.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10); return new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(f) != null; } catch (RuntimeException e) { return true; } } private String wantMime = "video/avc"; private int wantW = 1920, wantH = 1080; private boolean wantHdr;
    private void begin(Job j) throws Exception {
        opened = System.nanoTime(); trying = false; eyesFrom = 0; eyesSlow = 0; quiet(); if (reader != null) { reader.stop(); reader = null; } job = j; j.dvd = j.disc.clip(j.stream); TsSource t = source(j); int type = t.videoType(); String m = type == 0x1b ? "video/avc" : type == 0x24 ? "video/hevc" : type == 1 || type == 2 ? "video/mpeg2" : type == 0xea ? "video/wvc1" : null; if (m == null) throw new IOException("no video " + type);
        if (j.dvd != null) { index = null; indexOf = null; } else if (!j.stream.equals(indexOf)) { index = null; indexOf = j.stream; try { index = j.disc.bytes("BDMV/CLIPINF/" + j.stream.substring(j.stream.lastIndexOf('/') + 1, j.stream.lastIndexOf('.')) + ".clpi"); } catch (IOException e) { status.note("index: " + e); } }
        int[] v = index == null ? null : BdFiles.video(index, t.videoPid()); int w = v == null ? 1920 : v[0], h = v == null ? 1080 : v[1]; boolean dyn = v != null && v[2] > 0; long[] e = j.dvd != null ? j.start > 40 ? new long[]{j.dvd.entry(j.start), 0} : null : j.start > 40 && index != null ? BdFiles.entry(index, j.first + j.start * 45 + 45) : null; if (j.dvd != null) { w = 720; h = 576; }
        rate = v == null ? 0 : v[3]; wantMime = m; wantW = w; wantH = h; wantHdr = dyn; kind = (h > 1088 ? "4K " : w + "×" + h + " ") + (m.equals("video/avc") ? "H.264" : m.equals("video/hevc") ? "HEVC" : m.equals("video/mpeg2") ? "MPEG-2" : "VC-1") + (dyn ? " HDR" : ""); if (j.dvd != null) kind = "DVD MPEG-2"; if (bad.contains(kind) && !((m.equals("video/wvc1") || m.equals("video/mpeg2")) && SoftVideo.available())) throw new IOException("failed before"); boolean pair = eyes != 0 && !flat && j.second != null && m.equals("video/avc") && Stereo.available(); Eye eye = null; if (pair) try { eye = new Eye(j.disc, j.second, "BDMV/STREAM/SSIF/" + j.stream.substring(j.stream.lastIndexOf('/') + 1, j.stream.lastIndexOf('.')) + ".ssif", e == null ? 0 : e[1] * 2); } catch (IOException no) { pair = false; status.note("no picture for the second eye, playing in 2D: " + no.getMessage()); } subs.clip(j.stream); reader = new Reader(j, t, e == null ? 0 : e[0], eye); Thread r = new Thread(reader, "disc-read"); r.setPriority(Thread.MAX_PRIORITY - 2); r.start(); fed = started = stalled = false; filling = 0; drops = 0; shownUs = 0; input = held = -1;
        boolean again; synchronized (lock) { again = renew; renew = false; } dynamic = dyn; if (j.dvd != null) j.dvd.overlay.jump(); if (painter != null && j.dvd != null) { painter.wide = j.dvd.wide; painter.old = true; } if (codec != null && !again && dvd == (j.dvd != null) && pair == two && m.equals(mime) && w == width && h == height && dyn == hdr && !m.equals("video/wvc1")) { // the same clip again, or one made just like it; some decoders show garbage when anything else follows without a new start
            boolean same = dvd; if (!same) { Pic p = reader.waitFirst(); byte[][] c = p == null ? null : headers(m, p); same = c != null && Arrays.deepEquals(c, set); }
            if (same) try { codec.flush(); Surface on; synchronized (lock) { on = surface; } if (on != null && rate != asked1000) pace(on); return; } catch (RuntimeException no) { status.note("the decoder did not go on, starting a new one: " + why(no)); }
        }
        drop(); two = pair; dvd = j.dvd != null; Pic first = reader.waitFirst(); if (first == null) { dry = 0; if (reader.problem != null) throw new Lost(reader.problem); if (j.id == serial) throw new IOException("no picture data"); return; }
        MediaFormat f = MediaFormat.createVideoFormat(m, w, h); int go = way(kind); if (go == 0) f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, h > 1088 ? 8 << 20 : 3 << 20); byte[][] c = headers(m, first); set = c; if (c != null) for (int i = 0; i < c.length; i++) f.setByteBuffer("csd-" + i, ByteBuffer.wrap(c[i]));
        if (dyn && go == 0 && Build.VERSION.SDK_INT >= 24) { f.setInteger(MediaFormat.KEY_COLOR_STANDARD, 6); f.setInteger(MediaFormat.KEY_COLOR_TRANSFER, 6); f.setInteger(MediaFormat.KEY_COLOR_RANGE, 2); if (!wide && Build.VERSION.SDK_INT >= 31) f.setInteger("color-transfer-request", 3); }
        Surface s; synchronized (lock) { s = surface; if (s == null) { job = null; return; } surfaceGone = false; } pace(s); if (go == 0) f.setInteger(MediaFormat.KEY_PRIORITY, 0); if (rate > 0 && go == 0) f.setInteger(MediaFormat.KEY_FRAME_RATE, Math.round(rate / 1000f)); if (pair) { Painter p = new Painter(s); p.mode = eyes; p.swap = j.right; codec = null; if (!noChip) try { codec = new Decoder.Eyes(first.d, first.n, w, h, rate, p); } catch (Exception no) { noChip = true; status.note("3D in the device's decoder is not possible, using the built-in one: " + why(no)); p.close(); p = new Painter(s); p.mode = eyes; p.swap = j.right; } if (codec == null) try { codec = new Decoder.Soft(Decoder.Soft.eyes(), w, h, 2, p); } catch (IOException no) { p.close(); throw no; } painter = p; mime = m; width = w; height = h; hdr = dyn; split = eyes; status.split(); status.note("video 3D " + codec.name() + ", mode " + eyes); return; }
        if (dvd) { Painter p = new Painter(s); p.wide = j.dvd.wide; p.old = true; try { codec = new Decoder.Soft(Decoder.Soft.dvd(w, h), w, h, 1, p); } catch (IOException no) { p.close(); throw no; } painter = p; mime = m; width = w; height = h; hdr = false; status.note("video " + codec.name() + (j.dvd.wide ? " 16:9" : " 4:3") + (j.dvd.pal ? " PAL" : " NTSC")); return; }
        boolean old = m.equals("video/wvc1"), soft = old && SoftVideo.available(), narrow = v != null && v[4] == 1 && h < 720; Decoder x = null; // 4:3 has to be drawn with black sides; the device's decoder would fill the screen
        if (old) { List<String[]> l = vc1(); while (x == null && !(narrow && soft) && way(kind) < l.size() * 2) { String[] d = l.get(way(kind) / 2); f.setString(MediaFormat.KEY_MIME, d[1]); MediaFormat g = f; if (way(kind) % 2 == 1) g = MediaFormat.createVideoFormat(d[1], w, h); g.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 3 << 20); try { sent = biggest = 0; x = new Decoder.Hard(g, s, d[0]); trying = true; } catch (Exception no) { status.note(d[0] + " " + d[1] + ": " + why(no)); ways.put(kind, way(kind) + 1); } } if (x == null && !soft) throw new IOException("no decoder"); }
        else if (m.equals("video/mpeg2") && SoftVideo.available() && (narrow || way(kind) >= WAYS || !able())) { Painter p = painted(s, v); try { x = new Decoder.Soft(Decoder.Soft.dvd(w, h), w, h, 1, p); } catch (IOException no) { p.close(); throw no; } } // phones have no decoder for it
        else { trying = true; sent = biggest = 0; x = new Decoder.Hard(f, s, go == 2 ? other(m, w, h) : null); }
        if (x == null) { Painter p = painted(s, v); try { x = new Decoder.Soft(Decoder.Soft.vc1(c == null ? new byte[0] : c[0], w, h), w, h, 1, p); } catch (IOException no) { p.close(); throw no; } } codec = x; mime = m; width = w; height = h; hdr = dyn; status.note("video " + codec.name() + " " + w + "×" + h + (dyn ? wide ? " HDR" : " HDR to SDR" : ""));
    }
    /** Where the app's own decoder draws a Blu-ray film; those in standard definition have other colours and may be 4:3. */
    private static Painter painted(Surface s, int[] v) throws IOException { Painter p = new Painter(s); p.old = v != null && v[1] < 720; p.wide = v == null || v[4] == 0; return p; }
    /** Parameter sets from the first picture, the way decoders want them. */
    private static byte[][] headers(String m, Pic p) {
        List<int[]> u = new ArrayList<int[]>(); for (int i = 0; i + 3 < p.n && i < 65536; i++) if (p.d[i] == 0 && p.d[i + 1] == 0 && p.d[i + 2] == 1) { if (u.size() > 0) u.get(u.size() - 1)[1] = i > 0 && p.d[i - 1] == 0 ? i - 1 : i; u.add(new int[]{i, p.n}); i += 2; }
        java.io.ByteArrayOutputStream a = new java.io.ByteArrayOutputStream(), b = new java.io.ByteArrayOutputStream(); for (int[] x : u) { int k = p.d[x[0] + 3] & 255; java.io.ByteArrayOutputStream to = null; if (m.equals("video/avc")) { if ((k & 31) == 7) to = a; else if ((k & 31) == 8) to = b; } else if (m.equals("video/hevc")) { int t = k >> 1 & 63; if (t >= 32 && t <= 34) to = a; } else if (m.equals("video/wvc1") && (k == 0x0F || k == 0x0E)) to = a; if (to != null) { to.write(0); to.write(p.d, x[0], x[1] - x[0]); } }
        return a.size() == 0 ? null : b.size() == 0 ? new byte[][]{a.toByteArray()} : new byte[][]{a.toByteArray(), b.toByteArray()};
    }
    private static TsSource source(Job j) throws IOException { try { return j.dvd != null ? new TsSource(j.dvd, j.audio) : new TsSource(j.disc, j.stream, j.audio, null, true); } catch (IOException e) { throw new Lost(e); /* the disc, not the decoder */ } }
    private void sound() {
        quiet(); Job j = job; if (j == null || !started) return; try { TsSource t = source(j); int type = t.audioType(); status.audio(type, true); if (type == 0 || !AudioDecoder.available()) return; final int id = j.id;
            pump = new AudioPump(j.disc, j.stream, t.audioPid(), type, j.first, new AudioPump.Mix() { public boolean stereo() { return status.stereo(); } }, new AudioPump.Clock() { public long position() { return id == serial ? picture() : -1; } public boolean moving() { return moving; } }, new TrackOut(), new AudioPump.Log() { public void line(String s) { status.note(s); } }); pump.index = index; pump.feed = reader.feed; pump.clip = j.dvd; pump.raw = status.raw(); Thread h = new Thread(pump, "disc-audio"); h.setPriority(Thread.MAX_PRIORITY); h.start(); } catch (Exception e) { status.note("sound: " + e); }
    }
    /** Sets the clock. Only for the clip still wanted. */
    private void clock(long us, boolean run) { synchronized (lock) { if (job == null || job.id != serial || next != null) return; synchronized (place) { posNs = System.nanoTime(); posAt = Math.max(0, us / 1000); fine = us; moving = run; } } } private long fine;
    private long nowUs() { return fine + (moving ? (System.nanoTime() - posNs) / 1000 : 0); }
    /** Seconds to collect after running dry, in us: more each time when it happens often. */ private volatile long goal = 2000000; private long lastDry = -60000000000L; /** Since when the picture waits for the disc, 0 = it does not. */ private volatile long dry;
    /** The picture stands still because the disc or the network is slow. */
    boolean hungry() { long d = dry; return d != 0 && System.nanoTime() - d > 700000000L; }
    private void step() throws Exception {
        if (codec == null) { if (job.id == serial) throw new IOException("no decoder"); Thread.sleep(5); return; } if (reader.problem != null) { IOException e = reader.problem; reader.problem = null; throw new Lost(e); }
        for (int i = 0; i < 4 && !fed; i++) { if (input < 0) input = codec.in(); if (input < 0) break; Pic p = reader.poll(); if (p == null) break; ByteBuffer b = codec.buffer(input); if (p.end) { codec.queue(input, 0, 0, true); fed = true; } else { int n = Math.min(p.n, b.capacity()); if (n < p.n) status.note("a picture of " + p.n + " bytes was cut to " + n); b.put(p.d, 0, n); sent++; biggest = Math.max(biggest, n); codec.queue(input, n, p.us + SHIFT, false); } input = -1; reader.free(p); }
        if (trying && !started && held < 0 && sent > 12 && mime.equals("video/wvc1") && System.nanoTime() - opened > 4000000000L) throw new IOException("no picture from the decoder"); if (held < 0) { codec.deadline(!started ? reader.last && fed ? Long.MIN_VALUE : job.start * 1000 - 1500 + SHIFT : stalled || !moving || (drops + 1) % 12 == 0 ? Long.MIN_VALUE : nowUs() - 60000 + SHIFT); int o = codec.out(info, 4000); if (o >= 0) { held = o; heldInfo.set(info.offset, info.size, info.presentationTimeUs, info.flags); } }
        boolean run = want; if (started && !stalled && run != moving && !ended) clock(nowUs(), run);
        if (held < 0) { if (started && moving && !ended && nowUs() - shownUs > 300000 && (!dvd || reader.starving())) { stalled = true; codec.late(); clock(shownUs, false); if (reader.starving()) { reader.starved = true; filling = System.nanoTime(); dry = filling; goal = filling - lastDry < 60000000000L ? Math.min(12000000, goal * 2) : 2000000; lastDry = filling; status.note(String.format(Locale.US, "reading too slow, waiting at %.1f s", shownUs / 1e6)); } } return; }
        if ((heldInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { if (!run && started) { Thread.sleep(8); return; } if (started && moving && nowUs() < (dvd ? Math.max(shownUs + 40000, job.dvd.end() * 1000) : shownUs + 40000)) { Thread.sleep(5); return; } codec.drop(held); held = -1; synchronized (lock) { if (job.id == serial && next == null) synchronized (place) { moving = false; posAt = !started ? job.start : dvd ? job.dvd.ms : shownUs / 1000; ended = true; } } synchronized (lock) { if (next == null && !stop) try { lock.wait(20); } catch (InterruptedException ignored) { } } return; }
        long us = heldInfo.presentationTimeUs - SHIFT; if (!started) {
            if (us < job.start * 1000 - 1500 && !(reader.last && fed)) { codec.drop(held); held = -1; return; }
            if (run && !reader.last && reader.top - us < 400000 && System.nanoTime() - opened < 2500000000L) { Thread.sleep(4); return; } // a little in hand first, or the sound starts with a gap
            codec.show(held, 0); held = -1; started = true; good.add(kind); if (trying) { trying = false; if (way(kind) > 0) status.note(kind + ": works, set up way " + way(kind)); } shownUs = us; clock(us, run); status.video(null); status.note(String.format(Locale.US, "picture starts at %.1f s (%.0f ms)", us / 1e6, (System.nanoTime() - opened) / 1e6)); sound(); return; }
        if (stalled) { if (filling != 0) { if (!reader.ample() && System.nanoTime() - filling < 90000000000L) { Thread.sleep(10); return; } status.note(String.format(Locale.US, "waited %.1f s", (System.nanoTime() - filling) / 1e9)); filling = 0; dry = 0; } stalled = false; clock(us, run); } if (!run) { Thread.sleep(8); return; }
        long wait = us - nowUs(); if (wait > 25000) { if (wait > 30000000 && !dvd) clock(us, true); /* a gap in the time stamps; less can be a slide show */ else Thread.sleep(Math.min(8, wait / 1000 - 20)); return; }
        if (wait < -30000) codec.late(); if (wait < -700000) { clock(us, true); wait = 0; } boolean late = wait < -45000 && ++drops % 12 != 0; count(!late); if (behind(late, us)) { if (late) codec.drop(held); else codec.show(held, 0); held = -1; shownUs = us; drops = 0; hold(); return; } if (late) codec.drop(held); else { codec.show(held, System.nanoTime() + Math.max(0, wait) * 1000); drops = 0; } held = -1; shownUs = us; if (two) keepingUp(!late);
    }

    private long lateFrom; private int lateSeen, lateAll;
    /** Many pictures come too late while hardly anything has been collected: the disc is read a little too slowly. Better to stop once and collect than to go on as a slide show. */
    private boolean behind(boolean late, long us) {
        long now = System.nanoTime(); if (now - lateFrom > 3000000000L) { boolean bad = lateFrom != 0 && now - lateFrom < 6000000000L && lateAll > 20 && lateSeen * 4 > lateAll && !dvd && !two && !reader.last && reader.top - us < 700000; lateFrom = now; lateSeen = lateAll = 0; if (bad) return true; }
        lateAll++; if (late) lateSeen++; return false;
    }
    /** Stands still until enough is collected; each time a little more. */
    private void hold() {
        stalled = true; clock(shownUs, false); reader.starved = true; filling = System.nanoTime(); dry = filling; goal = Math.max(4000000, filling - lastDry < 120000000000L ? Math.min(12000000, goal * 2) : 4000000); lastDry = filling;
        status.note(String.format(Locale.US, "reading too slow, waiting at %.1f s", shownUs / 1e6));
    }

    /** Reads a file in large pieces, on a thread of its own: while one is looked through, the next is on its way. */
    private static final class Ahead implements Runnable {
        static final class Part { final byte[] b = new byte[192 * 5461]; int n; }
        private final Udf disc; private final Udf.Node file; private long at; private final ArrayDeque<Part> full = new ArrayDeque<Part>(), empty = new ArrayDeque<Part>(); private Part out; private boolean alive = true, done; private IOException bad; private long bytes, busy, from = System.nanoTime();
        Ahead(Udf d, Udf.Node f, long packet) { disc = d; file = f; at = packet * 192; for (int i = 0; i < 3; i++) empty.add(new Part()); }
        synchronized void stop() { alive = false; notifyAll(); }
        public void run() {
            int size = 192 * 512; while (true) {
                Part p; synchronized (this) { while (alive && empty.isEmpty()) try { wait(); } catch (InterruptedException e) { return; } if (!alive) return; p = empty.poll(); }
                try { long t = System.nanoTime(); p.n = disc.read(file, at, p.b, 0, size); t = System.nanoTime() - t; synchronized (this) { busy += t; if (p.n > 0) bytes += p.n; full.add(p); notifyAll(); } if (p.n < 192) return; at += p.n / 192 * 192; }
                catch (IOException e) { synchronized (this) { bad = e; notifyAll(); } return; } catch (RuntimeException e) { synchronized (this) { bad = new IOException(e.toString()); notifyAll(); } return; }
                size = Math.min(p.b.length, size * 2); // small at first: the first picture should not wait for a large piece
            }
        }
        /** The next piece; good until the one after it is taken. Null when stopped. */
        synchronized Part take() throws IOException { if (out != null) { empty.add(out); out = null; notifyAll(); } while (alive && full.isEmpty()) { if (bad != null) throw bad; try { wait(); } catch (InterruptedException e) { return null; } } if (!alive) return null; out = full.poll(); return out; }
        synchronized String pace() { long now = System.nanoTime(); double s = (now - from) / 1e9; String r = String.format(Locale.US, ", read %.0f Mbps, file busy %d%%", bytes * 8 / 1e6 / Math.max(.001, s), Math.round(busy / 1e7 / Math.max(.001, s))); from = now; bytes = busy = 0; return r; }
    }

    /** The packets that only go on with a picture, by far most of a clip. Kept small and apart: older systems run a method as it is until they find it worth compiling, and a large one with everything in it stays slow. */
    private static int rest(byte[] b, int i, int m, int pid, Pic p) {
        byte[] d = p.d; int n = p.n; for (; i < m; i++) {
            int o = i * 192 + 4; if (((b[o + 1] & 0x5F) << 8 | b[o + 2] & 255) != pid) break; int c = b[o + 3] & 0x30, q = c == 0x10 ? o + 4 : c == 0x30 ? o + 5 + (b[o + 4] & 255) : o + 188, k = o + 188 - q;
            if (k <= 0) continue; if (n + k > d.length) break; System.arraycopy(b, q, d, n, k); n += k;
        } p.n = n; return i;
    }

    /** Reads ahead: collects the pictures of the clip and passes subtitle packets on. */
    private final class Reader implements Runnable {
        private final Job j; private final Udf.Node file; private final int pid; private final Set<Integer> pg, tones; final Feed feed = new Feed(new Feed.Place() { public long ms() { return picture(); } }); /** When the read under way began, 0 = none. */ private volatile long since; private final long from; private final ArrayDeque<Pic> ready = new ArrayDeque<Pic>(), spare = new ArrayDeque<Pic>(); private long bytes; private boolean alive = true; private long began, taken; volatile boolean starved; volatile boolean last; volatile IOException problem; /** Latest picture collected. */ volatile long top; private final boolean much = Settings.BUFFER.now() == 1; /* 12 s where there is room for it: a stuck network connection takes 3 to 5 s to replace. */ private final long ahead = much ? 25000000 : Runtime.getRuntime().maxMemory() >= 400L << 20 ? 12000000 : 6000000, room = Math.min(much ? 100L << 20 : 64L << 20, Runtime.getRuntime().maxMemory() / (much ? 5 : 8));
        private final Eye eye; Reader(Job j, TsSource t, long from, Eye eye) throws IOException { this.eye = eye; this.j = j; this.from = from; pid = t.videoPid(); pg = t.subtitles(); tones = t.sounds(); file = j.disc.find(j.stream); }
        private Ahead pipe; synchronized void stop() { alive = false; notifyAll(); feed.close(); if (pipe != null) pipe.stop(); }
        /** For the log: how much was read since the last call and how long the file was busy with it. */ String pace() { Ahead a = pipe; return a == null ? "" : a.pace() + work(); }
        /** Out of pictures because the disc is slow, not because the clip has none. */
        synchronized boolean starving() { long s = since; return !last && ready.isEmpty() && s != 0 && System.nanoTime() - s > 100000000L; }
        /** Enough collected to go on after starving. */
        synchronized boolean ample() { return last || ready.size() > 1 && (ready.peekLast().us - ready.peek().us > goal || bytes > room * 3 / 4); } synchronized Pic poll() { Pic p = ready.poll(); if (p != null) { bytes -= p.n; notifyAll(); } return p; } synchronized void free(Pic p) { if (!p.end) keep(p); }
        /** Puts a picture's room aside for later ones, but never much of it. */
        private void keep(Pic p) { spare.add(p); idle += p.d.length; while (spare.size() > 24 || idle > 4 << 20) idle -= spare.poll().d.length; } private long idle;
        /** Moves a finished picture into room of about its own size: otherwise all of them grow to the size of the largest over time. */
        private synchronized Pic fit(Pic p) {
            Pic to = null; for (Pic s : spare) if (s.d.length >= p.n && s.d.length <= p.n * 3L / 2 + 65536 && (to == null || s.d.length < to.d.length)) to = s;
            if (to != null) { spare.remove(to); idle -= to.d.length; } else { to = new Pic(); to.d = new byte[p.n + 16383 & ~16383]; }
            System.arraycopy(p.d, 0, to.d, 0, p.n); to.n = p.n; to.us = p.us; to.end = false; p.n = 0; return to;
        }
        synchronized Pic waitFirst() { dry = System.nanoTime(); long end = SystemClock.uptimeMillis() + 5000; while (alive && ready.isEmpty() && problem == null && SystemClock.uptimeMillis() < end) { if (since != 0 && System.nanoTime() - since > 100000000L) end = SystemClock.uptimeMillis() + 5000; /* a slow disc is no reason to give up, only one without pictures */ synchronized (lock) { if (j.id != serial) { dry = 0; return null; } } try { wait(50); } catch (InterruptedException e) { return null; } } dry = 0; Pic p = ready.peek(); return p == null || p.end ? null : p; }
        /** The picture being collected. */ private final Pic open = new Pic(); private Pic blank() { open.n = 0; open.end = false; return open; }
        private synchronized boolean give(Pic p) { boolean full = false; while (alive && ready.size() > 4 && (bytes + p.n + feed.size() > room + (12 << 20) || bytes + p.n > room || !p.end && p.us - ready.peek().us > Math.max(ahead, goal + 2000000) && ready.size() > 40)) { if (!full) { full = true; if (began != 0) { double s = (System.nanoTime() - began) / 1e9; if (taken > 4 << 20) { speed = taken * 8 / 1e6 / Math.max(.001, s); status.note(String.format(Locale.US, "buffer full: %.0f MB in %.1f s, %.0f Mbps", taken / 1e6, s, speed)); } began = 0; } } long w = System.nanoTime(); try { wait(); } catch (InterruptedException e) { return false; } idled += System.nanoTime() - w; } if (!alive) return false; ready.add(p); bytes += p.n; notifyAll(); return true; }
        /** Which packets are wanted: 1 = sound, 2 = subtitles, 3 = whatever a DVD puts there. */ private final byte[] kinds = new byte[8192];
        private long paceAt = System.nanoTime(), cpuTold; private volatile long cpu, idled; private long idledTold; private String gc = "";
        /** For the log: how busy this thread was, and how long it waited because enough was collected. */ private String work() { long now = System.nanoTime(), c = cpu, w = idled; double ms = Math.max(1, (now - paceAt) / 1e6); String r = String.format(Locale.US, ", sorting %d%%, resting %d%%", Math.round((c - cpuTold) * 100 / ms), Math.round((w - idledTold) / 1e4 / ms)); paceAt = now; cpuTold = c; idledTold = w; try { String g = android.os.Debug.getRuntimeStat("art.gc.gc-count") + "/" + android.os.Debug.getRuntimeStat("art.gc.gc-time") + " ms"; if (!g.equals(gc)) r += ", gc " + g; gc = g; } catch (RuntimeException e) { } return r; }
        public void run() {
            try {
                if (j.dvd != null) Arrays.fill(kinds, (byte) 3); for (int k : pg) kinds[k & 8191] = 2; for (int k : tones) kinds[k & 8191] = 1;
                began = System.nanoTime(); byte[] b = new byte[192 * 512]; Ahead next = j.dvd == null ? new Ahead(j.disc, file, from) : null; if (next != null) { synchronized (this) { pipe = next; if (!alive) next.stop(); } Thread t = new Thread(next, "disc-file"); t.setPriority(Thread.NORM_PRIORITY + 1); t.start(); } long at = from, key = Long.MIN_VALUE; boolean lead = from > 0 && j.dvd == null; Pic p = null; long us = 0, raw = 0;
                while (true) {
                    cpu = SystemClock.currentThreadTimeMillis(); synchronized (this) { if (!alive) return; } if (began == 0 && starved) { starved = false; began = System.nanoTime(); taken = 0; } since = System.nanoTime(); int got; if (next == null) got = j.disc.read(file, at * 192, b, 0, b.length); else { Ahead.Part q = next.take(); if (q == null) return; b = q.b; got = q.n; } since = 0; taken += Math.max(0, got); if (got < 192) break;
                    for (int i = 0, m = got / 192; i < m; i++) {
                        if (p != null && (i = rest(b, i, m, pid, p)) >= m) break; int o = i * 192 + 4, id = (b[o + 1] & 31) << 8 | b[o + 2] & 255; if (id != pid) { int what = kinds[id]; if (what == 0) continue; if (what == 1) { feed.add(b, i * 192, top); if (j.dvd != null && id == j.audio) j.dvd.sound(b, o, load(b, o)); } else if (j.dvd != null) { if (id == DvdClip.NAV || id >= DvdClip.SUB && id < DvdClip.SUB + 32) j.dvd.overlay.packet(id, b, o, load(b, o)); } else if (what == 2) subs.packet(id, at + i, b, o, load(b, o)); continue; } int q = o + load(b, o), end = o + 188;
                        if ((b[o + 1] & 0x40) != 0) {
                            if (p != null) { if (lead && key != Long.MIN_VALUE && p.us < key) p.n = 0; else { if (key == Long.MIN_VALUE) key = p.us; else lead = false; if (eye != null) eye.add(p, raw); if (!give(fit(p))) return; } p = null; }
                            if (q > end - 9 || b[q] != 0 || b[q + 1] != 0 || b[q + 2] != 1) continue; if ((b[q + 7] & 0x80) != 0 && q + 14 <= end) { long t = ((b[q + 9] >> 1 & 7L) << 30 | (b[q + 10] & 255L) << 22 | (b[q + 11] >> 1 & 127L) << 15 | (b[q + 12] & 255L) << 7 | b[q + 13] >> 1 & 127L); raw = t; us = (t - j.first * 2) * 100 / 9; } p = blank(); p.us = us; if (us > top) top = us; q += 9 + (b[q + 8] & 255);
                        }
                        if (p == null || q >= end) continue; int n = end - q; if (p.n + n > MOST) { p = null; continue; } if (p.n + n > p.d.length) p.d = Arrays.copyOf(p.d, p.d.length * 2); System.arraycopy(b, q, p.d, p.n, n); p.n += n;
                    }
                    at += got / 192;
                }
                since = 0; last = true; feed.end(); if (p != null) { if (eye != null) eye.add(p, raw); if (!give(fit(p))) return; } Pic e = new Pic(); e.end = true; give(e);
            } catch (IOException e) { problem = e; synchronized (this) { notifyAll(); } } catch (RuntimeException e) { problem = new IOException(e.toString()); synchronized (this) { notifyAll(); } }
        }
        private int load(byte[] b, int o) { int c = b[o + 3] >> 4 & 3; return (c & 1) == 0 ? 188 : c == 3 ? 5 + (b[o + 4] & 255) : 4; }
    }
}
