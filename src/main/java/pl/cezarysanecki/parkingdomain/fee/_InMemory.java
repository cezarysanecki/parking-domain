package pl.cezarysanecki.parkingdomain.fee;

import pl.cezarysanecki.parkingdomain.fee.api.FeeId;
import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId;
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId;

import java.time.Instant;
import java.util.Map;

import static pl.cezarysanecki.parkingdomain._local.InMemoryEntities.FeeEntity;
import static pl.cezarysanecki.parkingdomain._local.InMemoryRepositories.FEE_DATABASE;

class InMemoryFeeRepository implements FeeRepository {

  private static final Map<FeeId, FeeEntity> DATABASE = FEE_DATABASE;

  @Override
  public void saveNew(Fee fee) {
    DATABASE.put(fee.feeId(), new FeeEntity(
        fee.feeId(),
        fee.clientId(),
        fee.reservationId(),
        fee.type(),
        fee.amount(),
        fee.chargedAt()));
  }

  @Override
  public boolean existsFor(FeeType type, ReservationId reservationId) {
    return DATABASE.values()
        .stream()
        .anyMatch(entity -> entity.type() == type && entity.reservationId().equals(reservationId));
  }

  @Override
  public int countChargedBetween(ClientId clientId, FeeType type, Instant from, Instant to) {
    return Math.toIntExact(DATABASE.values()
        .stream()
        .filter(entity -> entity.clientId().equals(clientId) && entity.type() == type)
        .filter(entity -> !entity.chargedAt().isBefore(from) && !entity.chargedAt().isAfter(to))
        .count());
  }

}
