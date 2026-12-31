package io.github.hoffo1987.riva;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import java.util.List;

/** One of the three places behind the dock. Built once per theme, kept while others are shown. */
abstract class Screen {
    final MainActivity a;
    final Ui u;
    View view;

    Screen(MainActivity a) {
        this.a = a;
        u = a.ui;
    }
    abstract View build();
    /** Pixels taken by the system bars, and by the dock at the bottom or on the left. */
    void insets(Rect safe) {}
    /** a.items has changed. */
    void library() {}
    void downloads(List<Download> all) {}
    void shown() {}
    void hidden() {}
    /** The tab was tapped while already here. */
    void top() {}
    /** Scroll position, query and similar, kept over a theme change or a killed process. */
    void save(Bundle to) {}
    void restore(Bundle from) {}
}
