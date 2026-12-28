// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
/** Pixel filters are applied once, when the picture is created. */
public class ImageFilter implements Cloneable { public Object clone() { try { return super.clone(); } catch (CloneNotSupportedException e) { throw new InternalError(); } } protected int[] apply(int[] argb, int[] size) { return argb; } }
