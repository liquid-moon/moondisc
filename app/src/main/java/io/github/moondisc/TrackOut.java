// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.*; import android.content.Context;
/** Sound output for AudioPump. Used by one thread. */
final class TrackOut implements AudioPump.Out {
    private AudioTrack t; private final AudioTimestamp ts = new AudioTimestamp(); private int rate, channels; private long written; private boolean stamped; private long asked;
    /** True when a connected output takes surround sound itself, so it need not be mixed to stereo. */
    static boolean surround(Context c) { try { for (AudioDeviceInfo d : ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (d.getType() == AudioDeviceInfo.TYPE_HDMI || d.getType() == AudioDeviceInfo.TYPE_HDMI_ARC) for (int n : d.getChannelCounts()) if (n >= 6) return true; } catch (RuntimeException ignored) { } return false; }
    public boolean open(int rate, int channels, long mask) {
        int m = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : channels == 2 ? AudioFormat.CHANNEL_OUT_STEREO : channels == 4 ? AudioFormat.CHANNEL_OUT_QUAD : channels == 6 ? AudioFormat.CHANNEL_OUT_5POINT1 : channels == 8 ? AudioFormat.CHANNEL_OUT_7POINT1_SURROUND : 0; if (m == 0) return false;
        int size = AudioTrack.getMinBufferSize(rate, m, AudioFormat.ENCODING_PCM_16BIT); if (size <= 0) return false; size = Math.max(size, rate / 2 * channels * 2);
        try { t = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build(), new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(m).build(), size, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE); } catch (RuntimeException e) { t = null; return false; }
        if (t.getState() != AudioTrack.STATE_INITIALIZED) { t.release(); t = null; return false; } this.rate = rate; this.channels = channels; written = 0; stamped = false; return true;
    }
    public void write(short[] s, int from, int n) { while (n > 0) { int k = t.write(s, from, n); if (k <= 0) throw new IllegalStateException("AudioTrack " + k); from += k; n -= k; written += k / channels; } }
    public long delayUs() {
        long now = System.nanoTime(); if (now - asked > 200000000L) { asked = now; stamped = t.getTimestamp(ts) && ts.framePosition > 0 && now - ts.nanoTime < 2000000000L; }
        long heard = stamped && t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING ? ts.framePosition + (now - ts.nanoTime) * rate / 1000000000 : t.getPlaybackHeadPosition() & 0xFFFFFFFFL; return Math.max(0, written - heard) * 1000000 / rate;
    }
    public void playing(boolean on) { stamped = false; asked = 0; if (on) t.play(); else t.pause(); }
    public void flush() { boolean p = t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING; t.pause(); t.flush(); written = 0; stamped = false; asked = 0; if (p) t.play(); }
    public void close() { if (t != null) { t.release(); t = null; } }
}
