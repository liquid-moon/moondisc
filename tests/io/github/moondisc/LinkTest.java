// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.util.Arrays;

/** Links from other apps: moondisc://open?src=... */
public class LinkTest {
    public static void main(String[] a) {
        String[][] t = {
            {"smb://nas/Films/A, B (3D) 電影.iso", "[nas, Films, A, B (3D) 電影.iso]"}, {"smb://user:secret@nas/s/d/x.ISO", "[nas, s, d, x.ISO]"}, {"/storage/A/x.iso", "[null, /storage/A/x.iso]"},
            {"smb://nas/v/x.BIN", "[nas, v, x.BIN]"}, {"/a/../data/x.iso", "null"}, {"smb://h/s/../x.iso", "null"}, {"smb://h/x.iso", "null"}, {"http://h/x.iso", "null"}, {"smb://h/s/x.mkv", "null"}, {null, "null"}};
        int bad = 0;
        for (String[] x : t) {
            String r = Arrays.toString(Link.parse(x[0]));
            boolean ok = r.equals(x[1]);
            if (!ok) bad++;
            System.out.println((ok ? "ok   " : "FAIL ") + x[0] + " -> " + r);
        }
        if (bad > 0) System.exit(1);
    }
}
