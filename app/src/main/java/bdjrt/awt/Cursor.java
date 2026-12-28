// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt; public class Cursor { public static final int DEFAULT_CURSOR = 0; private final int t; public Cursor(int t) { this.t = t; } public int getType() { return t; } public static Cursor getDefaultCursor() { return new Cursor(0); } public static Cursor getPredefinedCursor(int t) { return new Cursor(t); } }
