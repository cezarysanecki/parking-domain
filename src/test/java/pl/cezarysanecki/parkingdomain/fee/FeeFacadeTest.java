package pl.cezarysanecki.parkingdomain.fee;

import org.junit.jupiter.api.Test;
import pl.cezarysanecki.parkingdomain.commons.Result;
import pl.cezarysanecki.parkingdomain.commons.date.DateProvider;
import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.fee.api.Money;
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId;
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeeFacadeTest {

  private final FeeRepository feeRepository = mock(FeeRepository.class);
  private final PriceList priceList = new PriceList(new EnumMap<FeeType, Money>(Map.of(
      FeeType.NOT_USED_RESERVATION, Money.of("50.00", "USD"),
      FeeType.EXCEEDED_PARKING_TIME, Money.of("75.00", "USD"))));
  private final DateProvider dateProvider = () -> Instant.parse("2026-12-20T10:00:00Z");
  private final FeeFacade facade = new FeeFacade(feeRepository, priceList, dateProvider);

  @Test
  void chargesForExceededParkingTimeUsingConfiguredPrice() {
    ClientId clientId = new ClientId(UUID.randomUUID());
    OccupationId occupationId = new OccupationId(UUID.randomUUID());
    when(feeRepository.existsFor(FeeType.EXCEEDED_PARKING_TIME, occupationId)).thenReturn(false);

    Result result = facade.chargeForExceededParkingTime(clientId, occupationId);

    assertThat(result).isEqualTo(Result.Success);
    verify(feeRepository).saveNew(org.mockito.ArgumentMatchers.argThat(fee ->
        fee.clientId().equals(clientId)
            && fee.occupationId().equals(occupationId)
            && fee.reservationId() == null
            && fee.type() == FeeType.EXCEEDED_PARKING_TIME
            && fee.amount().equals(Money.of("75.00", "USD"))));
  }

  @Test
  void doesNotChargeTwiceForTheSameOccupation() {
    OccupationId occupationId = new OccupationId(UUID.randomUUID());
    when(feeRepository.existsFor(FeeType.EXCEEDED_PARKING_TIME, occupationId)).thenReturn(true);

    Result result = facade.chargeForExceededParkingTime(ClientId.newOne(), occupationId);

    assertThat(result).isEqualTo(Result.Rejection);
    verify(feeRepository, never()).saveNew(org.mockito.ArgumentMatchers.any());
  }

}
