package pl.cezarysanecki.parkingdomain.fee

import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.management.parkingspot.api.ParkingSpotId
import pl.cezarysanecki.parkingdomain.parking.api.OccupantId
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId
import pl.cezarysanecki.parkingdomain.parking.api.ParkingSpotForceReleased
import pl.cezarysanecki.parkingdomain.reservation.ReservationsRemoved
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationOwnerId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import spock.lang.Specification

class FeeEventHandlerSpec extends Specification {

  FeeFacade feeFacade = Mock()
  FeeEventHandler handler = new FeeEventHandler(feeFacade)

  def "charges owner of every removed (not used) reservation"() {
    given:
      def firstOwner = UUID.randomUUID()
      def secondOwner = UUID.randomUUID()
      def firstReservation = new ReservationId(UUID.randomUUID())
      def secondReservation = new ReservationId(UUID.randomUUID())

    when:
      handler.handle(new ReservationsRemoved([
          new ReservationsRemoved.Entry(firstReservation, new ReservationOwnerId(firstOwner)),
          new ReservationsRemoved.Entry(secondReservation, new ReservationOwnerId(secondOwner))
      ]))

    then:
      1 * feeFacade.chargeForNotUsedReservation(new ClientId(firstOwner), firstReservation)
      1 * feeFacade.chargeForNotUsedReservation(new ClientId(secondOwner), secondReservation)
      0 * _
  }

  def "charges nobody when no reservation was removed"() {
    when:
      handler.handle(new ReservationsRemoved([]))

    then:
      0 * feeFacade._
  }

  def "charges the occupant only when the forced release was due to towing (#reason)"() {
    given:
      def occupation = OccupationId.newOne()
      def occupant = new OccupantId(UUID.randomUUID())

    when:
      handler.handle(new ParkingSpotForceReleased(
          occupation, occupant, new ParkingSpotId(UUID.randomUUID()), new SpotUnits(4), reason))

    then:
      charges * feeFacade.chargeForTowedVehicle(new ClientId(occupant.value()), occupation)
      0 * feeFacade._

    where:
      reason                                                   | charges
      ParkingSpotForceReleased.Reason.VEHICLE_TOWED             | 1
      ParkingSpotForceReleased.Reason.NOT_RELEASED_PARKING_SPOT | 0
  }

}
