package pl.cezarysanecki.parkingdomain.fee

import org.jooq.exception.IntegrityConstraintViolationException
import org.springframework.beans.factory.annotation.Autowired
import pl.cezarysanecki.parkingdomain.BaseIntegrationSpec
import pl.cezarysanecki.parkingdomain.commons.Result
import pl.cezarysanecki.parkingdomain.commons.events.EventPublisher
import pl.cezarysanecki.parkingdomain.fee.api.FeeId
import pl.cezarysanecki.parkingdomain.fee.api.FeeType
import pl.cezarysanecki.parkingdomain.fee.api.Money
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.reservation.ReservationsRemoved
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationOwnerId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import pl.cezarysanecki.parkingdomain.views.ViewFeesRepository

import java.time.Instant
import java.time.temporal.ChronoUnit

class FeeIntegrationSpec extends BaseIntegrationSpec {

  @Autowired
  FeeFacade feeFacade
  @Autowired
  FeeRepository feeRepository
  @Autowired
  ViewFeesRepository viewFeesRepository
  @Autowired
  EventPublisher eventPublisher

  def "fee for not used reservation stores the price for all reserved spot units"() {
    given:
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def result = feeFacade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(4))

    then:
      result == Result.Success
    and:
      def fees = viewFeesRepository.queryFeesFor(clientId)
      fees.size() == 1
      with(fees.first()) {
        it.reservationId() == reservationId.value()
        it.type() == "NOT_USED_RESERVATION"
        it.amount() == new BigDecimal("200.00")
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
          new ReservationsRemoved.Entry(reservationId, new ReservationOwnerId(owner), new SpotUnits(4))]))

    then:
      viewFeesRepository.queryFeesFor(new ClientId(owner))*.reservationId() == [reservationId.value()]
  }

  def "the same not used reservation is charged only once"() {
    given:
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def first = feeFacade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(4))
      def second = feeFacade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(4))

    then:
      first == Result.Success
      second == Result.Rejection
      viewFeesRepository.queryFeesFor(clientId).size() == 1
  }

  def "counts fees for the given client within inclusive time boundaries"() {
    given:
      def clientId = ClientId.newOne()
      def otherClientId = ClientId.newOne()
      def type = FeeType.NOT_USED_RESERVATION
      def from = Instant.parse("2020-01-01T10:00:00Z")
      def to = from.plus(30, ChronoUnit.DAYS)
      [from.minusSeconds(1), from, from.plusSeconds(1), to, to.plusSeconds(1)].each { chargedAt ->
        feeRepository.saveNew(new Fee(FeeId.newOne(), clientId, new ReservationId(UUID.randomUUID()),
            type, Money.of("50", "USD"), chargedAt))
      }
      feeRepository.saveNew(new Fee(FeeId.newOne(), otherClientId, new ReservationId(UUID.randomUUID()),
          type, Money.of("50", "USD"), to))

    expect:
      feeRepository.countChargedBetween(clientId, type, from, to) == 3
  }

  def "database rejects second fee of the same type for the same reservation"() {
    given:
      def reservationId = new ReservationId(UUID.randomUUID())
      def fee = { new Fee(FeeId.newOne(), ClientId.newOne(), reservationId, FeeType.NOT_USED_RESERVATION, Money.of("50", "USD"), Instant.now().truncatedTo(ChronoUnit.MILLIS)) }

    when:
      feeRepository.saveNew(fee())

    then:
      noExceptionThrown()

    when:
      feeRepository.saveNew(fee())

    then:
      thrown(IntegrityConstraintViolationException)
  }

}
