// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.opengl.*; import bdjrt.awt.*; import java.util.*; import javax.microedition.khronos.egl.EGLConfig; import javax.microedition.khronos.opengles.GL10;
/** Shows the menu's frames with either backend and measures them. */
final class MenuRenderer implements GLSurfaceView.Renderer {
    interface Listener { void live(String s); void done(String s); void failed(Throwable t); void lost(); void requestRender(); void onGl(Runnable r); }
    private static final double WARM = 1.5, RUN = 8; static final double BUDGET = 1000 / 24.0;
    private final Listener out; private final Object lock = new Object(); private ArrayList<Op> ops; private int waiting; private GpuBackend gpu; private int context, sw, sh; private String gl = "?";
    /** The menu's colours are HDR (UHD discs): convert them for the normal screen layer. */ volatile boolean hdr, subsHdr; volatile List<Subs.Pic> subs = new ArrayList<Subs.Pic>(); private volatile boolean useGpu = true; private boolean onGpu = true, dead; private int step = -1; private double stepAt; private long hudAt, winAt; private final Meter hud = new Meter(), run = new Meter(); private StringBuilder report = new StringBuilder();
    static final class Meter { int n, late; double work, worst; void add(double ms) { n++; work += ms; worst = Math.max(worst, ms); if (ms > BUDGET) late++; } void clear() { n = late = 0; work = worst = 0; } }
    MenuRenderer(Listener l) { out = l; }
    /** Called by the menu when a frame is complete. Holds the menu back when the renderer cannot keep up. */
    void publish() {
        ArrayList<Op> f = Recorder.take(); if (f.isEmpty()) return;
        synchronized (lock) {
            long end = System.currentTimeMillis() + 250; try { while (waiting >= 2) { long left = end - System.currentTimeMillis(); if (left <= 0) break; lock.wait(left); } } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            if (ops == null) ops = f; else ops.addAll(f); if (ops.size() > 200000) { ops = null; out.lost(); } waiting++;
        }
        out.requestRender();
    }
    /** Pixels of a surface after everything drawn so far. Waits for the GL thread. */
    int[] read(final Image m) {
        publish(); final int[][] r = new int[1][]; final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1); out.onGl(new Runnable() { public void run() { try { if (gpu == null || dead || EGL14.eglGetCurrentContext().equals(EGL14.EGL_NO_CONTEXT)) return; draw(); r[0] = onGpu ? gpu.read(m) : m.pix; } catch (RuntimeException e) { fail(e); } finally { done.countDown(); } } });
        try { done.await(3, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } return r[0];
    }
    void discard() { shown = false; synchronized (lock) { ops = null; waiting = 0; lock.notifyAll(); } }
    void startBench() { step = 0; report = new StringBuilder(); apply(false); }
    void toggleMode() { step = -1; use(!useGpu); }
    private void apply(boolean gpuOn) { use(gpuOn); stepAt = System.nanoTime() / 1e9; run.clear(); }
    private void use(boolean g) { useGpu = g; hud.clear(); hudAt = System.nanoTime(); out.requestRender(); }
    public void onSurfaceCreated(GL10 g, EGLConfig c) { context++; gl = GLES20.glGetString(GLES20.GL_RENDERER); try { gpu = new GpuBackend(context); dead = false; } catch (RuntimeException e) { fail(e); } if (context > 1) out.lost(); }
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
        ArrayList<Op> f; int frames; synchronized (lock) { f = ops; frames = waiting; ops = null; waiting = 0; lock.notifyAll(); } drawnFrames += frames;
        if (onGpu != useGpu) { onGpu = useGpu; if (onGpu) gpu.fromCpu(); else gpu.toCpu(); } if (f != null) if (onGpu) gpu.run(f); else CpuBackend.run(f); return frames;
    }
    /** Two eyes on the screen, see Stereo. */ volatile int split;
    public void onDrawFrame(GL10 g) {
        if (dead) return;
        try {
            long t = System.nanoTime(); int frames = draw(), vw = Math.min(sw, sh * 16 / 9), vh = Math.min(sh, sw * 9 / 16); gpu.present(Component.screen, !onGpu, hdr, subs, subsHdr, (sw - vw) / 2, (sh - vh) / 2, vw, vh, split); GLES20.glFinish(); // include the GPU's own time
            long e = System.nanoTime(); if (frames > 0) for (int i = 0; i < frames; i++) { double ms = (e - t) / 1e6 / frames; hud.add(ms); if (step >= 0 && e / 1e9 - stepAt > WARM) { if (run.n == 0) winAt = e; run.add(ms); } } tick(e);
        } catch (Throwable e) { fail(e); }
    }
    private String name() { return useGpu ? L.t("draw_gpu") : L.t("draw_cpu"); }
    void tick(long t) {
        if (t - hudAt > 1000000000L) { out.live(String.format(Locale.US, "%s   %.1f fps%s%s", name(), hud.n * 1e9 / (t - hudAt), hud.n == 0 ? " " + L.t("still") : "   " + L.t("per_frame", hud.work / hud.n), step >= 0 ? "   " + L.t("test_n", step + 1) : "")); hud.clear(); hudAt = t; }
        if (step >= 0 && t / 1e9 - stepAt > WARM + RUN) {
            report.append(run.n < 2 ? name() + "\n   " + L.t("test_still") + "\n" : name() + "\n   " + L.t("test_result", (run.n - 1) * 1e9 / (t - winAt), run.work / run.n, run.worst, 100.0 * run.late / run.n));
            if (step == 0) { step = 1; apply(true); } else { step = -1; out.done(report + "GPU: " + gl + "\n" + sw + "×" + sh); }
        }
    }
}
