// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.lang;
/** The harmless part of java.lang.Runtime, for disc programs. */
public final class Runtime {
    private static final Runtime ONE = new Runtime();
    private Runtime() { }
    public static Runtime getRuntime() { return ONE; }
    public long freeMemory() { return java.lang.Runtime.getRuntime().freeMemory(); }
    public long totalMemory() { return java.lang.Runtime.getRuntime().totalMemory(); }
    public long maxMemory() { return java.lang.Runtime.getRuntime().maxMemory(); }
    public int availableProcessors() { return java.lang.Runtime.getRuntime().availableProcessors(); }
    public void gc() { java.lang.Runtime.getRuntime().gc(); }
    public void runFinalization() { }
    public void traceInstructions(boolean on) { }
    public void traceMethodCalls(boolean on) { }
}
