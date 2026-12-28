// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
/** FFmpeg's decoders for the audio formats on Blu-ray (libmoonaudio.so). */
final class AudioDecoder {
    private static boolean ready; static String problem; static { try { System.loadLibrary("moonaudio"); ready = true; } catch (Throwable t) { problem = String.valueOf(t.getMessage()); } } static boolean available() { return ready; }
    static native long open(int type, boolean stereo); static native void close(long h); static native int decode(long h, byte[] in, int from, int len, long pts, short[] out, long[] info);
}
