// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.*; import java.io.*;
/** Plays the menu's button sounds; a new one replaces the one before. */
final class SoundPlayer {
    private volatile SoundBank bank; private volatile int serial;
    /** Returns a line for the log. */
    String open(File f) { ++serial; bank = null; if (!f.isFile()) return "no menu sounds on this disc"; try { bank = new SoundBank(BdFiles.read(f)); return "menu sounds: " + bank.pcm.length; } catch (Exception e) { return "menu sounds failed: " + e; } }
    /** Plays a sound file from the menu's own folder; returns its length in ms, or -1. */
    int play(File f) throws IOException { SoundBank b; String k = f.getPath() + f.lastModified(); synchronized (files) { b = files.get(k); if (b == null) { if (files.size() > 40) files.clear(); files.put(k, b = SoundBank.file(BdFiles.read(f))); } } if (b.pcm.length == 0) return -1; play(b, 0); return b.ms(0); }
    void stop() { ++serial; } private final java.util.Map<String, SoundBank> files = new java.util.HashMap<String, SoundBank>();
    String play(int i) { return play(bank, i); }
    private String play(final SoundBank b, final int i) {
        if (b == null) return " (no sound file)"; if (i < 0 || i >= b.pcm.length || b.pcm[i].length == 0) return " (no such number)"; final int id = ++serial;
        new Thread(new Runnable() { public void run() {
            int mask = b.channels[i] == 2 ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO, size = Math.max(4096, AudioTrack.getMinBufferSize(48000, mask, AudioFormat.ENCODING_PCM_16BIT)); AudioTrack t = null;
            try {
                t = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(), new AudioFormat.Builder().setSampleRate(48000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(mask).build(), size, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
                t.play(); short[] s = b.pcm[i]; int real = s.length; if (real < size) s = java.util.Arrays.copyOf(s, size); // very short sounds would otherwise never start
                int o = 0; while (o < s.length && id == serial) { int n = t.write(s, o, Math.min(1920, s.length - o)); if (n <= 0) break; o += n; }
                if (id == serial) { t.stop(); int frames = Math.min(o, real) / b.channels[i]; for (int k = 0; k < 100 && id == serial && t.getPlaybackHeadPosition() < frames; k++) Thread.sleep(20); }
            } catch (Exception ignored) { } finally { if (t != null) t.release(); }
        } }, "menu-sound").start(); return "";
    }
    static boolean canDecode(String mime) { for (MediaCodecInfo c : new MediaCodecList(MediaCodecList.ALL_CODECS).getCodecInfos()) if (!c.isEncoder()) for (String s : c.getSupportedTypes()) if (s.equalsIgnoreCase(mime)) return true; return false; }
}
