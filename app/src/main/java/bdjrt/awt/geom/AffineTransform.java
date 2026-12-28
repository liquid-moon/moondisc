// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.geom; public class AffineTransform { public final double tx, ty; public AffineTransform() { this(0, 0); } private AffineTransform(double x, double y) { tx = x; ty = y; } public static AffineTransform getTranslateInstance(double x, double y) { return new AffineTransform(x, y); } public double getTranslateX() { return tx; } public double getTranslateY() { return ty; } }
