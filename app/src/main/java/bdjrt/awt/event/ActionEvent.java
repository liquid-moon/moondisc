// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public class ActionEvent extends AWTEvent { public static final int ACTION_FIRST = 1001, ACTION_PERFORMED = 1001, ACTION_LAST = 1001; private final String c; private final int m; public ActionEvent(Object s, int id, String c) { this(s, id, c, 0); } public ActionEvent(Object s, int id, String c, int m) { super(s, id); this.c = c; this.m = m; } public String getActionCommand() { return c; } public int getModifiers() { return m; } }
