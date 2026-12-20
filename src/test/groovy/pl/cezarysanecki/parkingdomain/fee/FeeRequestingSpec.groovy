package pl.cezarysanecki.parkingdomain.fee

import org.springframework.beans.factory.annotation.Autowired
import pl.cezarysanecki.parkingdomain.BaseAcceptanceSpec
import pl.cezarysanecki.parkingdomain.fee.api.FeeId
import pl.cezarysanecki.parkingdomain.fee.api.FeeType
import pl.cezarysanecki.parkingdomain.fee.api.Money
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.management.parkingspot.api.ParkingSpotId
import pl.cezarysanecki.parkingdomain.requesting.RequestingFacade
import pl.cezarysanecki.parkingdomain.requesting.api.RequestId
import pl.cezarysanecki.parkingdomain.requesting.api.RequesterId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import pl.cezarysanecki.parkingdomain.shared.TimeSlot

import java.time.Instant
import java.time.temporal.ChronoUnit

class FeeRequestingSpec extends BaseAcceptanceSpec {

  @Autowired
  RequestingFacade requestingFacade
  @Autowired
  FeeRepository feeRepository

  def "a client with three fees in the last 30 days cannot request a parking spot"() {
    given:
      def client = registerClient()
      def otherClient = registerClient()
      def parkingSpot = addParkingSpot()
      def slot = TimeSlot.create(CURRENT_DATE, 10, 15)
      requestingFacade.createForAll(slot)
      def now = dateProvider.now()
      def cutoff = now.minus(30, ChronoUnit.DAYS)
      saveFee(client, now.minus(1, ChronoUnit.DAYS))
      saveFee(client, now)
      saveFee(client, now.plusSeconds(120))
      saveFee(otherClient, now)

    expect:
      def allowed = request(client, parkingSpot, slot).orElseThrow()
      requestingFacade.cancel(allowed)

    when:
      saveFee(client, cutoff)

    then:
      request(client, parkingSpot, slot).isEmpty()
      request(otherClient, parkingSpot, slot).isPresent()

    when:
      dateProvider.passMinutes(1)

    then:
      request(client, parkingSpot, slot).isPresent()
  }

  private Optional<RequestId> request(ClientId client, ParkingSpotId parkingSpot, TimeSlot slot) {
    requestingFacade.request(new RequesterId(client.value()), parkingSpot, slot, new SpotUnits(1))
  }

  private void saveFee(ClientId client, Instant chargedAt) {
    feeRepository.saveNew(new Fee(FeeId.newOne(), client, new ReservationId(UUID.randomUUID()),
        FeeType.NOT_USED_RESERVATION, Money.of("50", "USD"), chargedAt))
  }

}
