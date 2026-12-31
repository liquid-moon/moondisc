// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.*; import android.view.Surface; import java.io.IOException; import java.nio.ByteBuffer; import java.util.*;
/** What the player needs from a picture decoder: the device's own, or one that runs on the processor. */
abstract class Decoder {
    abstract int in(); abstract ByteBuffer buffer(int i); abstract void queue(int i, int n, long us, boolean end); abstract int out(MediaCodec.BufferInfo b, long us); abstract void drop(int i); abstract void show(int i, long ns); abstract void flush(); abstract void close(); abstract String name(); /** Runs on the device's own video hardware, or at least through its own decoder. */ boolean chip() { return false; } /** For the log: where the time went since the last call. */ String pace() { return ""; } /** Pictures before this time stamp come too late to be shown: a decoder may spare itself the trouble with them. */ void deadline(long us) { } /** The picture is behind the sound. */ void late() { }

    static final class Hard extends Decoder {
        private final MediaCodec c; Hard(MediaFormat f, Surface s, String name) throws IOException { c = name != null ? MediaCodec.createByCodecName(name) : MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)); try { c.configure(f, s, null, 0); c.start(); } catch (RuntimeException e) { c.release(); throw e; } }
        int in() { return c.dequeueInputBuffer(0); } ByteBuffer buffer(int i) { ByteBuffer b = c.getInputBuffer(i); b.clear(); return b; } void queue(int i, int n, long us, boolean end) { c.queueInputBuffer(i, 0, n, us, end ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0); } int out(MediaCodec.BufferInfo b, long us) { return c.dequeueOutputBuffer(b, us); }
        void drop(int i) { c.releaseOutputBuffer(i, false); } void show(int i, long ns) { if (ns == 0) c.releaseOutputBuffer(i, true); else c.releaseOutputBuffer(i, ns); } void flush() { c.flush(); } void close() { try { c.stop(); } catch (RuntimeException ignored) { } c.release(); } String name() { return c.getName(); } boolean chip() { return true; }
    }

    /** Both eyes of a 3D disc in the device's own decoder, as one stream with twice the pictures, see Merge. The pictures go to textures; a pair of them counts as one picture here. Everything runs on the player's thread. */
    static final class Eyes extends Decoder {
        private static final int STEP = 4000; /* us from the first eye's time stamp to the second's */ private final MediaCodec c; private final Merge merge; private final Painter to; private final ByteBuffer in = ByteBuffer.wrap(new byte[6 << 20]); private final ArrayDeque<Long> sent = new ArrayDeque<Long>(); private int part; /* 0 = nothing waits, 1 = the first eye, 2 = the second, 3 = the end */ private long stamp; private boolean first, over, skip; private long limit = Long.MIN_VALUE; private final MediaCodec.BufferInfo b = new MediaCodec.BufferInfo(); private int lost; private long asked, put; private int pairs, ins, skipped; void deadline(long us) { limit = us; }
        Eyes(byte[] d, int n, int w, int h, int rate, Painter p) throws IOException {
            merge = new Merge(); merge.pair(d, n); to = p; MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h); f.setByteBuffer("csd-0", ByteBuffer.wrap(merge.sets)); f.setByteBuffer("csd-1", ByteBuffer.wrap(merge.names)); f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 3 << 20); f.setInteger(MediaFormat.KEY_PRIORITY, 0); if (rate > 0) f.setInteger(MediaFormat.KEY_FRAME_RATE, Math.round(rate / 500f)); merge.reset();
            Surface s = p.film(w, h); c = MediaCodec.createDecoderByType("video/avc"); try { c.configure(f, s, null, 0); c.start(); } catch (RuntimeException e) { c.release(); throw e; }
        }
        int in() { push(); return part == 0 ? 0 : -1; } ByteBuffer buffer(int i) { in.clear(); return in; }
        void queue(int i, int n, long us, boolean end) { if (end) part = 3; else { long t0 = System.nanoTime(); try { merge.pair(in.array(), n); put += System.nanoTime() - t0; ins++; } catch (IOException e) { throw new IllegalStateException("cannot be made one stream: " + e.getMessage()); } stamp = us; part = 1; } push(); }
        private void push() {
            while (part != 0) {
                int i = c.dequeueInputBuffer(0); if (i < 0) return; if (part == 3) { c.queueInputBuffer(i, 0, 0, stamp + 2 * STEP, MediaCodec.BUFFER_FLAG_END_OF_STREAM); part = 0; return; } ByteBuffer q = c.getInputBuffer(i); q.clear(); int a = part == 1 ? 0 : merge.cut, n = (part == 1 ? merge.cut : merge.end) - a; if (n > q.capacity()) throw new IllegalStateException("a picture of " + n + " bytes does not fit"); q.put(merge.out, a, n);
                if (part == 1) sent.add(stamp); c.queueInputBuffer(i, 0, n, part == 1 ? stamp : stamp + STEP, 0); part = part == 1 ? 2 : 0;
            }
        }
        int out(MediaCodec.BufferInfo r, long us) {
            for (int k = 0; k < 6; k++) {
                push(); if (over) { r.set(0, 0, stamp + 2 * STEP, MediaCodec.BUFFER_FLAG_END_OF_STREAM); return 0; } long t0 = System.nanoTime(); int i = c.dequeueOutputBuffer(b, us); asked += System.nanoTime() - t0; if (i < 0) return -1; if ((b.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { over = true; /* some mark the last picture itself */ if (b.size == 0) { c.releaseOutputBuffer(i, false); continue; } }
                long t = b.presentationTimeUs; while (!sent.isEmpty() && t > sent.peek() + STEP * 3 / 2) { sent.poll(); first = false; } boolean second = !sent.isEmpty() && t > sent.peek() + STEP / 2; if (sent.isEmpty() || second && !first) { c.releaseOutputBuffer(i, false); if (second) sent.poll(); lost++; if (lost > 100) throw new IllegalStateException("the eyes come apart"); continue; }
                if (!second) skip = t < limit; if (skip) { c.releaseOutputBuffer(i, false); first = !second; if (second) { r.set(0, 1, sent.poll(), 0); lost = 0; skipped++; return 0; } continue; }
                to.expect(); c.releaseOutputBuffer(i, true); if (!to.take(second ? 1 : 0)) throw new IllegalStateException("no picture from the decoder's surface"); first = !second; if (second) { r.set(0, 1, sent.poll(), 0); lost = 0; pairs++; return 0; }
            } return -1;
        }
        void drop(int i) { } void show(int i, long ns) { if (!skip) to.pair(ns); } void flush() { c.flush(); skip = false; sent.clear(); part = 0; first = over = false; merge.reset(); }
        void close() { try { c.stop(); } catch (RuntimeException ignored) { } c.release(); to.close(); } String name() { return c.getName() + " (both eyes in one stream)"; } String pace() { int n = Math.max(1, pairs); String s = String.format(Locale.US, ", 3D per pair: rewriting %.1f, waiting for the decoder %.1f", put / 1e6 / Math.max(1, ins), asked / 1e6 / n) + to.pace(n) + ", " + pairs + " drawn, " + skipped + " left out early"; asked = put = 0; pairs = ins = skipped = 0; return s; } boolean chip() { return true; }
    }

    /** FFmpeg on a thread of its own, a few pictures ahead; the caller's thread puts them on the screen. */
    static final class Soft extends Decoder implements Runnable {
        interface Screen { void draw(ByteBuffer yuv, int w, int h, boolean two, long ns); void close(); }
        /** The decoding itself. send: 1 = take pictures, then call with len -1. */ interface Core { int send(ByteBuffer in, int len, long pts, boolean skip); int take(ByteBuffer out, long[] info); void flush(); void close(); String name(); }
        static Core vc1(byte[] head, int w, int h) throws IOException { final long d = SoftVideo.open(head, w, h, Runtime.getRuntime().availableProcessors() > 4 ? 0 : 1); if (d == 0) throw new IOException("built-in video decoder failed to start"); return new Core() { public int send(ByteBuffer in, int n, long t, boolean skip) { return n < 0 ? 0 : Math.min(0, SoftVideo.send(d, in, n, t, skip)); } public int take(ByteBuffer out, long[] info) { return SoftVideo.take(d, out, info); } public void flush() { SoftVideo.flush(d); } public void close() { SoftVideo.close(d); } public String name() { return "built-in VC-1 (FFmpeg)"; } }; }
        static Core dvd(int w, int h) throws IOException { final long d = SoftVideo.openDvd(); if (d == 0) throw new IOException("built-in video decoder failed to start"); return new Core() { public int send(ByteBuffer in, int n, long t, boolean skip) { return n < 0 ? 0 : SoftVideo.sendDvd(d, in, n, t, skip); } public int take(ByteBuffer out, long[] info) { return SoftVideo.takeDvd(d, out, info); } public void flush() { SoftVideo.flushDvd(d); } public void close() { SoftVideo.closeDvd(d); } public String name() { return "built-in MPEG-2 (FFmpeg)"; } }; }
        static Core eyes() throws IOException { int n = Runtime.getRuntime().availableProcessors(); final int k = n > 6 ? 5 : Math.max(1, n); final long d = Stereo.open(k); if (d == 0) throw new IOException("built-in 3D decoder failed to start"); return new Core() { public int send(ByteBuffer in, int l, long t, boolean skip) { return Stereo.send(d, in, l, t); } public int take(ByteBuffer out, long[] info) { return Stereo.take(d, out, info); } public void flush() { Stereo.flush(d); } public void close() { Stereo.close(d); } public String name() { return "built-in 3D (edge264, " + k + " threads)"; } }; }
        private static final int IN = 4; private final int OUT; private final Core core; private final Screen screen; private final ByteBuffer[] ins = new ByteBuffer[IN], outs; private final int[] size = new int[IN]; private final long[] stamp = new long[IN], us; private final int[] w, q; private final boolean[] two;
        private final ArrayDeque<Integer> freeIn = new ArrayDeque<Integer>(), todo = new ArrayDeque<Integer>(), freeOut = new ArrayDeque<Integer>(), done = new ArrayDeque<Integer>(); private int turn, busy; private boolean dead; private volatile long hurry; private final Thread thread;
        Soft(Core c, int w, int hh, int eyes, Screen s) {
            core = c; OUT = eyes == 2 ? 6 : 8; outs = new ByteBuffer[OUT]; us = new long[OUT]; this.w = new int[OUT]; q = new int[OUT]; two = new boolean[OUT]; screen = s; for (int i = 0; i < IN; i++) { ins[i] = ByteBuffer.allocateDirect(eyes * 3 << 20); freeIn.add(i); } for (int i = 0; i < OUT; i++) { outs[i] = ByteBuffer.allocateDirect(w * (hh + 15 & ~15) * 3 / 2 * eyes); freeOut.add(i); }
            thread = new Thread(this, "soft-video"); thread.setPriority(Thread.MAX_PRIORITY - 1); thread.start();
        }
        synchronized int in() { Integer i = freeIn.poll(); return i == null ? -1 : i; } ByteBuffer buffer(int i) { ins[i].clear(); return ins[i]; } synchronized void queue(int i, int n, long t, boolean end) { size[i] = end ? 0 : n; stamp[i] = t; todo.add(i); notifyAll(); }
        synchronized int out(MediaCodec.BufferInfo b, long wait) { if (done.isEmpty() && wait > 0) try { wait(Math.max(1, wait / 1000)); } catch (InterruptedException e) { } Integer i = done.poll(); if (i == null) return -1; b.set(0, 1, us[i], w[i] == 0 ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0); return i; }
        synchronized void drop(int i) { freeOut.add(i); notifyAll(); } void show(int i, long ns) { if (w[i] > 0) screen.draw(outs[i], w[i], q[i], two[i], ns); drop(i); } void late() { hurry = System.nanoTime() + 1500000000L; } String name() { return core.name(); }
        void flush() { synchronized (this) { turn++; freeIn.clear(); todo.clear(); done.clear(); freeOut.clear(); notifyAll(); while (busy > 0) try { wait(); } catch (InterruptedException e) { return; } core.flush(); for (int i = 0; i < IN; i++) freeIn.add(i); for (int i = 0; i < OUT; i++) freeOut.add(i); } }
        void close() { synchronized (this) { dead = true; notifyAll(); } try { thread.join(); } catch (InterruptedException e) { } core.close(); screen.close(); }
        public void run() {
            long[] info = new long[4]; while (true) {
                int i, my; synchronized (this) { while (!dead && todo.isEmpty()) try { wait(); } catch (InterruptedException e) { return; } if (dead) return; i = todo.poll(); my = turn; busy = 1; }
                int more = core.send(ins[i], size[i], stamp[i], System.nanoTime() < hurry); boolean end = size[i] == 0; synchronized (this) { if (my == turn) freeIn.add(i); }
                while (true) {
                    int o; synchronized (this) { while (!dead && my == turn && freeOut.isEmpty()) try { wait(); } catch (InterruptedException e) { return; } if (dead || my != turn) break; o = freeOut.poll(); }
                    int r = core.take(outs[o], info); synchronized (this) { if (dead || my != turn) break; if (r == 1) { us[o] = info[0]; w[o] = (int) info[1]; q[o] = (int) info[2]; two[o] = info[3] != 0; done.add(o); notifyAll(); } else if (r < 0 && end) { w[o] = 0; us[o] = Long.MAX_VALUE / 4; done.add(o); notifyAll(); } else freeOut.addFirst(o); } if (r == 1) continue; if (more != 1) break; more = core.send(null, -1, 0, false);
                }
                synchronized (this) { busy = 0; notifyAll(); }
            }
        }
    }
}
