// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.nio.ByteBuffer;
/** FFmpeg's picture decoder for VC-1, which newer devices have no decoder for (libmoonvideo.so). */
final class SoftVideo {
    private static boolean ready; static String problem; static { try { System.loadLibrary("moonvideo"); ready = true; } catch (Throwable t) { problem = String.valueOf(t.getMessage()); } } static boolean available() { return ready; }
    static native long open(byte[] head, int w, int h, int fast); static native void close(long h); static native int send(long h, ByteBuffer in, int len, long pts, boolean skip); static native int take(long h, ByteBuffer out, long[] info); static native void flush(long h);
}
