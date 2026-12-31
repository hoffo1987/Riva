package io.github.hoffo1987.riva;

public final class TestFolders {
    private static int count;
    static void expect(String author, String folder) {
        String got = Folders.name(author);
        if (!folder.equals(got)) throw new AssertionError("case " + count + " <" + got + ">");
        ++count;
    }
    public static void main(String[] args) {
        expect(null, "");
        expect("", "");
        expect("  ", "");
        expect("luna.mare", "luna.mare/");
        expect("@luna_mare", "luna_mare/");
        expect("Caffè del Porto", "Caffè del Porto/");
        expect("海の写真", "海の写真/");
        // Nothing may leave the folder of Riva, hide a folder or break a memory card.
        expect("..", "");
        expect("../../DCIM", "DCIM/");
        expect("a/b\\c:d*e?f\"g<h>i|j", "a b c d e f g h i j/");
        expect(".hidden", "hidden/");
        expect("name. . ", "name/");
        expect("a\u0000b\nc", "abc/");
        expect("ab\u202egnp.exe", "abgnp.exe/");
        String sun = "\ud83c\udf1e", many = "";
        for (int i = 0; i < 100; i++) many += sun;
        expect(many, many.substring(0, 120) + "/");
        System.out.println("OK " + count + " folder checks");
    }
}
