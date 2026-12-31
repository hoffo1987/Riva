package io.github.hoffo1987.riva;

import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/** Python copied out of the package: a copy left by a phone that went off must not be trusted. */
public final class TestUnpacked {
    private static int count;
    static void expect(Object wanted, Object got) {
        if (!wanted.equals(got)) throw new AssertionError("case " + count + " <" + got + ">");
        ++count;
    }
    /** Only what Unpacked uses. Everything else stops the test. */
    static SharedPreferences prefs(Map<String, Object> all) {
        ClassLoader loader = TestUnpacked.class.getClassLoader();
        Object editor = Proxy.newProxyInstance(loader, new Class<?>[]{SharedPreferences.Editor.class}, (me, m, a) -> {
            switch (m.getName()) {
                case "clear": all.clear(); return me;
                case "remove": all.remove(a[0]); return me;
                case "putLong": all.put((String) a[0], a[1]); return me;
                case "commit": return true;
                default: throw new AssertionError(m.getName());
            }
        });
        return (SharedPreferences) Proxy.newProxyInstance(loader, new Class<?>[]{SharedPreferences.class}, (me, m, a) -> {
            switch (m.getName()) {
                case "getLong": return all.getOrDefault(a[0], a[1]);
                case "edit": return editor;
                default: throw new AssertionError(m.getName());
            }
        });
    }
    /** What Chaquopy does: a file that is there with its note is not copied again. */
    static void copy(Map<String, Object> notes, File files) throws IOException {
        File zip = new File(files, "bootstrap.imy"), lib = new File(files, "bootstrap-native/x86_64/_ctypes.so");
        for (File f : new File[]{zip, lib}) {
            if (f.exists() && notes.containsKey(f.getName())) continue;
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), new byte[]{1, 2, 3});
            notes.put(f.getName(), "digest");
        }
    }
    static long size(File files) { return new File(files, "bootstrap.imy").length() + new File(files, "bootstrap-native/x86_64/_ctypes.so").length(); }

    public static void main(String[] args) throws IOException {
        File home = Files.createTempDirectory("riva").toFile(), files = new File(home, "chaquopy"), beside = new File(home, "core");
        Files.write(beside.toPath(), new byte[]{9});
        Map<String, Object> ours = new HashMap<>(), notes = new HashMap<>();
        SharedPreferences mine = prefs(ours), theirs = prefs(notes);

        // The first start after an install.
        Unpacked.before(mine, theirs, files, 100);
        copy(notes, files);
        expect(true, ours.isEmpty());
        Unpacked.after(mine, files, 100);
        expect(6L, size(files));

        // The next one trusts the copy: the same files stay, notes included.
        File mark = new File(files, "bootstrap-native/kept");
        Files.write(mark.toPath(), new byte[]{1});
        Unpacked.before(mine, theirs, files, 100);
        expect(true, mark.exists());
        expect(2, notes.size());

        // The process ended before the start was over, and the files are empty with their notes in place.
        Files.write(new File(files, "bootstrap.imy").toPath(), new byte[0]);
        Unpacked.before(mine, theirs, files, 100);
        expect(false, files.exists());
        expect(true, notes.isEmpty());
        copy(notes, files);
        Unpacked.after(mine, files, 100);
        expect(6L, size(files));

        // A copy made by 3.0 or by another file of the same version has no word of ours, or an old one.
        Unpacked.before(mine, theirs, files, 101);
        expect(false, files.exists());
        copy(notes, files);
        Unpacked.after(mine, files, 101);
        ours.clear();
        Unpacked.before(mine, theirs, files, 101);
        expect(false, files.exists());

        // Nothing outside the folder is touched, and a folder that is not there stops nothing.
        expect(true, beside.exists());
        Unpacked.after(mine, files, 101);
        expect(101L, ours.get("whole"));
        beside.delete();
        home.delete();
        System.out.println("OK " + count + " checks on unpacked files");
    }
}
