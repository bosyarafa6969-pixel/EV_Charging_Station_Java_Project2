package ev.persistence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ADDITION: outcome of a load. Loading never throws for missing or corrupt data; instead the caller gets a usable
 * value, where it came from, and human-readable warnings to show on the console.
 *
 * @param <T> loaded type
 */
public final class LoadResult<T> {
    /** Where the value came from. */
    public enum Source { PRIMARY, BACKUP, DEFAULTS }

    private final T value;
    private final List<String> warnings;
    private final Source source;

    LoadResult(T value, List<String> warnings, Source source) {
        this.value = value;
        this.warnings = Collections.unmodifiableList(new ArrayList<>(warnings));
        this.source = source;
    }

    /** @return the loaded (or default) value, never null */
    public T getValue() { return value; }

    /** @return warnings produced while loading; empty if everything was fine */
    public List<String> getWarnings() { return warnings; }

    /** @return where the value came from */
    public Source getSource() { return source; }
}
