// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import bdjrt.awt.event.*;
public class BDJHelper {
    public static Thread getEventDispatchThread(EventQueue q) { return q == null ? null : q.thread(); } public static void stopEventQueue(EventQueue q) { q.stop(); }
    public static boolean postMouseEvent(int x, int y) { return false; } public static boolean postMouseEvent(int id) { return false; }
    public static boolean postKeyEvent(int id, int modifiers, int code) { Component c = BDToolkit.focus; if (c == null) return false; EventQueue q = BDToolkit.getEventQueue(c); if (q == null) return false; q.postEvent(id == KeyEvent.KEY_TYPED ? new KeyEvent(c, id, System.currentTimeMillis(), modifiers, KeyEvent.VK_UNDEFINED, (char) code) : new KeyEvent(c, id, System.currentTimeMillis(), modifiers, code, KeyEvent.CHAR_UNDEFINED)); return true; }
}
