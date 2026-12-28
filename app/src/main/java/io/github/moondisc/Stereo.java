// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.nio.ByteBuffer;
/** Both eyes of a 3D Blu-ray (MVC), decoded by edge264 (libmoonstereo.so), and the ways to show them. */
final class Stereo {
    static final int OFF = 0, SIDE = 1, TOP = 2, RED = 3; private static final String[] NAMES = {"eyes_off", "eyes_side", "eyes_top", "eyes_red"}; static String name(int mode) { return L.t(NAMES[mode]); }
    private static boolean ready; static String problem; static { try { System.loadLibrary("moonstereo"); ready = true; } catch (Throwable t) { problem = String.valueOf(t.getMessage()); } } static boolean available() { return ready; }
    static native long open(int threads); static native void close(long h); static native int send(long h, ByteBuffer in, int len, long pts); static native int take(long h, ByteBuffer out, long[] info); static native void flush(long h);
}
