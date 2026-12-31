package io.github.hoffo1987.riva;

import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;

/** The viewer sits on black in both themes, so it always wears the night side of the chosen palette. */
final class StageTone {
    static final int BACKDROP = 0xff06070c;
    final int panel, raised, tint, accent, line;
    final int ink = 0xfff7f7fd, muted = 0xffbcc0d3, onAccent = 0xff161a33;
    private final Ui u;

    StageTone(Ui u) {
        this.u = u;
        accent = u.palette == Ui.DYNAMIC && Build.VERSION.SDK_INT >= 31
                ? u.a.getColor(android.R.color.system_accent1_200) : Ui.NIGHT[Math.min(u.palette, Ui.NIGHT.length - 1)];
        panel = Ui.mix(0xff161927, accent, .05f);
        raised = Ui.mix(0xff272b40, accent, .08f);
        tint = Ui.mix(panel, accent, .24f);
        line = Ui.mix(panel, ink, .2f);
    }

    /** Touch, hover and focus. The controls of Ui are drawn for the page behind and vanish on black. */
    Drawable hit(float radius, boolean ripple) {
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(u.dp(radius));
        ring.setStroke(u.dp(3), ink);
        StateListDrawable focus = new StateListDrawable();
        focus.addState(new int[]{android.R.attr.state_focused}, ring);
        focus.addState(new int[0], new ColorDrawable(0));
        if (!ripple) return focus;
        return new LayerDrawable(new Drawable[]{
                new RippleDrawable(ColorStateList.valueOf(0x30ffffff), null, u.shape(0xffffffff, radius)), focus});
    }
    void press(View v, float radius, Runnable click) {
        v.setForeground(hit(radius, true));
        v.setDefaultFocusHighlightEnabled(false);
        v.setFocusable(true);
        v.setAccessibilityDelegate(Ui.BUTTON);
        v.setOnClickListener(x -> {
            u.buzz(x, HapticFeedbackConstants.VIRTUAL_KEY);
            click.run();
        });
    }
    TextView button(CharSequence label, boolean primary, Runnable click) {
        TextView t = u.text(label, 15.5f, true, primary ? onAccent : ink);
        t.setBackground(u.shape(primary ? accent : raised, 26));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(u.dp(52));
        u.pad(t, 22, 12, 22, 12);
        press(t, 26, click);
        return t;
    }
}
