package pl.cezarysanecki.parkingdomain.fee

import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.management.parkingspot.api.ParkingSpotId
import pl.cezarysanecki.parkingdomain.parking.api.OccupantId
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId
import pl.cezarysanecki.parkingdomain.parking.api.ParkingSpotForceReleased
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import spock.lang.Specification

class FeeEventHandlerSpec extends Specification {

  FeeFacade feeFacade = Mock()
  FeeEventHandler handler = new FeeEventHandler(feeFacade)

  def "charges occupant for exceeded parking time when parking spot is force released because it was not released"() {
    given:
    def occupantId = new OccupantId(UUID.randomUUID())
    def occupationId = OccupationId.newOne()

    when:
    handler.handle(forceReleased(occupationId, occupantId, ParkingSpotForceReleased.Reason.NOT_RELEASED_PARKING_SPOT))

    then:
    1 * feeFacade.chargeForExceededParkingTime(new ClientId(occupantId.value()), occupationId)
    0 * _
  }

  def "does not charge when vehicle was towed"() {
    when:
    handler.handle(forceReleased(OccupationId.newOne(), new OccupantId(UUID.randomUUID()), ParkingSpotForceReleased.Reason.VEHICLE_TOWED))

    then:
    0 * _
  }

  private static ParkingSpotForceReleased forceReleased(OccupationId occupationId, OccupantId occupantId, ParkingSpotForceReleased.Reason reason) {
    new ParkingSpotForceReleased(occupationId, occupantId, ParkingSpotId.newOne(), new SpotUnits(1), reason)
  }

}
