package ev.persistence;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

/** Append-only text archive of printed session receipts (default {@code data/receipts.txt}). */
public final class ReceiptArchive {
    private final File file;

    public ReceiptArchive(File file) {
        this.file = file;
    }

    public synchronized void append(String receiptText) throws IOException {
        FileSupport.ensureParentDir(file);
        try (PrintWriter out = new PrintWriter(new FileWriter(file, FileSupport.UTF8, true))) {
            out.println(receiptText);
            out.println();
            out.flush();
            if (out.checkError()) {
                throw new IOException("Write failed: " + file);
            }
        }
    }
}
