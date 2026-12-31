package io.github.hoffo1987.riva;

import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;

/** The viewer is the sea at night in both themes: the picture is the only thing that shines. The grounds are the same for
 * every palette, what is chosen or played takes the night side of the one the person has. */
final class StageTone {
    static final int BACKDROP = 0xff060a14;
    final int panel = 0xff141c2e, raised = 0xff23304a, ink = 0xfff4f6fb, muted = 0xffbac3d4;
    /** line is an edge, track what has not been played yet, bin the one tool that takes something away. */
    final int tint, onTint, accent, onAccent, sail, bin, line, track;
    private final Ui u;

    StageTone(Ui u) {
        this.u = u;
        Ui.Tones night = Ui.neutrals(u.a, u.palette, true);
        tint = night.tint;
        onTint = night.onTint;
        accent = night.accent;
        onAccent = night.onAccent;
        sail = night.sail;
        bin = night.error;
        line = Ui.mix(panel, ink, .2f);
        track = Ui.mix(panel, ink, .36f);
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
        TextView t = u.text(label, 16, true, primary ? onAccent : ink);
        t.setBackground(u.shape(primary ? accent : raised, 28));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(u.dp(56));
        u.pad(t, 24, 14, 24, 14);
        press(t, 28, click);
        return t;
    }
}
