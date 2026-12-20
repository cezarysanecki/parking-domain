package pl.cezarysanecki.parkingdomain.fee

import org.springframework.beans.factory.annotation.Autowired
import pl.cezarysanecki.parkingdomain.BaseIntegrationSpec
import pl.cezarysanecki.parkingdomain.commons.Result
import pl.cezarysanecki.parkingdomain.commons.events.EventPublisher
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.management.parkingspot.api.ParkingSpotId
import pl.cezarysanecki.parkingdomain.parking.api.OccupantId
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId
import pl.cezarysanecki.parkingdomain.parking.api.ParkingSpotForceReleased
import pl.cezarysanecki.parkingdomain.reservation.ReservationsRemoved
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationOwnerId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import pl.cezarysanecki.parkingdomain.views.ViewFeesRepository

class FeeIntegrationSpec extends BaseIntegrationSpec {

  @Autowired
  FeeFacade feeFacade
  @Autowired
  ViewFeesRepository viewFeesRepository
  @Autowired
  EventPublisher eventPublisher

  def "fee for not used reservation is stored in database with amount and currency from price list"() {
    given:
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def result = feeFacade.chargeForNotUsedReservation(clientId, reservationId)

    then:
      result == Result.Success
    and:
      def fees = viewFeesRepository.queryFeesFor(clientId)
      fees.size() == 1
      with(fees.first()) {
        it.reservationId() == reservationId.value()
        it.type() == "NOT_USED_RESERVATION"
        it.amount() == new BigDecimal("50.00")
        it.amount().scale() == 2
        it.currency() == "USD"
      }
  }

  def "removed reservations event charges their owners (prod wiring)"() {
    given:
      def owner = UUID.randomUUID()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      eventPublisher.publish(new ReservationsRemoved([
          new ReservationsRemoved.Entry(reservationId, new ReservationOwnerId(owner))]))

    then:
      viewFeesRepository.queryFeesFor(new ClientId(owner))*.reservationId() == [reservationId.value()]
  }

  def "the same not used reservation is charged only once"() {
    given:
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def first = feeFacade.chargeForNotUsedReservation(clientId, reservationId)
      def second = feeFacade.chargeForNotUsedReservation(clientId, reservationId)

    then:
      first == Result.Success
      second == Result.Rejection
      viewFeesRepository.queryFeesFor(clientId).size() == 1
  }

  def "towing event charges the occupant once for the occupation (prod wiring)"() {
    given:
      def clientId = ClientId.newOne()
      def occupationId = OccupationId.newOne()
      def occupantId = new OccupantId(clientId.value())
      def spotId = new ParkingSpotId(UUID.randomUUID())
      def spotUnits = new SpotUnits(1)
      def event = new ParkingSpotForceReleased(
          occupationId, occupantId, spotId, spotUnits, ParkingSpotForceReleased.Reason.VEHICLE_TOWED)

    when:
      eventPublisher.publish(new ParkingSpotForceReleased(
          occupationId, occupantId, spotId, spotUnits, ParkingSpotForceReleased.Reason.NOT_RELEASED_PARKING_SPOT))

    then:
      viewFeesRepository.queryFeesFor(clientId).isEmpty()

    when:
      eventPublisher.publish(event)
      eventPublisher.publish(event)

    then:
      def fees = viewFeesRepository.queryFeesFor(clientId)
      fees.size() == 1
      with(fees.first()) {
        it.occupationId() == occupationId.value()
        it.reservationId() == null
        it.type() == "TOWED_VEHICLE"
        it.amount() == new BigDecimal("100.00")
        it.currency() == "USD"
      }
  }

}
