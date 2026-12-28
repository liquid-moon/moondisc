// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class RenderingHints extends java.util.HashMap<Object, Object> { public static class Key { } public static final Key KEY_ANTIALIASING = new Key(), KEY_RENDERING = new Key(), KEY_INTERPOLATION = new Key(), KEY_TEXT_ANTIALIASING = new Key(), KEY_ALPHA_INTERPOLATION = new Key(), KEY_COLOR_RENDERING = new Key(); public static final Object VALUE_ANTIALIAS_ON = new Object(), VALUE_ANTIALIAS_OFF = new Object(), VALUE_RENDER_SPEED = new Object(), VALUE_RENDER_QUALITY = new Object(); public RenderingHints(java.util.Map<?, ?> m) { if (m != null) putAll(m); } public RenderingHints(Key k, Object v) { put(k, v); } }
