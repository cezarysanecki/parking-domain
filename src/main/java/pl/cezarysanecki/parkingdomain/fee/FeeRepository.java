package pl.cezarysanecki.parkingdomain.fee;

import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId;
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId;

import java.time.Instant;

interface FeeRepository {

  void saveNew(Fee fee);

  long countChargedFor(ClientId clientId, FeeType type, Instant from, Instant to);

  boolean existsFor(FeeType type, ReservationId reservationId);

}
