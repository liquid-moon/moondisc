// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.util.*;
/** Cutting undecoded sound into frames: sizes, order, time stamps, and what a simpler receiver gets. */
public class RawTest {
    private static void check(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) throw new AssertionError(what); }
    private static byte[] frame(int size, int... head) { byte[] b = new byte[size]; Arrays.fill(b, (byte) 0x55); for (int i = 0; i < head.length; i++) b[i] = (byte) head[i]; return b; }
    private static byte[] join(byte[]... p) { int n = 0; for (byte[] x : p) n += x.length; byte[] r = new byte[n]; n = 0; for (byte[] x : p) { System.arraycopy(x, 0, r, n, x.length); n += x.length; } return r; }
    private static List<String> cut(int kind, byte[] d, int step) { RawFrames f = new RawFrames(kind); List<String> l = new ArrayList<String>(); for (int i = 0; i < d.length; i += step) { f.add(d, i, Math.min(step, d.length - i), i == 0 ? 9000 : -1); while (f.next()) l.add(f.len + "/" + f.samples + "@" + f.pts); } return l; }
    public static void main(String[] a) {
        byte[] ac3 = frame(1792, 0x0B, 0x77, 0, 0, 0x1E, 0x40), plus = frame(512, 0x0B, 0x77, 0x40, 0xFF, 0x34, 0x80); // 448 kbit/s; a dependent part of six blocks
        byte[] core = frame(2012, 0x7F, 0xFE, 0x80, 1, 0xFC, 0x3C, 0x7D, 0xB4, 0x34), hd = frame(1000, 0x64, 0x58, 0x20, 0x25, 0, 0, 0, 0x7C, 0xE0);
        for (int step : new int[]{100000, 700, 13}) {
            check("Dolby Digital, packets of " + step, cut(RawFrames.AC3, join(ac3, ac3, ac3), step).equals(Arrays.asList("1792/1536@9000", "1792/1536@11880", "1792/1536@14760")));
            check("the 7.1 part of Dolby Digital Plus stays with its frame", cut(RawFrames.EAC3, join(ac3, plus, ac3, plus, ac3, plus), step).equals(Arrays.asList("2304/1536@9000", "2304/1536@11880")));
            check("DTS-HD whole", cut(RawFrames.DTSHD, join(core, hd, core, hd, core, hd), step).equals(Arrays.asList("3012/512@9000", "3012/512@9960")));
            check("DTS-HD for a plain DTS receiver", cut(RawFrames.DTS, join(core, hd, core, hd, core, hd), step).equals(Arrays.asList("2012/512@9000", "2012/512@9960", "2012/512@10920")));
            check("begins in the middle of a frame", cut(RawFrames.AC3, join(Arrays.copyOfRange(ac3, 900, 1792), ac3, ac3), step).size() == 2);
        }
        RawFrames f = new RawFrames(RawFrames.EAC3); List<Long> at = new ArrayList<Long>(); for (int i = 0; i < 6; i++) { byte[] p = join(ac3, plus); f.add(p, 0, p.length, 9000 + i * 5000); while (f.next()) at.add(f.pts); }
        check("each packet's own time stamp is kept: " + at, at.equals(Arrays.asList(9000L, 14000L, 19000L, 24000L, 29000L)));
        Random r = new Random(1); byte[] noise = new byte[300000]; for (int kind = 1; kind < 6; kind++) for (int i = 0; i < 30; i++) { r.nextBytes(noise); cut(kind, noise, 1 + r.nextInt(5000)); } check("noise does no harm", true);
        check("PCM is never sent this way", RawFrames.kinds(0x80).length == 0);
    }
}
