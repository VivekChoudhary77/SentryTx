package com.sentrytx.api.support;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.GeoLocation;
import com.sentrytx.api.model.Transaction;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Test data builders. Scoring properties mirror application.yml so unit tests score the
 * same way the running app does.
 */
public final class Fixtures {

    public static final Instant T0 = Instant.parse("2026-12-01T12:00:00Z");
    public static final GeoLocation NEW_YORK = new GeoLocation(40.7128, -74.0060);
    public static final GeoLocation BOSTON = new GeoLocation(42.3601, -71.0589);
    public static final GeoLocation LONDON = new GeoLocation(51.5074, -0.1278);
    /** About 2 km from NEW_YORK: same city, different shop. */
    public static final GeoLocation MIDTOWN = new GeoLocation(40.7306, -73.9866);

    private Fixtures() {
    }

    public static ScoringProperties defaultProperties() {
        return new ScoringProperties(
                50,
                50,
                new ScoringProperties.AmountOutlier(3.0, 5, new BigDecimal("5000"), 50),
                new ScoringProperties.Velocity(Duration.ofMinutes(1), 5, 50),
                new ScoringProperties.GeoJump(900, 50, 60));
    }

    public static TxBuilder tx() {
        return new TxBuilder();
    }

    public static final class TxBuilder {
        private String id = "txn";
        private String account = "acc-1";
        private BigDecimal amount = new BigDecimal("50.00");
        private String currency = "USD";
        private Instant timestamp = T0;
        private GeoLocation location;

        public TxBuilder id(String id) {
            this.id = id;
            return this;
        }

        public TxBuilder account(String account) {
            this.account = account;
            return this;
        }

        public TxBuilder amount(String amount) {
            this.amount = new BigDecimal(amount);
            return this;
        }

        public TxBuilder currency(String currency) {
            this.currency = currency;
            return this;
        }

        public TxBuilder at(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public TxBuilder at(Duration offsetFromT0) {
            return at(T0.plus(offsetFromT0));
        }

        public TxBuilder location(GeoLocation location) {
            this.location = location;
            return this;
        }

        public Transaction build() {
            return new Transaction(id, account, amount, currency, "m-1", timestamp, location);
        }
    }
}
