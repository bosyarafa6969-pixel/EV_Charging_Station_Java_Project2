package ev.persistence;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;

import ev.billing.TariffMode;

/**
 * Binary persistence of {@link StationSnapshot} with DataOutputStream/DataInputStream (default
 * {@code data/station-state.dat}). Fields are written and read in exactly the same order and format
 * (lecture CAUTION: order and format). Layout: MAGIC int, VERSION int, UTF operatorId, double gridCapacityKw,
 * UTF tariff name, UTF breaker state, UTF revenue (plain decimal string, never a double), UTF ISO date, END int.
 */
public final class StationStateRepository {
    private static final int MAGIC = 0x45564853;     // "EVHS"
    private static final int VERSION = 1;
    private static final int END_MARKER = 0x454E4421; // "END!"
    private final File file;
    private final StationSnapshot defaults;

    /**
     * @param file     state file location
     * @param defaults snapshot returned when no valid file exists (supplied by the caller; the UML does not define
     *                 the initial operator, capacity or breaker state)
     */
    public StationStateRepository(File file, StationSnapshot defaults) {
        this.file = file;
        this.defaults = defaults;
    }

    /** Loads the snapshot; falls back to {@code .bak}, then the supplied defaults. Never throws for bad data. */
    public LoadResult<StationSnapshot> load() {
        return FileSupport.loadWithFallback("station-state", file, this::parse, defaults);
    }

    /** Saves the snapshot safely (temp file + backup). */
    public void save(StationSnapshot s) throws IOException {
        FileSupport.writeSafely(file, tmp -> {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeUTF(s.operatorId());
                out.writeDouble(s.gridCapacityKw());
                out.writeUTF(s.activeTariff().name());
                out.writeUTF(s.mainBreakerState());
                out.writeUTF(s.totalDailyRevenue().toPlainString());
                out.writeUTF(s.businessDate().toString());
                out.writeInt(END_MARKER);
                out.flush();
            }
        });
    }

    private StationSnapshot parse(File f) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            if (in.readInt() != MAGIC) {
                throw new CorruptFileException("not a station-state file");
            }
            int version = in.readInt();
            if (version != VERSION) {
                throw new CorruptFileException("unsupported version " + version);
            }
            String operatorId = in.readUTF();
            double capacity = in.readDouble();
            TariffMode tariff = TariffMode.valueOf(in.readUTF());
            String breaker = in.readUTF();
            BigDecimal revenue = new BigDecimal(in.readUTF());
            LocalDate date = LocalDate.parse(in.readUTF());
            if (in.readInt() != END_MARKER) {
                throw new CorruptFileException("missing end marker");
            }
            if (in.read() != -1) {
                throw new CorruptFileException("unexpected trailing data");
            }
            return new StationSnapshot(operatorId, capacity, tariff, breaker, revenue, date);
        } catch (EOFException e) {
            throw new CorruptFileException("file is truncated");
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            throw new CorruptFileException("invalid value: " + e.getMessage());
        }
    }
}
