package com.sentrytx.api.scoring;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.GeoLocation;
import com.sentrytx.api.model.Transaction;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * "Impossible travel": the card was used in New York, then in London twenty minutes later.
 * Nobody physically did both, so at least one of them is probably fraudulent.
 *
 * <p>Compares the incoming transaction with the account's most recent earlier transaction
 * that has a location. Distance is the great-circle (haversine) distance, i.e. the shortest
 * path over the Earth's surface; dividing it by the time gap gives an implied speed. If that
 * speed beats an airliner, the rule trips.
 */
@Component
@Order(3)
public class GeoJumpRule implements ScoringRule {

    static final String NAME = "GEO_JUMP";
    private static final double EARTH_RADIUS_KM = 6371.0088;

    private final ScoringProperties.GeoJump config;

    public GeoJumpRule(ScoringProperties properties) {
        this.config = properties.geoJump();
    }

    @Override
    public RuleResult evaluate(Transaction transaction, List<Transaction> history) {
        if (transaction.location() == null) {
            return RuleResult.pass(NAME, "transaction has no location");
        }

        Optional<Transaction> previous = history.stream()
                .filter(t -> t.location() != null)
                .filter(t -> !t.timestamp().isAfter(transaction.timestamp()))
                .findFirst();   // history is most-recent-first

        if (previous.isEmpty()) {
            return RuleResult.pass(NAME, "no earlier located transaction to compare with");
        }

        Transaction prior = previous.get();
        double distanceKm = haversineKm(prior.location(), transaction.location());
        Duration gap = Duration.between(prior.timestamp(), transaction.timestamp());

        if (distanceKm < config.minDistanceKm()) {
            return RuleResult.pass(NAME,
                    "%.1f km from previous transaction, under the %.0f km minimum"
                            .formatted(distanceKm, config.minDistanceKm()));
        }

        // A zero gap over a real distance is infinitely fast: definitely impossible.
        double hours = gap.toMillis() / 3_600_000.0;
        double speedKmh = hours > 0 ? distanceKm / hours : Double.POSITIVE_INFINITY;

        String measured = "%.0f km in %s from transaction %s (implied %s km/h, limit %.0f)"
                .formatted(distanceKm, humanize(gap), prior.transactionId(),
                        Double.isInfinite(speedKmh) ? "∞" : "%.0f".formatted(speedKmh),
                        config.maxSpeedKmh());
        return speedKmh > config.maxSpeedKmh()
                ? RuleResult.trip(NAME, config.weight(), measured)
                : RuleResult.pass(NAME, measured);
    }

    static double haversineKm(GeoLocation a, GeoLocation b) {
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude() - a.longitude());

        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    private static String humanize(Duration d) {
        long minutes = d.toMinutes();
        return minutes >= 1 ? minutes + " min" : d.toSeconds() + " s";
    }
}
