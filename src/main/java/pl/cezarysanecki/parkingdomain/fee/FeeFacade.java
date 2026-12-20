package pl.cezarysanecki.parkingdomain.fee;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import pl.cezarysanecki.parkingdomain.commons.Result;
import pl.cezarysanecki.parkingdomain.commons.date.DateProvider;
import pl.cezarysanecki.parkingdomain.fee.api.FeeId;
import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.fee.api.Money;
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId;
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId;
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId;

import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class FeeFacade {

  private final FeeRepository feeRepository;
  private final PriceList priceList;
  private final DateProvider dateProvider;

  @Transactional
  public Result chargeForNotUsedReservation(ClientId clientId, ReservationId reservationId) {
    return charge(clientId, reservationId.value(), FeeType.NOT_USED_RESERVATION);
  }

  @Transactional
  public Result chargeForExceededParkingTime(ClientId clientId, OccupationId occupationId) {
    return charge(clientId, occupationId.value(), FeeType.EXCEEDED_PARKING_TIME);
  }

  private Result charge(ClientId clientId, UUID sourceId, FeeType type) {
    if (feeRepository.existsFor(type, sourceId)) {
      log.debug("fee {} for {} was already charged", type, sourceId);
      return Result.Rejection;
    }
    Money price = priceList.priceFor(type);
    feeRepository.saveNew(new Fee(FeeId.newOne(), clientId, sourceId, type, price, dateProvider.now()));
    log.debug("charged client {} with {} for {} {}", clientId, price, type, sourceId);
    return Result.Success;
  }

}
