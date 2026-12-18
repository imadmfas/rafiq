package com.bydassistantng.shell;

import android.view.View;

/** One screen of the shell (home, voice, apps, statistics, settings). */
public interface Page {
    View view();

    /** Called when the page becomes visible. */
    default void onShow() { }

    /** Called when another page replaces it. */
    default void onHide() { }

    /** A new car reading, delivered on the main thread about once a second while the shell is open. */
    default void onCar(CarData.Snapshot s) { }
}
