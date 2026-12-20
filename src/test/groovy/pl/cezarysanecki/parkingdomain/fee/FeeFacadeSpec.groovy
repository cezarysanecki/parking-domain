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

  def "charges client with price from price list for not used reservation"() {
    given:
      def facade = facadeWithPrice(Money.of(price, "USD"))
      def clientId = ClientId.newOne()
      def reservationId = new ReservationId(UUID.randomUUID())

    when:
      def result = facade.chargeForNotUsedReservation(clientId, reservationId, new SpotUnits(1))

    then:
      result == Result.Success
    and:
      def fees = InMemoryRepositories.FEE_DATABASE.values()
      fees.size() == 1
      with(fees.first()) {
        it.clientId() == clientId
        it.reservationId() == reservationId
        it.type() == FeeType.NOT_USED_RESERVATION
        it.amount() == Money.of(price, "USD")
        it.chargedAt() == NOW
      }

    where:
      price << ["50.00", "30.00"]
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

  def "fee is price multiplied by spot units of the reservation"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"))

    when:
      facade.chargeForNotUsedReservation(ClientId.newOne(), new ReservationId(UUID.randomUUID()), new SpotUnits(4))

    then:
      InMemoryRepositories.FEE_DATABASE.values().first().amount() == Money.of("200", "USD")
  }

  def "client with 3 not used reservation fees in last 30 days has too many fees"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"))
      def clientId = ClientId.newOne()
      def other = ClientId.newOne()

    when:
      2.times { facade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), new SpotUnits(1)) }
    then:
      !facade.hasTooManyNotUsedReservationFees(clientId)

    when:
      facade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()), new SpotUnits(1))
    then:
      facade.hasTooManyNotUsedReservationFees(clientId)
      !facade.hasTooManyNotUsedReservationFees(other)
  }

  def "fees older than 30 days are not counted"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"))
      def clientId = ClientId.newOne()
      def repository = new InMemoryFeeRepository()
      3.times {
        repository.saveNew(new Fee(FeeId.newOne(), clientId, new ReservationId(UUID.randomUUID()),
            FeeType.NOT_USED_RESERVATION, Money.of("50", "USD"), NOW.minus(31, java.time.temporal.ChronoUnit.DAYS)))
      }

    expect:
      !facade.hasTooManyNotUsedReservationFees(clientId)
  }

  private FeeFacade facadeWithPrice(Money price) {
    return new FeeFacade(
        new InMemoryFeeRepository(),
        new PriceList([(FeeType.NOT_USED_RESERVATION): price]),
        dateProvider)
  }

}
