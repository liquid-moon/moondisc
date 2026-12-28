// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public class FocusEvent extends ComponentEvent { public static final int FOCUS_FIRST = 1004, FOCUS_GAINED = 1004, FOCUS_LOST = 1005, FOCUS_LAST = 1005; private final boolean temp; public FocusEvent(Component s, int id) { this(s, id, false); } public FocusEvent(Component s, int id, boolean t) { super(s, id); temp = t; } public boolean isTemporary() { return temp; } public Component getOppositeComponent() { return null; } }
