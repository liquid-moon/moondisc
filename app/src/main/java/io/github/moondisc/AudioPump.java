// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
/** Decodes the chosen track and keeps it in step with the picture. */
final class AudioPump implements Runnable {
    interface Out { /** false = this layout is not possible here. */ boolean open(int rate, int channels, long mask); void write(short[] s, int from, int n); /** Time until a sample written now is heard. */ long delayUs(); void playing(boolean on); void flush(); void close(); }
    interface Clock { /** Position in the clip in ms, negative = not started. */ long position(); boolean moving(); }
    interface Log { void line(String s); }
    private static final int LATE = 40000, FINE = 3000, STEP = 20; private final Udf fs; private final String path; private final int pid, type; private final long first; private final Clock clock; private final Out out; private final Log log; private boolean stereo; private volatile boolean alive = true;
    /** The track for the playback information, null until it plays. */ volatile String about; private static String layout(int n) { return n == 1 ? L.t("mono") : n == 2 ? L.t("stereo") : n == 6 ? "5.1" : n == 7 ? "6.1" : n == 8 ? "7.1" : n + " ch"; }
    private final short[] pcm = new short[1 << 18]; private final long[] info = new long[5]; private byte[] batch = new byte[1 << 16]; private int n, o, rate, channels; private long pts; /** Corrections made so far. */ volatile int fixes;
    /** first = time stamp of the clip's first picture, 45 kHz. */
    AudioPump(Udf fs, String path, int pid, int type, long first, boolean stereo, Clock c, Out out, Log log) { this.fs = fs; this.path = path; this.pid = pid; this.type = type; this.first = first * 2; this.stereo = stereo; clock = c; this.out = out; this.log = log; }
    void stop() { alive = false; } /** Where the packets come from, instead of the file. */ Feed feed; byte[] index;
    public void run() {
        long h = 0; try {
            AudioReader in = feed != null ? new AudioReader(feed, pid, type, first) : new AudioReader(fs, path, pid, type); in.index = index; boolean opened = false, end = false, on = false, seeked = false, fix = false; int off = 0;
            while (alive) {
                long v = clock.position(); if (v < 0 || !clock.moving()) { if (on) { out.playing(false); on = false; } Thread.sleep(8); if (v < 0) seeked = false; continue; }
                long now = first + v * 90; if (!seeked || n > o && Math.abs(pts - now) > 180000 || end && now < pts - 90000) { if (h != 0) AudioDecoder.close(h); h = AudioDecoder.open(type, stereo); if (h == 0) { log.line("no decoder for " + Integer.toHexString(type)); return; } in.seek(now - 27000); if (opened) out.flush(); n = o = 0; pts = now; seeked = true; end = false; off = 0; }
                if (n <= o) {
                    if (end) { Thread.sleep(8); continue; } if (!in.next()) { end = true; continue; } if (in.pts >= 0 && in.pts < now - 45000 && type == 0x80) continue; byte[] d = in.data; int from = in.from, size = in.size; long at = in.pts;
                    if (type == 0x83) { size = 0; from = 0; for (int i = 0; i < 24; i++) { if (i > 0 && !in.next()) { end = true; break; } if (size + in.size > batch.length) batch = java.util.Arrays.copyOf(batch, size + in.size + 65536); System.arraycopy(in.data, in.from, batch, size, in.size); size += in.size; } d = batch; } // TrueHD comes in 1200 tiny pieces a second
                    n = AudioDecoder.decode(h, d, from, size, at, pcm, info); o = 0; if (n <= 0) { n = 0; continue; } if (info[0] >= 0) pts = info[0];
                    if (rate != info[2] || channels != info[1] || !opened) { if (opened) out.close(); on = false; opened = out.open((int) info[2], (int) info[1], info[3]); if (!opened && !stereo) { stereo = true; seeked = false; n = o = 0; continue; } if (!opened) { log.line("sound output did not open"); return; } rate = (int) info[2]; channels = (int) info[1]; about = DiscCore.audioName(type) + "   " + layout((int) info[4]) + (channels != info[4] ? " → " + L.t("stereo") : ""); log.line("sound " + rate + " Hz, " + info[4] + " channels" + (channels != info[4] ? " mixed to stereo" : "")); }
                }
                long diff = (pts - now) * 100 / 9 - out.delayUs() + Settings.LATER.now() * 1000L; // > 0: this sound belongs later
                if (Math.abs(diff) > LATE) { if (++off > 3 || !on) fix = true; } else off = 0; if (!on && Math.abs(diff) > FINE) fix = true; if (fix && Math.abs(diff) <= FINE) { fix = false; fixes++; }
                if (fix && diff < 0) { long drop = Math.min((n - o) / channels, Math.max(1, -diff * rate / 1000000)); o += drop * channels; pts += drop * 90000 / rate; continue; }
                if (fix && diff > 0) { int k = (int) Math.min(rate * (long) STEP * 5 / 1000, Math.max(1, diff * rate / 1000000)); short[] z = new short[k * channels]; if (!on) { out.playing(true); on = true; } out.write(z, 0, z.length); continue; }
                if (!on) { out.playing(true); on = true; } int k = Math.min((n - o) / channels, rate * STEP / 1000); out.write(pcm, o, k * channels); o += k * channels; pts += k * 90000L / rate;
            }
        } catch (InterruptedException e) { } catch (Throwable e) { log.line("sound stopped: " + e); } finally { if (h != 0) AudioDecoder.close(h); try { out.close(); } catch (RuntimeException ignored) { } }
    }
}
