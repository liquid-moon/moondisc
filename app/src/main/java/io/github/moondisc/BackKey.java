// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import android.app.Activity;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** Back on Android 16 and later, where the system no longer sends it as a key. A class of its own, as older systems do not know these names. */
final class BackKey {
    private BackKey() { }
    /** Android 13 and later only. Before Android 16 the system does not call it, and Back comes as a key as before. */
    static void listen(Activity a, final Runnable back) { a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() { public void onBackInvoked() { back.run(); } }); }
}
