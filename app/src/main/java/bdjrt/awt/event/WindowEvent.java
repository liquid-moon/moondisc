// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public class WindowEvent extends ComponentEvent { public static final int WINDOW_FIRST = 200, WINDOW_OPENED = 200, WINDOW_CLOSING = 201, WINDOW_CLOSED = 202, WINDOW_ICONIFIED = 203, WINDOW_DEICONIFIED = 204, WINDOW_ACTIVATED = 205, WINDOW_DEACTIVATED = 206, WINDOW_LAST = 209; public WindowEvent(Window s, int id) { super(s, id); } public Window getWindow() { return source instanceof Window ? (Window) source : null; } }
