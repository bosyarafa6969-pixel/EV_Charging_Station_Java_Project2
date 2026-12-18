package ev.persistence;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * ADDITION (package-private): safe-write and safe-load helpers shared by all repositories.
 * Uses only {@link File} operations shown in the lecture (exists, delete, renameTo, mkdirs, length).
 */
final class FileSupport {
    static final Charset UTF8 = StandardCharsets.UTF_8;

    /** Writes the complete new content into the given temporary file. */
    interface FileWriterAction {
        void write(File tmp) throws IOException;
    }

    /** Parses a complete file; throws {@link CorruptFileException} (or any IOException) if invalid. */
    interface FileParser<T> {
        T parse(File f) throws IOException;
    }

    private FileSupport() { }

    static File backupOf(File f) {
        return new File(f.getPath() + ".bak");
    }

    static void ensureParentDir(File f) throws IOException {
        File parent = f.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
            throw new IOException("Cannot create directory: " + parent);
        }
    }

    /**
     * Safe replace: write to {@code name.tmp}, move the current file to {@code name.bak}, then move the temp file
     * into place. A crash at any point leaves either the old file, the .bak, or the new file - never a half-written
     * primary. (File.renameTo does not overwrite on Windows, hence the explicit two-step.)
     */
    static void writeSafely(File target, FileWriterAction action) throws IOException {
        ensureParentDir(target);
        File tmp = new File(target.getPath() + ".tmp");
        File bak = backupOf(target);
        try {
            action.write(tmp);
        } catch (IOException | RuntimeException e) {
            tmp.delete();
            throw e;
        }
        if (target.exists()) {
            if (bak.exists() && !bak.delete()) {
                tmp.delete();
                throw new IOException("Cannot replace old backup: " + bak);
            }
            if (!target.renameTo(bak)) {
                tmp.delete();
                throw new IOException("Cannot move " + target + " to backup " + bak);
            }
        }
        if (!tmp.renameTo(target)) {
            if (bak.exists() && !target.exists()) {
                bak.renameTo(target);          // roll back
            }
            throw new IOException("Cannot move " + tmp + " to " + target);
        }
    }

    /**
     * Load order: primary, then {@code .bak}, then defaults. A corrupt primary is renamed to {@code .corrupt}
     * so the next save cannot overwrite the good backup with it. No file at all = first run = no warnings.
     * Parsers signal corruption with IOException; unexpected RuntimeExceptions from malformed numbers/enums are
     * treated the same way on purpose (corrupt data must never crash start-up).
     */
    static <T> LoadResult<T> loadWithFallback(String label, File primary, FileParser<T> parser, T defaults) {
        List<String> warnings = new ArrayList<>();
        File bak = backupOf(primary);
        boolean primaryExists = primary.exists();
        boolean backupExists = bak.exists();

        if (primaryExists) {
            try {
                return new LoadResult<>(parser.parse(primary), warnings, LoadResult.Source.PRIMARY);
            } catch (IOException | RuntimeException e) {
                warnings.add(label + ": '" + primary.getName() + "' is unreadable (" + e.getMessage() + ")");
                quarantine(primary, warnings);
            }
        } else if (backupExists) {
            warnings.add(label + ": '" + primary.getName() + "' is missing; trying backup");
        }

        if (bak.exists()) {
            try {
                T v = parser.parse(bak);
                warnings.add(label + ": restored from backup '" + bak.getName() + "'");
                return new LoadResult<>(v, warnings, LoadResult.Source.BACKUP);
            } catch (IOException | RuntimeException e) {
                warnings.add(label + ": backup '" + bak.getName() + "' is unreadable (" + e.getMessage() + ")");
            }
        }
        if (primaryExists || backupExists) {
            warnings.add(label + ": using built-in defaults");
        }
        return new LoadResult<>(defaults, warnings, LoadResult.Source.DEFAULTS);
    }

    private static void quarantine(File f, List<String> warnings) {
        File bad = new File(f.getPath() + ".corrupt");
        if (bad.exists()) {
            bad.delete();
        }
        if (f.renameTo(bad)) {
            warnings.add("'" + f.getName() + "' moved to '" + bad.getName() + "'");
        }
    }

    /** Removes a UTF-8 byte-order mark that some Windows editors add to the first line. */
    static String stripBom(String line) {
        return (line != null && !line.isEmpty() && line.charAt(0) == '\uFEFF') ? line.substring(1) : line;
    }
}
