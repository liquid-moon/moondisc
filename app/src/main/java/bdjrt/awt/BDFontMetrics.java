// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class BDFontMetrics extends FontMetrics { private BDFontMetrics(Font f) { super(f); } public static void init() { } public static void shutdown() { } public static FontMetrics getFontMetrics(Font f) { return new BDFontMetrics(f); } }
