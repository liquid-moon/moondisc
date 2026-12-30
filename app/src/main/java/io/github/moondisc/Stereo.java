// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.nio.ByteBuffer;
/** Both eyes of a 3D Blu-ray (MVC), decoded by edge264 (libmoonstereo.so), and the ways to show them. */
final class Stereo {
    static final int OFF = 0, SIDE = 1, TOP = 2, RED = 3; private static final String[] NAMES = {"eyes_off", "eyes_side", "eyes_top", "eyes_red"}; static String name(int mode) { return L.t(NAMES[mode]); }
    /** Height of the strip between the eyes when the screen is a frame-packed one: 1080 lines, 45 empty ones, 1080 lines, or 720, 30 and 720. TVs know both by their size alone. 0 = an ordinary screen. */
    static int gap(int w, int h) { return h > w && (Math.abs(h * 1920L - w * 2205L) <= 4L * w || Math.abs(h * 1280L - w * 1470L) <= 2L * w) ? Math.round(h * 45 / 2205f) : 0; }
    /** Both eyes fit in whole, one above the other or side by side as glasses take them: the picture is not 16:9 then and has to fill the screen. */
    static boolean whole(int w, int h) { return gap(w, h) > 0 || h > 0 && Math.abs(w * 1080L - h * 3840L) <= 40L * h; }
    /** The best way another screen offers, from {id, width, height, frames in 1/1000 s}: both eyes whole, else 1080p, as TVs offer no 3D at 4K. null = none of them. */
    static int[] pick(int[][] all) { int[] best = null; long top = -1; for (int[] m : all) { long n = gap(m[1], m[2]) > 0 ? (m[1] >= 1920 ? 4000000 : 1500000) - Math.abs(m[3] - (m[1] >= 1920 ? 24000 : 60000)) : whole(m[1], m[2]) ? 2000000 - Math.abs(m[3] - 60000) : m[1] == 1920 && m[2] == 1080 ? 1000000 - Math.abs(m[3] - 60000) : -1; if (n > top) { top = n; best = m; } } return best; }
    private static boolean ready; static String problem; static { try { System.loadLibrary("moonstereo"); ready = true; } catch (Throwable t) { problem = String.valueOf(t.getMessage()); } } static boolean available() { return ready; }
    static native long open(int threads); static native void close(long h); static native int send(long h, ByteBuffer in, int len, long pts); static native int take(long h, ByteBuffer out, long[] info); static native void flush(long h);
}
