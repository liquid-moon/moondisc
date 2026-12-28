// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public class PaintEvent extends ComponentEvent { public static final int PAINT = 800, UPDATE = 801; public PaintEvent(Component s, int id, Rectangle r) { super(s, id); } }
