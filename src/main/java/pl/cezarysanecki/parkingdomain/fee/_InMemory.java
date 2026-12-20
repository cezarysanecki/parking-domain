package pl.cezarysanecki.parkingdomain.fee;

import pl.cezarysanecki.parkingdomain.fee.api.FeeId;
import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId;

import java.util.Map;

import static pl.cezarysanecki.parkingdomain._local.InMemoryEntities.FeeEntity;
import static pl.cezarysanecki.parkingdomain._local.InMemoryRepositories.FEE_DATABASE;

class InMemoryFeeRepository implements FeeRepository {

  private static final Map<FeeId, FeeEntity> DATABASE = FEE_DATABASE;

  @Override
  public boolean saveNew(Fee fee) {
    synchronized (DATABASE) {
      if (fee.occupationId() != null && DATABASE.values().stream()
          .anyMatch(entity -> entity.type() == fee.type() && fee.occupationId().equals(entity.occupationId()))) {
        return false;
      }
      DATABASE.put(fee.feeId(), new FeeEntity(
          fee.feeId(),
          fee.clientId(),
          fee.reservationId(),
          fee.occupationId(),
          fee.type(),
          fee.amount(),
          fee.chargedAt()));
      return true;
    }
  }

  @Override
  public boolean existsFor(FeeType type, ReservationId reservationId) {
    return DATABASE.values()
        .stream()
        .anyMatch(entity -> entity.type() == type && reservationId.equals(entity.reservationId()));
  }

}
