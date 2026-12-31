package io.github.hoffo1987.riva;

import java.util.function.IntUnaryOperator;

/** Every pair of colors that meets on a screen: 4.5 for words, 3 for marks and edges. With "all" it prints the table. */
public final class TestTones {
    private static final String[] NAMES = {"Iris", "Laguna", "Corallo", "Baia"};
    private static int count;
    private static double lowest = 99;
    private static boolean all;
    private static StringBuilder row;

    private static void pair(String what, int text, int ground, double least) {
        double c = Ui.Tones.contrast(text, ground);
        row.append(' ').append(what).append(' ').append(String.format(java.util.Locale.ROOT, "%.2f", c));
        if (c < least) throw new AssertionError(row + " is under " + least);
        lowest = Math.min(lowest, c - least);
        ++count;
    }
    private static void check(String name, Ui.Tones t) {
        row = new StringBuilder(name).append(':');
        pair("ink/bg", t.ink, t.bg, 4.5);
        pair("ink/high", t.ink, t.high, 4.5);
        pair("ink/tint", t.ink, t.tint, 4.5);
        pair("muted/bg", t.muted, t.bg, 4.5);
        pair("muted/low", t.muted, t.low, 4.5);
        pair("muted/surface", t.muted, t.surface, 4.5);
        pair("muted/high", t.muted, t.high, 4.5);
        pair("muted/tint", t.muted, t.tint, 4.5);
        pair("accent/bg", t.accent, t.bg, 4.5);
        pair("accent/surface", t.accent, t.surface, 4.5);
        pair("accent/tint", t.accent, t.tint, 4.5);
        // Marks only: as a word it would need 4.5, and Corallo has 4.34 by day.
        pair("accent/high", t.accent, t.high, 3);
        pair("onAccent/accent", t.onAccent, t.accent, 4.5);
        pair("onTint/tint", t.onTint, t.tint, 4.5);
        pair("outline/surface", t.outline, t.surface, 3);
        pair("outline/high", t.outline, t.high, 3);
        pair("error/bg", t.error, t.bg, 4.5);
        pair("error/surface", t.error, t.surface, 4.5);
        pair("error/high", t.error, t.high, 4.5);
        pair("error/tint", t.error, t.tint, 4.5);
        pair("error/errorTint", t.error, t.errorTint, 4.5);
        pair("sun/bg", t.sun, t.bg, 4.5);
        pair("sun/surface", t.sun, t.surface, 4.5);
        pair("onSail/sail", t.onSail, t.sail, 4.5);
        pair("onSunTint/sunTint", t.onSunTint, t.sunTint, 4.5);
        if (all) System.out.println(row);
    }

    // A wallpaper gives a hue and a strength. The tones of Android are steps of CIE lightness, and so are these.

    private static final int[] LIGHTNESS = {95, 90, 80, 70, 60, 49, 40, 30, 20, 10};
    private static IntUnaryOperator scale(double hue, double chroma) {
        return step -> {
            double l = LIGHTNESS[step < 100 ? 0 : step / 100], c = chroma;
            // A strong color does not exist at every lightness: give up strength, never lightness.
            while (true) {
                double fy = (l + 16) / 116, fx = fy + c * Math.cos(Math.toRadians(hue)) / 500, fz = fy - c * Math.sin(Math.toRadians(hue)) / 200;
                double x = .95047 * turn(fx), y = turn(fy), z = 1.08883 * turn(fz);
                double r = 3.2404542 * x - 1.5371385 * y - .4985314 * z, g = -.969266 * x + 1.8760108 * y + .041556 * z, b = .0556434 * x - .2040259 * y + 1.0572252 * z;
                if (Math.min(r, Math.min(g, b)) > -.0005 && Math.max(r, Math.max(g, b)) < 1.0005 || c <= 0) return 0xff000000 | part(r) << 16 | part(g) << 8 | part(b);
                c -= 1;
            }
        };
    }
    private static double turn(double f) { return f > 6 / 29.0 ? f * f * f : 3 * 36 / 841.0 * (f - 4 / 29.0); }
    private static int part(double v) {
        v = Math.max(0, Math.min(1, v));
        return (int) Math.round(255 * (v <= .0031308 ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - .055));
    }

    public static void main(String[] args) {
        all = args.length > 0;
        for (int i = 0; i < NAMES.length; i++) for (int night = 0; night < 2; night++) check(NAMES[i] + (night == 1 ? " dark" : " light"), Ui.Tones.of(i, night == 1));
        // An index that this version does not know is Baia, like no choice at all.
        if (Ui.Tones.of(9, false).accent != 0xff254683 || Ui.Tones.of(-1, true).accent != 0xffb1c8f6) throw new AssertionError("fallback");
        for (int hue = 0; hue < 360; hue += 30) for (int strength = 0; strength < 3; strength++) for (int night = 0; night < 2; night++) {
            boolean dark = night == 1;
            boolean told = all;
            all = told && hue == 60 * strength + 30;
            check("phone " + new String[]{"grey", "pale", "saturated"}[strength] + " hue " + hue + (dark ? " dark" : " light"),
                    Ui.Tones.phone(scale(hue, 2 * strength), scale(hue, 4 * strength), scale(hue, new int[]{0, 16, 90}[strength]), dark));
            all = told;
        }
        // A phone whose quiet scale is far too pale: the words move until they can be read.
        check("odd light", Ui.Tones.phone(scale(0, 0), s -> scale(0, 0).applyAsInt(Math.max(50, s - 300)), scale(0, 0), false));
        check("odd dark", Ui.Tones.phone(scale(0, 0), s -> scale(0, 0).applyAsInt(Math.min(900, s + 200)), scale(0, 0), true));
        System.out.println(String.format(java.util.Locale.ROOT, "OK %d pairs of colors, the closest is %.2f over its limit", count, lowest));
    }
}
