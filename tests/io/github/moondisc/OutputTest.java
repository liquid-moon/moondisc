// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.util.*;
/** Which way a box sends a disc to the TV when the TV is to enlarge it. */
public class OutputTest {
    static int bad; static void check(String what, int[] got, int id) { boolean ok = got == null ? id == 0 : got[0] == id; if (!ok) bad++; System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + Arrays.toString(got)); }
    public static void main(String[] a) {
        int[][] box = {{1, 3840, 2160, 59940}, {2, 3840, 2160, 23976}, {3, 1920, 1080, 60000}, {4, 1920, 1080, 59940}, {5, 1920, 1080, 50000}, {6, 1920, 1080, 25000}, {7, 1920, 1080, 24000}, {8, 1920, 1080, 23976}, {9, 1280, 720, 59940}, {10, 1920, 1080, 29970}, {11, 4096, 2160, 24000}};
        int[] now = box[0];
        check("a film of 23.976", Output.pick(box, now, new int[]{1080, 23976}, true), 8); check("24", Output.pick(box, now, new int[]{1080, 24000}, true), 7); check("25", Output.pick(box, now, new int[]{1080, 25000}, true), 5); check("29.97", Output.pick(box, now, new int[]{1080, 29970}, true), 4); check("720p at 59.94", Output.pick(box, now, new int[]{720, 59940}, true), 4); check("720p at 50", Output.pick(box, now, new int[]{720, 50000}, true), 5);
        check("the rate is not to follow", Output.pick(box, now, new int[]{1080, 23976}, false), 4); check("rate not known", Output.pick(box, now, new int[]{1080, 0}, true), 4);
        check("4K stays", Output.pick(box, now, new int[]{2160, 23976}, true), 0); check("film not known", Output.pick(box, now, null, true), 0); check("already 1080p", Output.pick(box, box[3], new int[]{1080, 23976}, true), 0); check("a TV without 1080p", Output.pick(new int[][]{box[0], box[1]}, now, new int[]{1080, 23976}, true), 0);
        int[][] few = {box[0], box[2]}; check("only 60 Hz", Output.pick(few, now, new int[]{1080, 23976}, true), 3);
        boolean phone = !Arrays.asList(Settings.list(false)).contains(Settings.ENLARGE), tv = Arrays.asList(Settings.list(true)).contains(Settings.ENLARGE); check("the setting is there on TVs only", phone && tv ? new int[]{1} : null, 1);
        for (String d : a) System.out.println(d + ": " + Arrays.toString(Output.film(new java.io.File(d))));
        System.out.println("failed: " + bad); System.exit(bad == 0 ? 0 : 1);
    }
}
