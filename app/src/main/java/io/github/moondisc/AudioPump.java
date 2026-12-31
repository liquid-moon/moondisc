// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
/** Decodes the chosen track and keeps it in step with the picture. */
final class AudioPump implements Runnable {
    interface Out { /** false = this layout is not possible here. */ boolean open(int rate, int channels, long mask); void write(short[] s, int from, int n); /** Time until a sample written now is heard. */ long delayUs(); void playing(boolean on); void flush(); void close(); /** The system makes spatial audio from what it is given. */ boolean spatial(); }
    /** Whether surround sound has to be mixed to stereo; asked again while playing, as headphones come and go. */ interface Mix { boolean stereo(); }
    /** An output that takes the track undecoded. */ interface Raw { boolean can(int kind); /** second = bytes of the track in a second, as its first frame tells. */ boolean open(int kind, int rate, int second); /** False until something is heard: many outputs begin only when their buffer is full. */ boolean started(); /** Bytes taken now, perhaps none; never waits. */ int write(byte[] b, int from, int n); /** A frame has gone out whole. */ void wrote(int samples); long delayUs(); void playing(boolean on); void flush(); void close(); }
    interface Clock { /** Position in the clip in ms, negative = not started. */ long position(); boolean moving(); }
    interface Log { void line(String s); }
    private static final int AHEAD = 350000, LATE = 40000, FINE = 3000, STEP = 20; private final Udf fs; private final String path; private final int pid, type; private final long first; private final Clock clock; private final Out out; private final Log log; private boolean stereo, wanted; private final Mix mix; private volatile boolean alive = true;
    /** The track for the playback information, null until it plays. */ volatile String about; private static String layout(int n) { return n == 1 ? L.t("mono") : n == 2 ? L.t("stereo") : n == 6 ? "5.1" : n == 7 ? "6.1" : n == 8 ? "7.1" : n + " ch"; }
    private final short[] pcm = new short[1 << 18]; private final long[] info = new long[5]; private byte[] batch = new byte[1 << 16]; private int n, o, rate, channels; private long pts; /** Corrections made so far. */ volatile int fixes;
    /** first = time stamp of the clip's first picture, 45 kHz. */
    AudioPump(Udf fs, String path, int pid, int type, long first, Mix mix, Clock c, Out out, Log log) { this.fs = fs; this.path = path; this.pid = pid; this.type = type; this.first = first * 2; this.mix = mix; clock = c; this.out = out; this.log = log; }
    /** How far the undecoded sound was off when last looked at, in ms. */ volatile double drift = Double.NaN;
    /** Set to send the track undecoded if the output takes it. */ Raw raw;
    /** How far the sound was off when last looked at, in ms. */ private volatile long gap; private volatile long given; private int fixesTold; private long givenTold;
    /** For the log: what became of the sound since the last call. */ String pace() { if (drift == drift) return ""; int f = fixes - fixesTold; long g = given - givenTold; fixesTold = fixes; givenTold = given; return String.format(java.util.Locale.US, ", sound %.1f s, off by %d ms, put right %d times", rate > 0 ? g / (double) rate : 0, gap, f); }
    void stop() { alive = false; } /** Where the packets come from, instead of the file. */ Feed feed; /** What plays, if it is not from a Blu-ray. */ DvdClip clip; byte[] index;
    public void run() {
        if (raw != null && type != 0x80) try { if (direct()) return; } catch (InterruptedException e) { return; } catch (Throwable e) { log.line("sound undecoded stopped: " + e); } finally { try { raw.close(); } catch (RuntimeException ignored) { } }
        long h = 0; try {
            AudioReader in = feed != null ? new AudioReader(feed, pid, type, first) : new AudioReader(fs, path, pid, type); in.index = index; boolean opened = false, end = false, on = false, seeked = false, fix = false; int off = 0, laid = 0; long asked = System.nanoTime(); stereo = wanted = mix.stereo();
            while (alive) {
                long v = clock.position(); if (v < 0 || !clock.moving()) { if (on) { out.playing(false); on = false; } Thread.sleep(8); if (v < 0) seeked = false; continue; }
                long now = first + v * 90; if (!seeked || n > o && Math.abs(pts - now) > 180000 || end && now < pts - 90000) { if (h != 0) AudioDecoder.close(h); h = AudioDecoder.open(type, stereo); if (h == 0) { log.line("no decoder for " + Integer.toHexString(type)); return; } in.seek(now - 27000); if (opened) out.flush(); n = o = 0; pts = now; seeked = true; end = false; off = 0; }
                if (n <= o) {
                    if (System.nanoTime() - asked > 1000000000L) { asked = System.nanoTime(); boolean w = mix.stereo(); if (w != wanted) { wanted = w; if (stereo != w) { stereo = w; if (laid > 2) { seeked = false; continue; } } } if (opened && laid > 2) about = about(laid); }
                    if (end) { Thread.sleep(8); continue; } if (!in.next()) { end = true; continue; } if (in.pts >= 0 && in.pts < now - 45000 && type == 0x80) continue; byte[] d = in.data; int from = in.from, size = in.size; long at = in.pts;
                    if (type == 0x83) { size = 0; from = 0; for (int i = 0; i < 24; i++) { if (i > 0 && !in.next()) { end = true; break; } if (size + in.size > batch.length) batch = java.util.Arrays.copyOf(batch, size + in.size + 65536); System.arraycopy(in.data, in.from, batch, size, in.size); size += in.size; } d = batch; } // TrueHD comes in 1200 tiny pieces a second
                    n = AudioDecoder.decode(h, d, from, size, at, pcm, info); o = 0; if (n <= 0) { n = 0; continue; } if (info[0] >= 0) pts = info[0]; if (info[1] == 7 && n / 7 * 8 <= pcm.length) { n = widen(pcm, n, info[3]); info[1] = 8; } if (clip != null && info[1] == 2) DvdClip.one(pcm, n, clip.side);
                    if (rate != info[2] || channels != info[1] || !opened) { if (opened) out.close(); on = false; opened = out.open((int) info[2], (int) info[1], info[3]); if (!opened && !stereo) { stereo = true; seeked = false; n = o = 0; continue; } if (!opened) { log.line("sound output did not open"); return; } rate = (int) info[2]; channels = (int) info[1]; laid = (int) info[4]; about = about(laid); log.line("sound " + rate + " Hz, " + info[4] + " channels" + (channels < info[4] ? " mixed to stereo" : out.spatial() ? ", spatial audio" : "")); }
                }
                long diff = (pts - now) * 100 / 9 - out.delayUs() + Settings.LATER.now() * 1000L; // > 0: this sound belongs later
                gap = diff / 1000; if (Math.abs(diff) > LATE) { if (++off > 3 || !on) fix = true; } else off = 0; if (!on && Math.abs(diff) > FINE) fix = true; if (fix && Math.abs(diff) <= FINE) { fix = false; fixes++; }
                if (fix && diff < 0) { long drop = Math.min((n - o) / channels, Math.max(1, -diff * rate / 1000000)); o += drop * channels; pts += drop * 90000 / rate; continue; }
                if (fix && diff > 0) { int k = (int) Math.min(rate * (long) STEP * 5 / 1000, Math.max(1, diff * rate / 1000000)); short[] z = new short[k * channels]; if (!on) { out.playing(true); on = true; } out.write(z, 0, z.length); continue; }
                if (!on) { out.playing(true); on = true; } int k = Math.min((n - o) / channels, rate * STEP / 1000); out.write(pcm, o, k * channels); given += k; o += k * channels; pts += k * 90000L / rate;
            }
        } catch (InterruptedException e) { } catch (Throwable e) { log.line("sound stopped: " + e); } finally { if (h != 0) AudioDecoder.close(h); try { out.close(); } catch (RuntimeException ignored) { } }
    }
    /** 6.1 as 7.1, which is what outputs take: the one speaker behind the listener becomes two at .7 each. Returns the new number of samples. mask = the layout as FFmpeg has it. */
    static int widen(short[] s, int n, long mask) {
        boolean sides = (mask & 0x600) != 0; /* front three, bass, back, sides; else front three, bass, two behind, back */
        for (int f = n / 7 - 1; f >= 0; f--) {
            int a = f * 7, b = f * 8; short back = (short) Math.round(s[a + (sides ? 4 : 6)] * .7071f), l = s[a + (sides ? 5 : 4)], r = s[a + (sides ? 6 : 5)];
            s[b + 6] = l; s[b + 7] = r; s[b + 4] = s[b + 5] = back; for (int c = 3; c >= 0; c--) s[b + c] = s[a + c];
        }
        return n / 7 * 8;
    }
    private String about(int n) { return DiscCore.audioName(type) + "   " + layout(n) + (channels < n ? " → " + L.t("stereo") : out.spatial() ? "   " + L.t("spatial") : ""); }
    /** How late the output starts, by RawFrames' numbers, in us: learnt from the first start and allowed for at the next ones. */ private static final long[] SLOW = new long[6];
    /** Sends the track as it is on the disc. Whole frames cannot be shortened, so the sound is put in place by waiting before it starts, by leaving frames out, or by stopping for a moment. false = this output does not take it. */
    private boolean direct() throws Exception {
        int kind = 0; for (int k : RawFrames.kinds(type)) if (raw.can(k)) { kind = k; break; } if (kind == 0) return false; AudioReader in = feed != null ? new AudioReader(feed, pid, type, first) : new AudioReader(fs, path, pid, type); in.index = index; in.copy = type == 0x83 && kind == RawFrames.AC3;
        RawFrames f = new RawFrames(kind); boolean opened = false, on = false, seeked = false, end = false, have = false, fresh = false; int hz = 0, looks = 0, sent = 0, empty = 0, drop = 0; long settle = 0, sum = 0, since = 0, hold = 0;
        while (alive) {
            long v = clock.position(); if (v < 0 || !clock.moving()) { if (on) { raw.playing(false); on = false; } Thread.sleep(8); if (v < 0) seeked = false; continue; }
            long now = first + v * 90; if (!seeked || have && Math.abs(f.pts - now - (opened ? raw.delayUs() * 9 / 100 : 0)) > 180000 || end && !have && now < f.pts - 90000) { in.seek(now - 27000); f.reset(); if (opened) { if (on) { raw.playing(false); on = false; } raw.flush(); fresh = true; } have = end = false; sent = looks = drop = 0; sum = hold = 0; f.pts = now; seeked = true; }
            if (!have) { if (f.next()) { empty = 0; if (drop > 0) { drop--; continue; } have = true; sent = 0; } else if (end) { Thread.sleep(8); continue; } else if (!in.next()) { end = true; continue; } else { f.add(in.data, in.from, in.size, in.pts); if (!opened && ++empty > 400) return false; continue; } }
            if (!opened || hz != f.rate) { if (opened) raw.close(); on = false; if (!raw.open(kind, f.rate, (int) (f.len * (long) f.rate / f.samples))) { log.line("this output does not take " + RawFrames.name(kind) + " " + f.rate + " Hz"); return false; } opened = fresh = true; hz = f.rate; about = RawFrames.name(kind) + "   " + L.t("direct"); log.line("sound undecoded: " + RawFrames.name(kind) + " " + hz + " Hz"); }
            long span = f.samples * 1000000L / f.rate, diff = (f.pts - now) * 100 / 9 - raw.delayUs() + Settings.LATER.now() * 1000L, clockNow = System.nanoTime(); // > 0: this frame belongs later
            if (on && sent == 0 && raw.delayUs() > AHEAD && raw.started()) { Thread.sleep(5); continue; } // some outputs would take seconds, and then be slow to stop
            if (sent == 0) {
                if (!on) { if (hold > 0) { if (clockNow < hold) { Thread.sleep(5); continue; } hold = 0; } else { long early = diff - (fresh ? SLOW[kind] : 0); if (early < -span / 2) { have = false; continue; } if (early > 3000) { Thread.sleep(Math.min(8, early / 1000)); continue; } } raw.playing(true); on = true; settle = clockNow + 700000000L; looks = 0; sum = 0; }
                else if (clockNow > settle) { // a single look can be wrong by tens of ms, so go by the mean of half a second
                    if (looks++ == 0) since = clockNow; sum += diff; if (clockNow - since > 500000000L) { long mean = sum / looks; looks = 0; sum = 0; drift = mean / 1000.0; if (fresh) { fresh = false; SLOW[kind] = Math.max(0, Math.min(400000, SLOW[kind] - mean)); } if (Math.abs(mean) > Math.max(LATE / 2, span * 3 / 4)) { fixes++; settle = clockNow + 700000000L; if (mean < 0) { drop = (int) Math.max(0, (-mean + span / 2) / span - 1); have = false; continue; } hold = clockNow + mean * 1000; raw.playing(false); on = false; continue; } } }
            }
            int k = raw.write(f.data, f.from + sent, f.len - sent); sent += k; if (sent == f.len) { raw.wrote(f.samples); have = false; } else if (k == 0) Thread.sleep(5);
        }
        return true;
    }
}
