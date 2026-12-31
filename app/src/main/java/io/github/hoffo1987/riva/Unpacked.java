package io.github.hoffo1987.riva;

import android.content.SharedPreferences;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/**
 * Chaquopy copies Python out of the package once, and notes it without waiting for the storage. A phone that goes off a moment
 * later keeps the note and empty files, and from then on Python ends the process at every start. Here a copy counts only after a
 * start that went well, with its files on the storage. Any other copy is made again.
 */
final class Unpacked {
    private static final String WHOLE = "whole";

    private Unpacked() {}

    /** Before Python starts. notes are those of Chaquopy, files what it copied, installed tells one install from another. */
    static void before(SharedPreferences ours, SharedPreferences notes, File files, long installed) {
        if (ours.getLong(WHOLE, -1) == installed) {
            // Back only after the start: if the process ends in the middle, the next one does not trust the copy.
            ours.edit().remove(WHOLE).commit();
            return;
        }
        // The notes go first. Without them Chaquopy writes again even a file that could not be deleted.
        notes.edit().clear().commit();
        delete(files);
    }

    /** After Python has started and read its modules. */
    static void after(SharedPreferences ours, File files, long installed) {
        settle(files);
        ours.edit().putLong(WHOLE, installed).commit();
    }

    private static void delete(File file) {
        File[] inside = file.listFiles();
        if (inside != null) for (File f : inside) delete(f);
        file.delete();
    }

    private static void settle(File file) {
        File[] inside = file.listFiles();
        if (inside != null) for (File f : inside) settle(f);
        else try (FileInputStream in = new FileInputStream(file)) { in.getFD().sync(); }
        catch (IOException unsupported) { /* The phone writes it in its own time. */ }
    }
}
