package io.github.hoffo1987.riva;

import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** The light on everything that is still loading. There is one: it crosses the window, and each empty cell shows the part that falls on it. */
final class Gleam {
    private static final int TURN = 1400;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix aim = new Matrix();
    private final Shader light;
    private final float wide;
    private final int[] at = new int[2];

    Gleam(Ui u) {
        wide = u.dp(280);
        light = new LinearGradient(0, 0, wide, wide * .36f, new int[]{u.high, Ui.mix(u.high, u.dark ? 0xffffffff : u.surface, u.dark ? .12f : .85f), u.high},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
        paint.setShader(light);
    }
    /** Ready to fill v in this frame. */
    Paint over(View v) {
        v.getLocationInWindow(at);
        float span = v.getRootView().getWidth(), t = SystemClock.uptimeMillis() % TURN / (float) TURN;
        float x = -wide * 1.5f + t * (span + wide * 2);
        if (v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) x = span - wide - x;
        aim.setTranslate(x - at[0], -at[1] * .36f);
        light.setLocalMatrix(aim);
        paint.setShader(light);
        return paint;
    }
}
