// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.io;
import java.io.*;
/** Disc files are real files in the app's cache, so nothing has to be redirected. */
public final class BDFileSystem { public static String[] nativeList(File f) { return f.list(); } public static boolean nativeFileExists(String p) { return new File(p).exists(); } public static void init(Class c) { } public static void setBooted() { } public static boolean isAbsolutePath(String p) { return p.startsWith("/"); } }
