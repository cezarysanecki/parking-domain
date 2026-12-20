package pl.cezarysanecki.parkingdomain.fee;

import org.junit.jupiter.api.Test;
import pl.cezarysanecki.parkingdomain.fee.api.FeeType;
import pl.cezarysanecki.parkingdomain.management.parkingspot.api.ParkingSpotId;
import pl.cezarysanecki.parkingdomain.parking.api.OccupantId;
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId;
import pl.cezarysanecki.parkingdomain.parking.api.ParkingSpotForceReleased;
import pl.cezarysanecki.parkingdomain.shared.SpotUnits;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class FeeEventHandlerTest {

  private final FeeFacade feeFacade = mock(FeeFacade.class);
  private final FeeEventHandler handler = new FeeEventHandler(feeFacade);

  @Test
  void chargesWhenParkingSpotWasNotReleasedOnTime() {
    OccupationId occupationId = new OccupationId(UUID.randomUUID());
    OccupantId occupantId = new OccupantId(UUID.randomUUID());

    handler.handle(event(occupationId, occupantId, ParkingSpotForceReleased.Reason.NOT_RELEASED_PARKING_SPOT));

    verify(feeFacade).chargeForExceededParkingTime(
        org.mockito.ArgumentMatchers.argThat(client -> client.value().equals(occupantId.value())),
        org.mockito.ArgumentMatchers.eq(occupationId));
  }

  @Test
  void doesNotChargeWhenVehicleWasTowed() {
    handler.handle(event(new OccupationId(UUID.randomUUID()), new OccupantId(UUID.randomUUID()),
        ParkingSpotForceReleased.Reason.VEHICLE_TOWED));

    verify(feeFacade, never()).chargeForExceededParkingTime(
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  private ParkingSpotForceReleased event(
      OccupationId occupationId,
      OccupantId occupantId,
      ParkingSpotForceReleased.Reason reason
  ) {
    return new ParkingSpotForceReleased(
        occupationId, occupantId, ParkingSpotId.newOne(), new SpotUnits(1), reason);
  }

}
