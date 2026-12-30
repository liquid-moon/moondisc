// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.annotation.TargetApi; import android.content.Context; import android.media.*;
/** Spatial audio made by the system from surround sound, for headphones or the device's own speakers. Android 12L and newer. */
final class Space {
    private static volatile Object at; /** Surround sound is wanted for this alone: a layout the system cannot use is better mixed here. */ static volatile boolean only;
    static void look(Context c) { if (android.os.Build.VERSION.SDK_INT >= 32) try { at = New.find(c); } catch (RuntimeException e) { at = null; } }
    /** True when the system would make spatial audio from this layout now: supported, switched on, and with the present output. */
    static boolean can(int rate, int mask) { Object s = at; if (s == null) return false; try { return New.can(s, rate, mask); } catch (RuntimeException e) { return false; } }
    static boolean can() { return can(48000, AudioFormat.CHANNEL_OUT_5POINT1); }
    /** Apart, so that older systems never load it. */
    @TargetApi(32) private static final class New {
        static Object find(Context c) { Spatializer s = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getSpatializer(); return s.getImmersiveAudioLevel() == Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE ? null : s; }
        static boolean can(Object o, int rate, int mask) { Spatializer s = (Spatializer) o; return s.isAvailable() && s.isEnabled() && s.canBeSpatialized(TrackOut.FILM, new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(mask).build()); }
    }
}
