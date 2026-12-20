package pl.cezarysanecki.parkingdomain.fee;

import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId;
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId;

import java.time.Instant;

interface FeeRepository {

  void saveNew(Fee fee);

  int countSince(FeeType type, ClientId clientId, Instant since);

  boolean existsFor(FeeType type, ReservationId reservationId);

}
