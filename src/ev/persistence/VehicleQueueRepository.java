package ev.persistence;



import ElectricalVechical.ElectricVehicle;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Object-stream persistence of the waiting queue (default {@code data/waiting-queue.ser}).
 * Requires {@code ElectricVehicle} (and any field types) to implement {@link java.io.Serializable}.
 * Deserialisation is restricted to an allow-list of packages so a tampered file cannot instantiate arbitrary classes.
 */
public final class VehicleQueueRepository {
    private static final int MAGIC = 0x45565155;   // "EVQU"
    private static final int VERSION = 1;
    private final File file;
    private final ObjectInputFilter filter;

    /** Uses the allow-list {@code ev.**} (ASSUMPTION: all model classes live under package {@code ev}). */
    public VehicleQueueRepository(File file) {
        this(file, "ev.**");
    }

    /** @param allowedPattern ObjectInputFilter pattern for the project's model packages, e.g. {@code "com.team.**"} */
    public VehicleQueueRepository(File file, String allowedPattern) {
        this.file = file;
        this.filter = ObjectInputFilter.Config.createFilter(
                "maxdepth=10;maxrefs=100000;maxarray=100000;" + allowedPattern
                        + ";java.util.*;java.lang.*;java.math.*;java.time.*;!*");
    }

    /** Saves the queue in order (front first) safely. */
    public void save(Collection<? extends ElectricVehicle> waiting) throws IOException {
        List<ElectricVehicle> copy = new ArrayList<>(waiting);
        if (copy.contains(null)) {
            throw new IllegalArgumentException("queue contains null");
        }
        FileSupport.writeSafely(file, tmp -> {
            try (ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeObject(copy);
                out.flush();
            }
        });
    }

    /** Loads the queue; falls back to {@code .bak}, then an empty list. Never throws for bad data. */
    public LoadResult<List<ElectricVehicle>> load() {
        return FileSupport.loadWithFallback("waiting-queue", file, this::parse, new ArrayList<ElectricVehicle>());
    }

    private List<ElectricVehicle> parse(File f) throws IOException {
        try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            in.setObjectInputFilter(filter);
            if (in.readInt() != MAGIC) {
                throw new CorruptFileException("not a waiting-queue file");
            }
            if (in.readInt() != VERSION) {
                throw new CorruptFileException("unsupported version");
            }
            Object o = in.readObject();
            if (!(o instanceof List<?> raw)) {
                throw new CorruptFileException("unexpected content");
            }
            List<ElectricVehicle> result = new ArrayList<>();
            for (Object e : raw) {
                if (!(e instanceof ElectricVehicle ev)) {
                    throw new CorruptFileException("queue contains a non-vehicle object");
                }
                result.add(ev);
            }
            return result;
        } catch (ClassNotFoundException | ClassCastException e) {
            throw new CorruptFileException("cannot restore objects: " + e.getMessage());
        }
    }
}
