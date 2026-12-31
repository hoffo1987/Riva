package io.github.hoffo1987.riva;

import java.util.Calendar;

/**
 * The light of the bay at a minute of the day. Five hours are painted, the others are mixed from their neighbors.
 * A dark theme never gets a bright sky, a light one never gets a black one.
 */
final class BayLight {
    static final int DAWN = 0, DAY = 1, SUNSET = 2, DUSK = 3, NIGHT = 4;
    /** Hour and painting: the light stands still between two equal neighbors and changes between different ones. */
    private static final float[] BRIGHT = {0, SUNSET, 4.6f, SUNSET, 6, DAWN, 7.8f, DAWN, 10, DAY, 15.8f, DAY, 18.2f, SUNSET, 24, SUNSET};
    private static final float[] DIM = {0, NIGHT, 15.6f, NIGHT, 17.3f, DUSK, 20.4f, DUSK, 22.2f, NIGHT, 24, NIGHT};

    private static final int[][] INKS = {
            // sky from the top to the horizon; sun, its rim, its glow; haze of the far hills;
            // sea at the horizon, in the middle, deep, over the sand; glitter; cloud lit, body, shade; rim light; veil over the village
            {0xffbccbfb, 0xffcdc9f6, 0xfff0c6df, 0xffffcdb9, 0xffffe6b8, 0xfffffdf0, 0xffffd98c, 0xffffd79a, 0xffd9b4d6,
                    0xffffd9c0, 0xff9db3df, 0xff4a7fb8, 0xff8fd9d6, 0xfffff0c4, 0xfffff3d9, 0xfff7c9d0, 0xffb9aee0, 0xffffe3a6, 0xfff0a7a8},
            {0xff8ec5fb, 0xff9fd2fd, 0xffb9e1fd, 0xffd6eefb, 0xfff4f8ee, 0xfffffef2, 0xfffff0a8, 0xfffff6cf, 0xffb7d3ee,
                    0xffc4e9f3, 0xff4fb4d9, 0xff1677b4, 0xff63dccb, 0xffffffff, 0xffffffff, 0xffeaf3fd, 0xffb4cdee, 0xfffff6d8, 0xffffffff},
            {0xffa9b0f3, 0xffcbaeea, 0xfff5a6bb, 0xffff9d78, 0xffffcb7a, 0xfffff4cf, 0xffffa850, 0xffffa75e, 0xffd58fb0,
                    0xffffbd86, 0xffc887b4, 0xff4f5ea6, 0xff7fb7c4, 0xffffe2a0, 0xffffd9a0, 0xfff39a9a, 0xff9f86cf, 0xffffc878, 0xffe9767c},
            {0xff141a40, 0xff29306c, 0xff5b4487, 0xffa95a86, 0xfff59a74, 0xfffff3d6, 0xffffd9a0, 0xffffbf96, 0xff7d5588,
                    0xffd98586, 0xff6a5596, 0xff26316f, 0xff2f5f86, 0xffffd9ae, 0xfff0a090, 0xff7d5a94, 0xff3d3a75, 0xffffa982, 0xff3a2f6b},
            {0xff070b22, 0xff0d1538, 0xff17235a, 0xff2a3675, 0xff4d5795, 0xfffffbea, 0xffe9e2f4, 0xffb9c6ff, 0xff39437c,
                    0xff5661a2, 0xff2b3a7c, 0xff131f55, 0xff1f4470, 0xfff4f0ff, 0xff8d99d4, 0xff3a467f, 0xff212a5c, 0xffb4c2ff, 0xff1a2358}
    };
    private static final float[][] AIR = {
            // sun across and down the sky, radius, stars, mist, how much the veil covers the village;
            // the light in the air around it: far, near, how much wider than high, how far it goes, along the horizon
            {.690f, .60f, 1.00f, 0, 1.0f, .20f, .62f, .55f, 1.9f, 2.1f, .60f}, {.745f, .10f, .62f, 0, .16f, .02f, .55f, .55f, 1.25f, 1.7f, .25f}, {.700f, .60f, 1.12f, 0, .5f, .26f, .62f, .50f, 1.9f, 2.1f, .50f},
            {.715f, .27f, .84f, .6f, .55f, .54f, .36f, .34f, 1.3f, 1.9f, .34f}, {.730f, .13f, .78f, 1, .3f, .66f, .34f, .30f, 1.15f, 1.7f, .16f}
    };
    final boolean night;
    /** 0 at dusk, 1 at night. Only the dark theme uses it. */
    final float depth;
    final int[] sky = new int[5];
    final int sun, rim, glow, haze, far, mid, deep, shoal, spark, lit, body, shade, edge, veil;
    final float x, y, radius, stars, mist, cover, around, near, wide, reach, belt;
    /** Age of tonight's moon, 0 new, .5 full. Never so new that it cannot be seen. */
    final float moon;
    private final String name;

    static BayLight now(boolean dark) {
        Calendar c = Calendar.getInstance();
        return new BayLight(dark, c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f, c.getTimeInMillis());
    }

    BayLight(boolean dark, float hour, long day) {
        night = dark;
        float[] table = dark ? DIM : BRIGHT;
        int i = 0;
        while (i < table.length - 4 && hour >= table[i + 2]) i += 2;
        float t = BayInk.ease(table[i], table[i + 2], hour);
        // A few minutes make no difference to the eye but would paint everything again.
        t = Math.round(t * 24) / 24f;
        int one = (int) table[i + 1], two = (int) table[i + 3];
        int[] a = INKS[one], b = INKS[two];
        for (int n = 0; n < sky.length; n++) sky[n] = Ui.mix(a[n], b[n], t);
        sun = Ui.mix(a[5], b[5], t); rim = Ui.mix(a[6], b[6], t); glow = Ui.mix(a[7], b[7], t); haze = Ui.mix(a[8], b[8], t);
        far = Ui.mix(a[9], b[9], t); mid = Ui.mix(a[10], b[10], t); deep = Ui.mix(a[11], b[11], t); shoal = Ui.mix(a[12], b[12], t);
        spark = Ui.mix(a[13], b[13], t); lit = Ui.mix(a[14], b[14], t); body = Ui.mix(a[15], b[15], t); shade = Ui.mix(a[16], b[16], t);
        edge = Ui.mix(a[17], b[17], t); veil = Ui.mix(a[18], b[18], t);
        float[] m = AIR[one], n = AIR[two];
        x = BayInk.mix(m[0], n[0], t); y = BayInk.mix(m[1], n[1], t); radius = BayInk.mix(m[2], n[2], t);
        stars = BayInk.mix(m[3], n[3], t); mist = BayInk.mix(m[4], n[4], t); cover = BayInk.mix(m[5], n[5], t);
        around = BayInk.mix(m[6], n[6], t); near = BayInk.mix(m[7], n[7], t); wide = BayInk.mix(m[8], n[8], t); reach = BayInk.mix(m[9], n[9], t); belt = BayInk.mix(m[10], n[10], t);
        depth = dark ? BayInk.mix(one - DUSK, two - DUSK, t) : 0;
        // Days since the new moon of 6 January 2000, 18:14 UTC.
        double age = (day / 86400000d - 10962.76) / 29.530588;
        age -= Math.floor(age);
        moon = Math.round(24 * Math.max(.16, Math.min(.84, age))) / 24f;
        name = one + " " + two + " " + Math.round(t * 24) + (dark ? " " + moon : "");
    }

    /** Two lights with the same name paint the same picture. */
    @Override public String toString() { return name; }
}
