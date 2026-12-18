package ev.persistence;

import ElectricalVechical.ElectricVehicle;
import ev.billing.BillingAndTariffEngine;
import ev.billing.Invoice;


import java.io.IOException;
import java.math.BigDecimal;

/**
 * ADDITION: glue between billing and the transaction log, intended to be called from
 * {@code ChargingHubController.disconnectVehicle(bayId)}. The record is written BEFORE the receipt is produced,
 * so a receipt is never handed out for a session that was not logged.
 */
public final class ChargingSessionRecorder {
    private final BillingAndTariffEngine engine;
    private final TransactionLogRepository log;

    public ChargingSessionRecorder(BillingAndTariffEngine engine, TransactionLogRepository log) {
        this.engine = engine;
        this.log = log;
    }

    /**
     * Prices and logs a finished session.
     *
     * @return the invoice; use {@code engine.generateReceipt(ev, invoice)} for the text and
     *         {@code StationOperationsEngineer.addRevenue(invoice.total())} for revenue
     * @throws IOException              if the log cannot be written (nothing should be billed then)
     * @throws IllegalArgumentException for negative or null energy
     */
    public Invoice recordSession(ElectricVehicle ev, String bayId, BigDecimal kwh) throws IOException {
        Invoice invoice = engine.calculateInvoice(kwh);
        log.append(TransactionRecord.from(invoice, ev.getPlate(),
                BillingAndTariffEngine.vehicleClassOf(ev), bayId));
        return invoice;
    }
}
