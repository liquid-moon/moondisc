// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
/* 64-bit division for 32-bit x86, which the system libraries do not export. */
typedef unsigned long long U; typedef long long S; typedef unsigned W;
static U dm(U n, U d, U *r) { U q = 0, m = 0; if (!(d >> 32)) { W dl = (W)d, h = (W)(n >> 32), l = (W)n, qh, ql, x; __asm__("divl %4" : "=a"(qh), "=d"(x) : "a"(h), "d"(0), "rm"(dl)); __asm__("divl %4" : "=a"(ql), "=d"(x) : "a"(l), "d"(x), "rm"(dl)); *r = x; return (U)qh << 32 | ql; } for (int i = 63; i >= 0; i--) { m = m << 1 | (n >> i & 1); if (m >= d) { m -= d; q |= 1ULL << i; } } *r = m; return q; }
#define H __attribute__((visibility("hidden")))
H U __udivdi3(U a, U b) { U r; return dm(a, b, &r); } H U __umoddi3(U a, U b) { U r; dm(a, b, &r); return r; } H S __divdi3(S a, S b) { U r, q = dm(a < 0 ? -(U)a : (U)a, b < 0 ? -(U)b : (U)b, &r); return (a < 0) != (b < 0) ? -(S)q : (S)q; } H S __moddi3(S a, S b) { U r; dm(a < 0 ? -(U)a : (U)a, b < 0 ? -(U)b : (U)b, &r); return a < 0 ? -(S)r : (S)r; }
