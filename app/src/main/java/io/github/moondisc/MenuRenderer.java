// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.opengl.*; import bdjrt.awt.*; import java.util.*; import javax.microedition.khronos.egl.EGLConfig; import javax.microedition.khronos.opengles.GL10;
/** Shows the menu's frames with either backend and measures them. */
final class MenuRenderer implements GLSurfaceView.Renderer {
    interface Listener { /** Once a second: menu frames drawn per second. */ void live(double fps); void failed(Throwable t); void lost(); void requestRender(); void onGl(Runnable r); }
    private final Listener out; private final Object lock = new Object(); private ArrayList<Op> ops; private int waiting; private GpuBackend gpu; private int context, sw, sh;
    /** The menu's colours are HDR (UHD discs): convert them for the normal screen layer. */ volatile boolean hdr, subsHdr; volatile List<Subs.Pic> subs = new ArrayList<Subs.Pic>(); private volatile boolean useGpu = true; private boolean onGpu = true, dead; private long hudAt; private int drawn;
    MenuRenderer(Listener l) { out = l; }
    /** Called by the menu when a frame is complete. Holds the menu back when the renderer cannot keep up. */
    void publish() {
        ArrayList<Op> f = Recorder.take(); if (f.isEmpty()) return;
        synchronized (lock) {
            long a = area(f); boolean heavy = a >= HEAVY; long end = System.currentTimeMillis() + (heavy ? 3000 : 250); try { while (heavy ? waiting >= 1 : waiting >= 2 && (waiting >= 40 || queued + a > LIGHT)) { long left = end - System.currentTimeMillis(); if (left <= 0) break; lock.wait(left); } } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            if (ops == null) ops = f; else ops.addAll(f); queued += a; if (ops.size() > 200000) { ops = null; out.lost(); } waiting++;
        }
        out.requestRender();
    }
    /** Small frames need not wait for the screen: discs time a hundred of them before their menu comes, and leave its movements out when that takes longer than a second and a bit. Pixels, four full screens. */ private static final long LIGHT = 4 * 1920 * 1080; private long queued;
    private static final long HEAVY = 8 * 1920 * 1080; private static long area(List<Op> l) { long a = 0; for (Op o : l) a += pixels(o); return a; } static long pixels(Op o) { return Math.max(0, Math.min(o.cx2, o.x2) - Math.max(o.cx1, o.x1)) * (long) Math.max(0, Math.min(o.cy2, o.y2) - Math.max(o.cy1, o.y1)); }
    /** Pixels of a surface after everything drawn so far. Waits for the GL thread. */
    int[] read(final Image m) {
        publish(); final int[][] r = new int[1][]; final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1); out.onGl(new Runnable() { public void run() { try { if (gpu == null || dead || EGL14.eglGetCurrentContext().equals(EGL14.EGL_NO_CONTEXT)) return; draw(); r[0] = onGpu ? gpu.read(m) : m.pix; } catch (RuntimeException e) { fail(e); } finally { done.countDown(); } } });
        try { done.await(3, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } return r[0];
    }
    void discard() { shown = false; synchronized (lock) { ops = null; waiting = 0; queued = 0; lock.notifyAll(); } out.onGl(new Runnable() { public void run() { if (gpu != null && !dead && !EGL14.eglGetCurrentContext().equals(EGL14.EGL_NO_CONTEXT)) gpu.empty(); } }); }
    void toggleMode() { use(!useGpu); }
    private void use(boolean g) { useGpu = g; drawn = 0; hudAt = System.nanoTime(); out.requestRender(); }
    public void onSurfaceCreated(GL10 g, EGLConfig c) { context++; try { gpu = new GpuBackend(context); dead = false; } catch (RuntimeException e) { fail(e); } if (context > 1) out.lost(); }
    public void onSurfaceChanged(GL10 g, int w, int h) { sw = w; sh = h; }
    private void fail(Throwable t) { dead = true; out.failed(t); }
    /** Whether the disc's menu has anything on screen, checked shortly after it stops drawing. */
    volatile boolean shown; volatile int drawnFrames; private int seen = -1, checked = -1; private java.nio.ByteBuffer probe;
    /** Call a few times a second. */
    private long looked;
    /** Finds out whether the menu has anything on screen. Looks when drawing pauses; a menu that never stops moving is looked at now and then, seldom once it is known to be there because reading the picture back is slow. */
    void check() { final int n = drawnFrames; if (n == checked) return; long now = System.nanoTime() / 1000000; if (n != seen) { seen = n; if (now - looked < (shown ? 3000 : 300)) return; } looked = now; checked = n; out.onGl(new Runnable() { public void run() { if (gpu == null || dead || EGL14.eglGetCurrentContext().equals(EGL14.EGL_NO_CONTEXT)) return; Image s = Component.screen; boolean any = false; if (!onGpu) { int[] p = s.pix; if (p != null) for (int i = 0; i < p.length && !any; i += 3) any = p[i] >>> 24 > 8; } else { if (probe == null) probe = java.nio.ByteBuffer.allocateDirect(1920 * 1080 * 4); gpu.probe(s, probe); for (int i = 3; i < probe.capacity() && !any; i += 12) any = (probe.get(i) & 255) > 8; } shown = any; } }); }
    /** Runs the drawing calls waiting so far; returns how many menu frames they were. */
    private int draw() {
        ArrayList<Op> f; int frames; synchronized (lock) { f = ops; frames = waiting; ops = null; waiting = 0; queued = 0; lock.notifyAll(); } drawnFrames += frames;
        if (onGpu != useGpu) { onGpu = useGpu; if (onGpu) gpu.fromCpu(); else gpu.toCpu(); } if (f != null) if (onGpu) gpu.run(f); else CpuBackend.run(f); return frames;
    }
    /** Two eyes on the screen, see Stereo. */ volatile int split;
    public void onDrawFrame(GL10 g) {
        if (dead) return;
        try {
            int frames = draw(); boolean whole = Stereo.whole(sw, sh); int vw = whole ? sw : Math.min(sw, sh * 16 / 9), vh = whole ? sh : Math.min(sh, sw * 9 / 16); gpu.present(Component.screen, !onGpu, hdr, subs, subsHdr, (sw - vw) / 2, (sh - vh) / 2, vw, vh, split); GLES20.glFinish(); drawn += frames; tick(System.nanoTime());
        } catch (Throwable e) { fail(e); }
    }
    void tick(long t) { if (t - hudAt > 1000000000L) { out.live(drawn * 1e9 / (t - hudAt)); drawn = 0; hudAt = t; } }
}
