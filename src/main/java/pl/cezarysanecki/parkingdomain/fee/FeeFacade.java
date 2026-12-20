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
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId;
import pl.cezarysanecki.parkingdomain.shared.SpotUnits;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Slf4j
@RequiredArgsConstructor
public class FeeFacade {

  private final FeeRepository feeRepository;
  private final PriceList priceList;
  private final DateProvider dateProvider;

  @Transactional
  public Result chargeForNotUsedReservation(ClientId clientId, ReservationId reservationId, SpotUnits spotUnits) {
    FeeType type = FeeType.NOT_USED_RESERVATION;
    if (feeRepository.existsFor(type, reservationId)) {
      log.debug("fee {} for reservation {} was already charged", type, reservationId);
      return Result.Rejection;
    }
    Money unitPrice = priceList.priceFor(type);
    Money amount = new Money(unitPrice.amount().multiply(BigDecimal.valueOf(spotUnits.value())), unitPrice.currency());
    feeRepository.saveNew(new Fee(FeeId.newOne(), clientId, reservationId, type, amount, dateProvider.now()));
    log.debug("charged client {} with {} for not used reservation {}", clientId, amount, reservationId);
    return Result.Success;
  }

  @Transactional(readOnly = true)
  public boolean hasTooManyRecentNotUsedReservationFees(ClientId clientId) {
    Instant now = dateProvider.now();
    return feeRepository.countChargedBetween(clientId, FeeType.NOT_USED_RESERVATION, now.minus(30, ChronoUnit.DAYS), now) >= 3;
  }

}
