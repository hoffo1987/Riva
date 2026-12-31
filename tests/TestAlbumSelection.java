package io.github.hoffo1987.riva;

public final class TestAlbumSelection {
    static int checks;
    static void expect(boolean condition) {
        if (!condition) throw new AssertionError("Scelta delle slide " + checks);
        checks++;
    }

    public static void main(String[] args) {
        for (boolean automatic : new boolean[]{false, true}) for (boolean ask : new boolean[]{false, true}) {
            // One file never asks.
            expect(!AlbumSelection.prompt(1, automatic, ask));
            // A carousel, or the stories of a person, ask when the person wants it, or when the list is not certain.
            for (int n = 2; n <= 100; n++) expect(AlbumSelection.prompt(n, automatic, ask) == (ask || !automatic));
        }
        System.out.println("Scelta delle slide: " + checks + " controlli");
    }
}
