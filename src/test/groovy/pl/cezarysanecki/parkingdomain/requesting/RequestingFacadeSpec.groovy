package pl.cezarysanecki.parkingdomain.requesting

import pl.cezarysanecki.parkingdomain.commons.events.EventPublisher
import pl.cezarysanecki.parkingdomain.fee.FeeFacade
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.management.parkingspot.api.ParkingSpotId
import pl.cezarysanecki.parkingdomain.requesting.api.RequesterId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import pl.cezarysanecki.parkingdomain.shared.TimeSlot
import spock.lang.Specification

class RequestingFacadeSpec extends Specification {

  RequestableParkingSpotRepository requestableParkingSpotRepository = Mock()
  RequesterRepository requesterRepository = Mock()
  RequestRepository requestRepository = Mock()
  FeeFacade feeFacade = Mock()

  RequestingFacade facade = new RequestingFacade(
      requestableParkingSpotRepository, requesterRepository, requestRepository, Mock(EventPublisher), feeFacade)

  def "rejects request of client with too many fees for not used reservations"() {
    given:
      def requesterId = RequesterId.newOne()
      feeFacade.hasTooManyNotUsedReservationFees(new ClientId(requesterId.value())) >> true

    when:
      def result = facade.request(requesterId, ParkingSpotId.newOne(), Mock(TimeSlot), new SpotUnits(1))

    then:
      result.isEmpty()
      0 * requestRepository._
  }

}
