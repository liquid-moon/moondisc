// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.content.*; import android.media.*; import android.os.Build;
/** Sends the disc's sound to the receiver as it is. Used by one thread. */
final class RawOut implements AudioPump.Raw {
    private static final int[] MASKS = {AudioFormat.CHANNEL_OUT_7POINT1_SURROUND, AudioFormat.CHANNEL_OUT_5POINT1, AudioFormat.CHANNEL_OUT_STEREO};
    private final boolean[] can; private AudioTrack t; private final AudioTimestamp ts = new AudioTimestamp(); private int rate; private long written, asked; private boolean stamped;
    RawOut(boolean[] can) { this.can = can; }
    private static int encoding(int kind) { return kind == RawFrames.AC3 ? AudioFormat.ENCODING_AC3 : kind == RawFrames.EAC3 ? AudioFormat.ENCODING_E_AC3 : kind == RawFrames.DTS ? AudioFormat.ENCODING_DTS : kind == RawFrames.DTSHD ? AudioFormat.ENCODING_DTS_HD : AudioFormat.ENCODING_DOLBY_TRUEHD; }
    private static AudioAttributes film() { return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build(); }
    private static AudioFormat format(int encoding, int rate, int mask) { return new AudioFormat.Builder().setEncoding(encoding).setSampleRate(rate).setChannelMask(mask).build(); }
    static boolean direct(int encoding, int rate, int mask) { try { return Build.VERSION.SDK_INT >= 29 && AudioTrack.isDirectPlaybackSupported(format(encoding, rate, mask), film()); } catch (RuntimeException e) { return false; } }
    /** What the output that is in use now takes, by RawFrames' numbers. The answer changes when a cable or a receiver does. */
    static boolean[] supported(Context c) {
        boolean[] can = new boolean[6]; int[] said = null; try { Intent i = c.registerReceiver(null, new IntentFilter(AudioManager.ACTION_HDMI_AUDIO_PLUG)); if (i != null && i.getIntExtra(AudioManager.EXTRA_AUDIO_PLUG_STATE, 0) == 1) said = i.getIntArrayExtra(AudioManager.EXTRA_ENCODINGS); } catch (RuntimeException ignored) { }
        for (int k = 1; k < can.length; k++) { int e = encoding(k); if (Build.VERSION.SDK_INT >= 29) { for (int m : MASKS) can[k] |= direct(e, 48000, m); } else if (said != null) for (int s : said) can[k] |= s == e; } return can;
    }
    static String names(boolean[] can) { StringBuilder b = new StringBuilder(); for (int k = 1; k < can.length; k++) if (can[k]) b.append(b.length() == 0 ? "" : ", ").append(RawFrames.name(k)); return b.toString(); }
    /** For the log: each output with what it says about itself. */
    static String outputs(Context c) { StringBuilder b = new StringBuilder(); try { for (AudioDeviceInfo d : ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) b.append(b.length() == 0 ? "" : "; ").append("type ").append(d.getType()).append(" channels ").append(java.util.Arrays.toString(d.getChannelCounts())).append(" formats ").append(java.util.Arrays.toString(d.getEncodings())); } catch (RuntimeException e) { b.append(e); } return b.toString(); }
    public boolean can(int kind) { return can[kind]; }
    public boolean open(int kind, int rate, int second) {
        int e = encoding(kind), bytes = kind == RawFrames.TRUEHD ? 3062500 : kind == RawFrames.DTSHD ? 2250000 : second; // those two have quiet and busy passages, so allow for the most there can be
        for (int m : MASKS) { if (Build.VERSION.SDK_INT >= 29 && !direct(e, rate, m)) continue; try { t = new AudioTrack(film(), format(e, rate, m), Math.max(bytes / (kind == RawFrames.TRUEHD || kind == RawFrames.DTSHD ? 6 : 3), Math.max(0, AudioTrack.getMinBufferSize(rate, m, e))), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE); if (t.getState() == AudioTrack.STATE_INITIALIZED) { this.rate = rate; written = 0; stamped = false; asked = 0; return true; } t.release(); } catch (RuntimeException ignored) { } t = null; } return false;
    }
    public boolean started() { return stamped || t.getPlaybackHeadPosition() != 0; }
    public int write(byte[] b, int from, int n) { int k = t.write(b, from, n, AudioTrack.WRITE_NON_BLOCKING); if (k < 0) throw new IllegalStateException("AudioTrack " + k); return k; }
    public void wrote(int samples) { written += samples; }
    public long delayUs() {
        long now = System.nanoTime(); if (now - asked > 200000000L) { asked = now; stamped = t.getTimestamp(ts) && ts.framePosition > 0 && now - ts.nanoTime < 2000000000L; }
        long heard = stamped && t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING ? ts.framePosition + (now - ts.nanoTime) * rate / 1000000000 : t.getPlaybackHeadPosition() & 0xFFFFFFFFL; return Math.max(0, written - heard) * 1000000 / rate;
    }
    public void playing(boolean on) { stamped = false; asked = 0; if (on) t.play(); else t.pause(); }
    public void flush() { boolean p = t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING; t.pause(); t.flush(); written = 0; stamped = false; asked = 0; if (p) t.play(); }
    public void close() { if (t != null) { t.release(); t = null; } }
}
