package ev.persistence;

import java.io.IOException;

/** ADDITION: a file exists and is readable but its content is invalid (bad header, truncated, inconsistent). */
public class CorruptFileException extends IOException {
    private static final long serialVersionUID = 1L;

    public CorruptFileException(String message) {
        super(message);
    }
}
