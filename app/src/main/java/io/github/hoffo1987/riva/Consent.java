package io.github.hoffo1987.riva;

import android.content.Context;
import android.widget.LinearLayout;

/** Said once, before the Instagram sign-in made in Riva's browser is used for a shared story. */
final class Consent {
    private Consent() {}

    /** A story is about to be asked for, there is a sign-in, and nobody has read the note yet. */
    static boolean due(Context c, String link) {
        return "Instagram".equals(Links.origin(link)) && (Links.isStory(link) ||
                link.matches("https?://[^/]+/share/(?:stor(?:y|ies)|highlights?)/.*")) && InstagramAccess.of(c).untold();
    }

    static LinearLayout words(Ui u) {
        LinearLayout box = u.col();
        u.add(box, u.title(R.string.story_note, 22));
        u.gap(box, 8);
        u.add(box, u.text(R.string.story_note_detail, 14.5f, false, u.muted));
        return box;
    }
    static LinearLayout choices(Ui u, Runnable then) {
        LinearLayout box = u.col();
        InstagramAccess access = InstagramAccess.of(u.a);
        u.add(box, u.button(R.string.story_note_yes, true, () -> { access.allow(true); then.run(); }));
        u.gap(box, 8);
        u.add(box, u.button(R.string.story_note_no, false, () -> { access.allow(false); then.run(); }));
        return box;
    }
    /** left is for a note that went away without an answer. */
    static void show(MainActivity a, Runnable then, Runnable left) {
        Sheet[] sheet = new Sheet[1];
        boolean[] answered = new boolean[1];
        sheet[0] = a.sheet(a.getText(R.string.story_note), words(a.ui), choices(a.ui, () -> {
            answered[0] = true;
            sheet[0].close();
            then.run();
        }), () -> { if (!answered[0]) left.run(); });
    }
}
