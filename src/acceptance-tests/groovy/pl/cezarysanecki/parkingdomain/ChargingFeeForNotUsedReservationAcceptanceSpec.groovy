package pl.cezarysanecki.parkingdomain

import org.springframework.beans.factory.annotation.Autowired
import pl.cezarysanecki.parkingdomain.fee.FeeFacade
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.parking.api.OccupantId
import pl.cezarysanecki.parkingdomain.parking.usecase.OccupyUsingReservationUseCase
import pl.cezarysanecki.parkingdomain.requesting.RequestingFacade
import pl.cezarysanecki.parkingdomain.requesting.api.RequestId
import pl.cezarysanecki.parkingdomain.requesting.api.RequesterId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.reservation.usecase.ActivatingReservationsUseCase
import pl.cezarysanecki.parkingdomain.reservation.usecase.RemovingNotUsedReservationsUseCase
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import pl.cezarysanecki.parkingdomain.shared.TimeSlot
import pl.cezarysanecki.parkingdomain.views.ViewFeesRepository

class ChargingFeeForNotUsedReservationAcceptanceSpec extends BaseAcceptanceSpec {

  @Autowired
  FeeFacade feeFacade
  @Autowired
  RequestingFacade requestingFacade
  @Autowired
  ActivatingReservationsUseCase activatingReservationsUseCase
  @Autowired
  RemovingNotUsedReservationsUseCase removingNotUsedReservationsUseCase
  @Autowired
  OccupyUsingReservationUseCase occupyUsingReservationUseCase
  @Autowired
  ViewFeesRepository viewFeesRepository

  def "client is charged 200 USD for a four-unit not used reservation"() {
    given:
      def clientId = registerClient()
      def request = requestAndActivateReservation(clientId, addParkingSpot())

    when:
      dateProvider.passHours(1)
      dateProvider.passMinutes(15)
      removingNotUsedReservationsUseCase.run()

    then:
      def fees = viewFeesRepository.queryFeesFor(clientId)
      fees.size() == 1
      with(fees.first()) {
        it.reservationId() == request.value()
        it.type() == "NOT_USED_RESERVATION"
        it.amount() == new BigDecimal("200.00")
        it.currency() == "USD"
        it.chargedAt() == dateProvider.now()
      }
  }

  def "client is #description when removing job runs #minutesAfterStart minutes after reservation start"() {
    given:
      def clientId = registerClient()
      requestAndActivateReservation(clientId, addParkingSpot())

    when:
      dateProvider.passMinutes(59 + minutesAfterStart)
      removingNotUsedReservationsUseCase.run()

    then:
      viewFeesRepository.queryFeesFor(clientId).size() == expectedFees

    where:
      minutesAfterStart || expectedFees | description
      14                || 0            | "not charged yet"
      15                || 0            | "not charged yet"
      16                || 1            | "charged"
  }

  def "client is not charged when reservation was used"() {
    given:
      def clientId = registerClient()
      def request = requestAndActivateReservation(clientId, addParkingSpot())

    when:
      occupyUsingReservationUseCase.run(new OccupantId(clientId.value()), new ReservationId(request.value()))
    and:
      dateProvider.passHours(1)
      dateProvider.passMinutes(15)
      removingNotUsedReservationsUseCase.run()

    then:
      viewFeesRepository.queryFees().isEmpty()
  }

  def "reservation already marked as not used is not charged again by the next job run"() {
    given:
      def clientId = registerClient()
      requestAndActivateReservation(clientId, addParkingSpot())

    when:
      dateProvider.passHours(1)
      dateProvider.passMinutes(15)
      removingNotUsedReservationsUseCase.run()
    and:
      dateProvider.passMinutes(1)
      removingNotUsedReservationsUseCase.run()

    then:
      viewFeesRepository.queryFeesFor(clientId).size() == 1
  }

  def "only owner of not used reservation is charged"() {
    given:
      def owner = registerClient()
      def otherClient = registerClient()
      requestAndActivateReservation(owner, addParkingSpot())

    when:
      dateProvider.passHours(1)
      dateProvider.passMinutes(15)
      removingNotUsedReservationsUseCase.run()

    then:
      viewFeesRepository.queryFeesFor(owner).size() == 1
      viewFeesRepository.queryFeesFor(otherClient).isEmpty()
  }

  def "requesting is blocked after a third recent fee and allowed when the oldest fee expires"() {
    given:
      def clientId = registerClient()
      def requesterId = new RequesterId(clientId.value())
      def parkingSpotId = addParkingSpot()
      def timeSlot = TimeSlot.create(CURRENT_DATE.plusDays(31), 10, 15)
      def units = new SpotUnits(1)
      requestingFacade.createForAll(timeSlot)
      feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), units)
      dateProvider.passHours(24)
      feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), units)

    when:
      def requestId = requestingFacade.request(requesterId, parkingSpotId, timeSlot, units)

    then:
      requestId.isPresent()

    when:
      requestingFacade.cancel(requestId.orElseThrow())
      feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), units)

    then:
      requestingFacade.request(requesterId, parkingSpotId, timeSlot, units).isEmpty()

    when:
      dateProvider.passHours(30 * 24 - 24)
      dateProvider.passMinutes(1)

    then:
      requestingFacade.request(requesterId, parkingSpotId, timeSlot, units).isPresent()
  }

  private RequestId requestAndActivateReservation(ClientId clientId, parkingSpotId) {
    def timeSlot = TimeSlot.create(CURRENT_DATE, 10, 15)
    requestingFacade.createForAll(timeSlot)
    def request = requestingFacade.request(new RequesterId(clientId.value()), parkingSpotId, timeSlot, new SpotUnits(4)).orElseThrow()
    requestingFacade.makeValidFor(CURRENT_DATE)
    dateProvider.passHours(9)
    dateProvider.passMinutes(1)
    activatingReservationsUseCase.run()
    return request
  }

}
