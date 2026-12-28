// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.util.*;
/** Addresses handed over by other apps: moondisc://open?src=..., where src is a path as Kodi writes it. */
final class Link {
    static final String SCHEME = "moondisc";
    /** {host, share, folder..., file} for a network drive, {null, path} for a file here, null for anything else. Accounts in the address are thrown away. */
    static String[] parse(String s) {
        if (s == null) return null; s = s.trim(); String low = s.toLowerCase(Locale.ROOT); if (!low.endsWith(".iso")) return null; if (s.startsWith("/")) return bad(s) ? null : new String[]{null, s}; if (low.startsWith("file://")) return parse(s.substring(7)); if (!low.startsWith("smb://")) return null;
        String[] p = s.substring(6).split("/+"); if (p.length < 3) return null; String h = p[0].substring(p[0].lastIndexOf('@') + 1); if (h.length() == 0 || !h.matches("[\\p{L}\\p{N}._:\\[\\]-]+")) return null; for (int i = 1; i < p.length; i++) if (p[i].length() == 0 || p[i].equals(".") || p[i].equals("..") || p[i].indexOf('\\') >= 0) return null; p[0] = h; return p;
    }
    private static boolean bad(String s) { return ("/" + s + "/").contains("/../"); }
}
