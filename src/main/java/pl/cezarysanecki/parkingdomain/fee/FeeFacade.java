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
import java.time.Duration;
import java.time.Instant;

@Slf4j
@RequiredArgsConstructor
public class FeeFacade {

  private static final Duration NOT_USED_RESERVATION_FEE_WINDOW = Duration.ofDays(30);
  private static final int NOT_USED_RESERVATION_FEE_LIMIT = 3;

  private final FeeRepository feeRepository;
  private final PriceList priceList;
  private final DateProvider dateProvider;

  @Transactional
  public Result chargeForNotUsedReservation(
      ClientId clientId,
      ReservationId reservationId,
      SpotUnits spotUnits
  ) {
    FeeType type = FeeType.NOT_USED_RESERVATION;
    if (feeRepository.existsFor(type, reservationId)) {
      log.debug("fee {} for reservation {} was already charged", type, reservationId);
      return Result.Rejection;
    }
    Money price = priceList.priceFor(type);
    Money amount = new Money(price.amount().multiply(BigDecimal.valueOf(spotUnits.value())), price.currency());
    feeRepository.saveNew(new Fee(FeeId.newOne(), clientId, reservationId, type, amount, dateProvider.now()));
    log.debug("charged client {} with {} for not used reservation {}", clientId, amount, reservationId);
    return Result.Success;
  }

  public boolean hasReachedNotUsedReservationFeeLimit(ClientId clientId) {
    Instant now = dateProvider.now();
    return feeRepository.countChargedBetween(
        clientId, FeeType.NOT_USED_RESERVATION, now.minus(NOT_USED_RESERVATION_FEE_WINDOW), now
    ) >= NOT_USED_RESERVATION_FEE_LIMIT;
  }

}
