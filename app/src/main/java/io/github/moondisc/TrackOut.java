// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.*; import android.content.Context;
/** Sound output for AudioPump. Used by one thread. */
final class TrackOut implements AudioPump.Out {
    static final AudioAttributes FILM = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build(); private AudioTrack t; private int mask; private final AudioTimestamp ts = new AudioTimestamp(); private int rate, channels; private long written; private boolean stamped; private long asked;
    /** True when a connected output takes surround sound itself, so it need not be mixed to stereo. */
    static boolean surround(Context c) { try { for (AudioDeviceInfo d : ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (d.getType() == AudioDeviceInfo.TYPE_HDMI || d.getType() == AudioDeviceInfo.TYPE_HDMI_ARC || d.getType() == 29 /* eARC, Android 12 */) { for (int n : d.getChannelCounts()) if (n >= 6) return true; if (d.getChannelCounts().length == 0 && RawOut.direct(AudioFormat.ENCODING_PCM_16BIT, 48000, AudioFormat.CHANNEL_OUT_5POINT1)) return true; } } catch (RuntimeException ignored) { } return false; }
    public boolean open(int rate, int channels, long mask) {
        int m = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : channels == 2 ? AudioFormat.CHANNEL_OUT_STEREO : channels == 4 ? AudioFormat.CHANNEL_OUT_QUAD : channels == 6 ? AudioFormat.CHANNEL_OUT_5POINT1 : channels == 8 ? AudioFormat.CHANNEL_OUT_7POINT1_SURROUND : 0; if (m == 0 || channels > 2 && Space.only && !Space.can(rate, m)) return false;
        int size = AudioTrack.getMinBufferSize(rate, m, AudioFormat.ENCODING_PCM_16BIT); if (size <= 0) return false; size = Math.max(size, rate / 2 * channels * 2);
        try { t = new AudioTrack(FILM, new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(m).build(), size, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE); } catch (RuntimeException e) { t = null; return false; }
        if (t.getState() != AudioTrack.STATE_INITIALIZED) { t.release(); t = null; return false; } this.rate = rate; this.channels = channels; this.mask = m; written = 0; stamped = false; full = size / 2 / channels; small = false; return true;
    }
    /** A track is silent until its room is full once. When the disc is slow that moment may never come, so it starts with little room and gets the rest when it is heard. */
    private int full, before; private boolean small; private void room(boolean little) { try { if (little) before = t.getPlaybackHeadPosition(); t.setBufferSizeInFrames(little ? Math.min(full, rate / 8) : full); small = little; } catch (RuntimeException e) { small = false; } }
    public void write(short[] s, int from, int n) { if (small && t.getPlaybackHeadPosition() != before) room(false); while (n > 0) { int k = t.write(s, from, n); if (k <= 0) throw new IllegalStateException("AudioTrack " + k); from += k; n -= k; written += k / channels; } }
    public long delayUs() {
        long now = System.nanoTime(); if (now - asked > 200000000L) { asked = now; stamped = t.getTimestamp(ts) && ts.framePosition > 0 && now - ts.nanoTime < 2000000000L; }
        long heard = stamped && t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING ? ts.framePosition + (now - ts.nanoTime) * rate / 1000000000 : t.getPlaybackHeadPosition() & 0xFFFFFFFFL; return Math.max(0, written - heard) * 1000000 / rate;
    }
    public boolean spatial() { return channels > 2 && Space.can(rate, mask); }
    public void playing(boolean on) { stamped = false; asked = 0; if (on) { room(true); t.play(); } else t.pause(); }
    public void flush() { boolean p = t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING; t.pause(); t.flush(); written = 0; stamped = false; asked = 0; if (p) { room(true); t.play(); } }
    public void close() { if (t != null) { t.release(); t = null; } }
}
