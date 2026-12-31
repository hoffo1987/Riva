package io.github.hoffo1987.riva;

/** When the person is asked which slides to keep. */
final class AlbumSelection {
    private AlbumSelection() {}

    static boolean prompt(int count, boolean automatic, boolean ask) {
        return count > 1 && (ask || !automatic);
    }
}
