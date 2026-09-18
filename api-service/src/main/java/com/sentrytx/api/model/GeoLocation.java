package com.sentrytx.api.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Where a transaction was initiated. Optional on the wire, but required as a pair:
 * the Phase 2 geo-jump rule needs both coordinates or neither.
 */
public record GeoLocation(

        @NotNull(message = "latitude is required when location is provided")
        @DecimalMin(value = "-90.0", message = "latitude must be between -90 and 90")
        @DecimalMax(value = "90.0", message = "latitude must be between -90 and 90")
        Double latitude,

        @NotNull(message = "longitude is required when location is provided")
        @DecimalMin(value = "-180.0", message = "longitude must be between -180 and 180")
        @DecimalMax(value = "180.0", message = "longitude must be between -180 and 180")
        Double longitude
) {
}
