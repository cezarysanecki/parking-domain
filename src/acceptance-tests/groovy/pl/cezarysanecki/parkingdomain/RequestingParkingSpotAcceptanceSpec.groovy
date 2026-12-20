package pl.cezarysanecki.parkingdomain

import org.springframework.beans.factory.annotation.Autowired
import pl.cezarysanecki.parkingdomain.fee.FeeFacade
import pl.cezarysanecki.parkingdomain.management.client.api.ClientType
import pl.cezarysanecki.parkingdomain.requesting.RequestingFacade
import pl.cezarysanecki.parkingdomain.requesting.api.RequesterId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import pl.cezarysanecki.parkingdomain.shared.TimeSlot

class RequestingParkingSpotAcceptanceSpec extends BaseAcceptanceSpec {

  @Autowired
  RequestingFacade requestingFacade
  @Autowired
  FeeFacade feeFacade

  def timeSlot = TimeSlot.create(CURRENT_DATE, 10, 15)

  def "a third fee in the last 30 days blocks only the charged client until the oldest fee expires"() {
    given:
      def parkingSpotId = addParkingSpot()
      def clientId = registerClient()
      def requesterId = new RequesterId(clientId.value())
      def otherRequesterId = new RequesterId(registerClient().value())
      def requestedSlot = TimeSlot.create(CURRENT_DATE.plusDays(31), 10, 15)
      def spotUnits = new SpotUnits(4)
      requestingFacade.createForAll(requestedSlot)
      feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), spotUnits)
      dateProvider.passHours(30 * 24)
      feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), spotUnits)

    when:
      def request = requestingFacade.request(requesterId, parkingSpotId, requestedSlot, spotUnits)

    then:
      request.isPresent()

    when:
      requestingFacade.cancel(request.orElseThrow())
      feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), spotUnits)

    then:
      requestingFacade.request(requesterId, parkingSpotId, requestedSlot, spotUnits).isEmpty()

    when:
      def otherRequest = requestingFacade.request(otherRequesterId, parkingSpotId, requestedSlot, spotUnits)

    then:
      otherRequest.isPresent()

    when:
      requestingFacade.cancel(otherRequest.orElseThrow())
      dateProvider.passMinutes(1)

    then:
      requestingFacade.request(requesterId, parkingSpotId, requestedSlot, spotUnits).isPresent()
  }

  def "cannot request parking spot if capacity is exceeded"() {
    given:
      def parkingSpotId = addParkingSpot()
      def firstClientId = registerClient(ClientType.BUSINESS)
      def secondClientId = registerClient(ClientType.BUSINESS)

    when:
      requestingFacade.createForAll(timeSlot)
      requestingFacade.request(new RequesterId(firstClientId.value()), parkingSpotId, timeSlot, new SpotUnits(4))
      def result = requestingFacade.request(new RequesterId(secondClientId.value()), parkingSpotId, timeSlot, new SpotUnits(4))

    then:
      result.isEmpty()
  }

  def "can request parking spot if previous request has been cancelled"() {
    given:
      def parkingSpotId = addParkingSpot()
      def firstClientId = registerClient(ClientType.BUSINESS)
      def secondClientId = registerClient(ClientType.BUSINESS)

    when:
      requestingFacade.createForAll(timeSlot)
      def request = requestingFacade.request(new RequesterId(firstClientId.value()), parkingSpotId, timeSlot, new SpotUnits(4)).orElseThrow()
      requestingFacade.cancel(request)
      def result = requestingFacade.request(new RequesterId(secondClientId.value()), parkingSpotId, timeSlot, new SpotUnits(4))

    then:
      result.isPresent()
  }

  def "request in one time slot does not take capacity of another time slot"() {
    given:
      def parkingSpotId = addParkingSpot()
      def morning = TimeSlot.create(CURRENT_DATE, 5, 17)
      def evening = TimeSlot.create(CURRENT_DATE, 18, 24)
      requestingFacade.createForAll(morning)
      requestingFacade.createForAll(evening)

    and: "morning time slot is fully requested"
      assert requestingFacade.request(new RequesterId(registerClient().value()), parkingSpotId, morning, new SpotUnits(4)).isPresent()

    when:
      def result = requestingFacade.request(new RequesterId(registerClient().value()), parkingSpotId, evening, new SpotUnits(4))

    then:
      result.isPresent()
  }

  def "#clientType client #description"() {
    given:
      def firstParkingSpotId = addParkingSpot()
      def secondParkingSpotId = addParkingSpot()
      def clientId = registerClient(clientType)

    when:
      requestingFacade.createForAll(timeSlot)
      requestingFacade.request(new RequesterId(clientId.value()), firstParkingSpotId, timeSlot, new SpotUnits(4))
      def result = requestingFacade.request(new RequesterId(clientId.value()), secondParkingSpotId, timeSlot, new SpotUnits(4))

    then:
      result.isPresent() == secondRequestAccepted

    where:
      clientType            | secondRequestAccepted | description
      ClientType.INDIVIDUAL | false                 | "can have only one request"
      ClientType.BUSINESS   | true                  | "can have multiple requests"
  }

}
