package pl.cezarysanecki.parkingdomain.fee

import pl.cezarysanecki.parkingdomain._local.InMemoryRepositories
import pl.cezarysanecki.parkingdomain.commons.Result
import pl.cezarysanecki.parkingdomain.commons.date.DateProvider
import pl.cezarysanecki.parkingdomain.fee.api.FeeId
import pl.cezarysanecki.parkingdomain.fee.api.FeeType
import pl.cezarysanecki.parkingdomain.fee.api.Money
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
import pl.cezarysanecki.parkingdomain.shared.SpotUnits
import spock.lang.Specification

import java.time.Instant
import java.time.temporal.ChronoUnit

class FeeFacadeSpec extends Specification {

  static final Instant NOW = Instant.parse("2020-10-10T10:16:00Z")

  DateProvider dateProvider = Stub() {
    now() >> NOW
  }

  def setup() {
    InMemoryRepositories.clearAll()
  }

  def cleanup() {
    InMemoryRepositories.clearAll()
  }

  def "charges the price per spot unit for a not used reservation"() {
    given:
      def facade = facadeWithPrice(Money.of(price, "USD"))
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def result = facade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(units))

    then:
      result == Result.Success
    and:
      def fees = InMemoryRepositories.FEE_DATABASE.values()
      fees.size() == 1
      with(fees.first()) {
        it.clientId() == clientId
        it.reservationId() == reservationId
        it.type() == FeeType.NOT_USED_RESERVATION
        it.amount() == Money.of(total, "USD")
        it.chargedAt() == NOW
      }

    where:
      price   | units || total
      "50.00" | 1     || "50.00"
      "30.25" | 4     || "121.00"
  }

  def "the same not used reservation is charged only once"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"))
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def first = facade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(1))
    and:
      def second = facade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(1))

    then:
      first == Result.Success
      second == Result.Rejection
      InMemoryRepositories.FEE_DATABASE.size() == 1
  }

  def "each not used reservation of a client is charged separately"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"))
      def clientId = ClientId.newOne()

    when:
      facade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), new SpotUnits(1))
      facade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), new SpotUnits(1))

    then:
      InMemoryRepositories.FEE_DATABASE.values()*.clientId() == [clientId, clientId]
  }

  def "fee limit counts only this client's charges in the inclusive last 30 days"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"))
      def repository = new InMemoryFeeRepository()
      def clientId = ClientId.newOne()
      def cutoff = NOW.minus(30, ChronoUnit.DAYS)
      def saveFee = { ClientId owner, Instant chargedAt ->
        repository.saveNew(new Fee(FeeId.newOne(), owner, new ReservationId(UUID.randomUUID()),
            FeeType.NOT_USED_RESERVATION, Money.of("50", "USD"), chargedAt))
      }
      saveFee(clientId, NOW)
      saveFee(clientId, NOW.minusSeconds(1))
      saveFee(clientId, cutoff.minusSeconds(1))
      saveFee(clientId, NOW.plusSeconds(1))
      saveFee(ClientId.newOne(), NOW)

    expect:
      !facade.hasReachedNotUsedReservationFeeLimit(clientId)

    when:
      saveFee(clientId, cutoff)

    then:
      facade.hasReachedNotUsedReservationFeeLimit(clientId)

    when:
      saveFee(clientId, NOW)

    then:
      facade.hasReachedNotUsedReservationFeeLimit(clientId)
  }

  private FeeFacade facadeWithPrice(Money price) {
    return new FeeFacade(
        new InMemoryFeeRepository(),
        new PriceList([(FeeType.NOT_USED_RESERVATION): price]),
        dateProvider)
  }

}
