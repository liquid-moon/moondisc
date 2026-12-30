// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.opengl.GLES20; import bdjrt.awt.*; import java.lang.ref.*; import java.nio.*; import java.util.*;
/** Runs the recorded drawing calls on the GPU. Surfaces are textures the GPU draws into. */
final class GpuBackend {
    private static final int F = 8, MAX = 600; private final float[] v = new float[MAX * 6 * F]; private final FloatBuffer vb = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private int context; private final int program, white, aPos, aUv, aCol, uBgra, uHdr; private int n, tex, stream; private boolean replace, swizzle; private float sdr; private IntBuffer pixels;
    GpuBackend(int context) {
        this.context = context; program = GLES20.glCreateProgram();
        shader(GLES20.GL_VERTEX_SHADER, "attribute vec2 p;attribute vec2 t;attribute vec4 c;varying vec2 u;varying vec4 k;void main(){gl_Position=vec4(p,0.,1.);u=t;k=c;}");
        shader(GLES20.GL_FRAGMENT_SHADER, "precision mediump float;varying highp vec2 u;varying vec4 k;uniform sampler2D s;uniform float bgra,hdr;"
            + "\n#ifdef GL_FRAGMENT_PRECISION_HIGH\n#define H highp\n#else\n#define H mediump\n#endif\n"
            + "vec4 sdr(vec4 q){if(q.a<.002)return vec4(0.);H vec3 e=pow(clamp(q.rgb/q.a,0.,1.),vec3(.0126833));e=pow(max(e-.8359375,0.)/(18.8515625-18.6875*e),vec3(6.2773946))*hdr;" // PQ to light, 1 = 400 nits: the white of UHD menus
            + "e=vec3(dot(e,vec3(1.6605,-.5876,-.0728)),dot(e,vec3(-.1246,1.1329,-.0083)),dot(e,vec3(-.0182,-.1006,1.1187)));return vec4(pow(clamp(e,0.,1.),vec3(.4545))*q.a,q.a);}" // BT.2020 to BT.709
            + "void main(){vec4 q=texture2D(s,u);q=(bgra>.5?q.bgra:q)*k;gl_FragColor=hdr>.5?sdr(q):q;}");
        GLES20.glLinkProgram(program); int[] ok = new int[1]; GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw new IllegalStateException("link: " + GLES20.glGetProgramInfoLog(program));
        aPos = GLES20.glGetAttribLocation(program, "p"); aUv = GLES20.glGetAttribLocation(program, "t"); aCol = GLES20.glGetAttribLocation(program, "c"); uBgra = GLES20.glGetUniformLocation(program, "bgra"); uHdr = GLES20.glGetUniformLocation(program, "hdr");
        IntBuffer one = buffer(1); one.put(-1); at(one, 0); white = texture(); GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, one);
    }
    /** Through the base type: the covariant overrides are missing on older Android. */
    private static void at(Buffer b, int p) { b.position(p); }
    private static IntBuffer buffer(int n) { return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer(); }
    private void shader(int type, String src) { int s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s); int[] ok = new int[1]; GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw new IllegalStateException("shader: " + GLES20.glGetShaderInfoLog(s)); GLES20.glAttachShader(program, s); }
    private static int texture() {
        int[] t = new int[1]; GLES20.glGenTextures(1, t, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]); int[] k = {GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T};
        for (int i = 0; i < 4; i++) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k[i], i < 2 ? GLES20.GL_LINEAR : GLES20.GL_CLAMP_TO_EDGE); return t[0];
    }
    /** Remembers the GPU objects of a picture, to delete them after the menu lets go of it. */
    private static final class Held extends PhantomReference<Image> { final int texture; int framebuffer; Held(Image m, int t) { super(m, GONE); texture = t; } }
    private static final ReferenceQueue<Image> GONE = new ReferenceQueue<Image>(); private final Set<Held> HELD = new HashSet<Held>();
    private void release() { for (Reference<?> r; (r = GONE.poll()) != null; ) { Held h = (Held) r; if (!HELD.remove(h)) continue; if (h.framebuffer != 0) GLES20.glDeleteFramebuffers(1, new int[]{h.framebuffer}, 0); GLES20.glDeleteTextures(1, new int[]{h.texture}, 0); } }
    /** Deletes every picture at once, when a disc is closed. Waiting for the garbage collector left those of the old disc beside those of the next, too much for a projector with 2 GB. What is still needed is uploaded again. */
    void empty() { flush(); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); for (Held h : HELD) { if (h.framebuffer != 0) GLES20.glDeleteFramebuffers(1, new int[]{h.framebuffer}, 0); GLES20.glDeleteTextures(1, new int[]{h.texture}, 0); } HELD.clear(); context += 1 << 16; tex = 0; }
    /** Moves all surfaces to main memory, for the CPU backend. */
    void toCpu() { for (Image m : Image.surfaces()) if (m.context == context) m.pix = read(m); }
    /** Lets the GPU pick up what the CPU backend drew. */
    void fromCpu() { for (Image m : Image.surfaces()) if (m.pix != null && m.context == context) { IntBuffer b = buffer(m.w * m.h); int[] o = new int[m.pix.length]; for (int i = 0; i < o.length; i++) { int c = m.pix[i]; o[i] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255; } b.put(o); at(b, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, m.texture); GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, m.w, m.h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b); m.pix = null; } }
    /** Makes sure the picture or surface exists on the GPU. Leaves texture and framebuffer bindings changed. */
    private void prepare(Image m) {
        if (m.context == context) return; m.context = context; m.texture = texture(); IntBuffer b = null; Held held = new Held(m, m.texture); HELD.add(held);
        int[] px = m.surface ? m.pix : m.pixels(); if (px != null) { int[] o = new int[px.length]; for (int i = 0; i < o.length; i++) { int c = px[i]; o[i] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255; } b = buffer(o.length); b.put(o); at(b, 0); if (m.surface || m.file != null || m.source != null) m.pix = null; }
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, m.w, m.h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b); if (!m.surface) return;
        int[] f = new int[1]; GLES20.glGenFramebuffers(1, f, 0); m.framebuffer = held.framebuffer = f[0]; GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, m.framebuffer); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, m.texture, 0);
        int s = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER); if (s != GLES20.GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("framebuffer 0x" + Integer.toHexString(s)); GLES20.glViewport(0, 0, m.w, m.h); if (b != null) return; GLES20.glClearColor(0, 0, 0, 0); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }
    /** Pixels, four full screens. */ private static final long SHARE = 4 * 1920 * 1080;
    void run(List<Op> ops) {
        release(); GLES20.glUseProgram(program); n = 0; tex = 0; swizzle = false; Image target = null; long area = 0;
        for (int i = 0; i < ops.size(); i++) {
            Op o = ops.get(i); if ((area += MenuRenderer.pixels(o)) > SHARE) { flush(); GLES20.glFinish(); area = 0; } /* the rest of the app draws on the same GPU and must get its turn */ if (o.target.context != context || o.src != null && o.src.context != context) { flush(); prepare(o.target); if (o.src != null) prepare(o.src); target = null; tex = 0; }
            if (o.target != target) { flush(); target = o.target; GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target.framebuffer); GLES20.glViewport(0, 0, target.w, target.h); }
            state(o.src == null ? white : o.src.texture, o.replace); int xa = Math.max(o.cx1, o.x1), xb = Math.min(o.cx2, o.x2), ya = Math.max(o.cy1, o.y1), yb = Math.min(o.cy2, o.y2); if (xa >= xb || ya >= yb) continue; float a = o.alpha, sx = 2f / target.w, sy = 2f / target.h, x1 = xa * sx - 1, x2 = xb * sx - 1, y1 = ya * sy - 1, y2 = yb * sy - 1; // row 0 at the bottom, so the texture reads like an uploaded picture
            if (o.src == null) quad(x1, y1, x2, y2, 0, 0, 1, 1, (o.color >> 16 & 255) / 255f * a, (o.color >> 8 & 255) / 255f * a, (o.color & 255) / 255f * a, (o.color >>> 24) / 255f * a);
            else { float ku = (o.u2 - o.u1) / (float) (o.x2 - o.x1) / o.src.w, kv = (o.v2 - o.v1) / (float) (o.y2 - o.y1) / o.src.h, u0 = o.u1 / (float) o.src.w, v0 = o.v1 / (float) o.src.h; quad(x1, y1, x2, y2, u0 + (xa - o.x1) * ku, v0 + (ya - o.y1) * kv, u0 + (xb - o.x1) * ku, v0 + (yb - o.y1) * kv, a, a, a, a); }
        }
        flush();
    }
    void probe(Image m, ByteBuffer b) { flush(); prepare(m); at(b, 0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, m.framebuffer); GLES20.glReadPixels(0, 0, m.w, m.h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b); }
    /** Reads a surface back as premultiplied ARGB. */
    int[] read(Image m) { flush(); prepare(m); IntBuffer b = buffer(m.w * m.h); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, m.framebuffer); GLES20.glReadPixels(0, 0, m.w, m.h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b); int[] o = new int[m.w * m.h]; at(b, 0); b.get(o); for (int i = 0; i < o.length; i++) { int c = o[i]; o[i] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255; } return o; }
    private void state(int t, boolean r) { if (t != tex || r != replace || n + 6 > MAX * 6) { flush(); tex = t; replace = r; } }
    private void flush() {
        if (n == 0) return; if (replace) GLES20.glDisable(GLES20.GL_BLEND); else { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); }
        at(vb, 0); vb.put(v, 0, n * F); GLES20.glUniform1f(uBgra, swizzle ? 1 : 0); GLES20.glUniform1f(uHdr, sdr); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex); attr(aPos, 2, 0); attr(aUv, 2, 2); attr(aCol, 4, 4); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n); n = 0;
    }
    private void attr(int a, int size, int off) { at(vb, off); GLES20.glEnableVertexAttribArray(a); GLES20.glVertexAttribPointer(a, size, GLES20.GL_FLOAT, false, F * 4, vb); }
    private void quad(float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, float r, float g, float b, float a) { vert(x1, y1, u1, v1, r, g, b, a); vert(x2, y1, u2, v1, r, g, b, a); vert(x1, y2, u1, v2, r, g, b, a); vert(x1, y2, u1, v2, r, g, b, a); vert(x2, y1, u2, v1, r, g, b, a); vert(x2, y2, u2, v2, r, g, b, a); }
    private void vert(float x, float y, float u, float t, float r, float g, float b, float a) { int i = n++ * F; v[i] = x; v[i + 1] = y; v[i + 2] = u; v[i + 3] = t; v[i + 4] = r; v[i + 5] = g; v[i + 6] = b; v[i + 7] = a; }
    /** Shows the graphics plane in the window. fromCpu: upload the pixels the CPU drew. */
    void present(Image s, boolean fromCpu, boolean hdr, List<Subs.Pic> subs, boolean subsHdr, int x, int y, int w, int h, int split) {
        GLES20.glUseProgram(program); release(); n = 0; int t; for (Subs.Pic p : subs) prepare(p.image);
        if (fromCpu) {
            if (s.pix == null) s.pix = new int[s.w * s.h]; if (pixels == null) pixels = buffer(s.w * s.h); at(pixels, 0); pixels.put(s.pix); at(pixels, 0);
            if (stream == 0) { stream = texture(); GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, s.w, s.h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels); } else { GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, stream); GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, s.w, s.h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels); } t = stream;
        } else { prepare(s); t = s.texture; }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glDisable(GLES20.GL_SCISSOR_TEST); GLES20.glClearColor(0, 0, 0, 0); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); for (int k = 0; k < (split == Stereo.SIDE || split == Stereo.TOP ? 2 : 1); k++) { if (split == Stereo.SIDE) GLES20.glViewport(x + k * w / 2, y, w / 2, h); else if (split == Stereo.TOP) { int one = (h - Stereo.gap(w, h)) / 2; GLES20.glViewport(x, y + k * (h - one), w, one); } else GLES20.glViewport(x, y, w, h); for (Subs.Pic p : subs) { swizzle = false; sdr = subsHdr ? 50 : 0; replace = false; tex = p.image.texture; quad(p.x / 960f - 1, 1 - p.y / 540f, (p.x + p.w) / 960f - 1, 1 - (p.y + p.h) / 540f, 0, 0, 1, 1, 1, 1, 1, 1); flush(); } swizzle = fromCpu; sdr = hdr ? 25 : 0; tex = t; replace = false; quad(-1, 1, 1, -1, 0, 0, 1, 1, 1, 1, 1, 1); flush(); } swizzle = false; sdr = 0;
    }
}
