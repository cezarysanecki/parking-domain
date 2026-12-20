package pl.cezarysanecki.parkingdomain.fee;

import pl.cezarysanecki.parkingdomain.fee.api.FeeId;
import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.fee.api.Money;
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId;

import java.time.Instant;
import java.util.UUID;

record Fee(
    FeeId feeId,
    ClientId clientId,
    UUID sourceId,
    FeeType type,
    Money amount,
    Instant chargedAt
) {
}
