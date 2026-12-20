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

  def "request is accepted = #accepted with #feeCount unused reservation fees aged #ageInMinutes minutes"() {
    given:
      def parkingSpotId = addParkingSpot()
      def clientId = registerClient()
      feeCount.times {
        feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), new SpotUnits(4))
      }
      dateProvider.passMinutes(ageInMinutes)
      def nextSlot = TimeSlot.create(dateProvider.nextDay(), 10, 15)
      requestingFacade.createForAll(nextSlot)

    when:
      def result = requestingFacade.request(new RequesterId(clientId.value()), parkingSpotId, nextSlot, new SpotUnits(4))
      def otherClientResult = requestingFacade.request(new RequesterId(registerClient().value()), parkingSpotId, nextSlot, new SpotUnits(4))

    then:
      result.isPresent() == accepted
      otherClientResult.isPresent() == !accepted

    where:
      feeCount | ageInMinutes     || accepted
      2        | 1                || true
      3        | 1                || false
      4        | 1                || false
      3        | 30 * 24 * 60     || false
      3        | 30 * 24 * 60 + 1 || true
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
