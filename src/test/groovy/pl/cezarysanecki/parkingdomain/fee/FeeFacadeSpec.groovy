package pl.cezarysanecki.parkingdomain.fee

import pl.cezarysanecki.parkingdomain._local.InMemoryRepositories
import pl.cezarysanecki.parkingdomain.commons.Result
import pl.cezarysanecki.parkingdomain.commons.date.DateProvider
import pl.cezarysanecki.parkingdomain.fee.api.FeeType
import pl.cezarysanecki.parkingdomain.fee.api.Money
import pl.cezarysanecki.parkingdomain.management.client.api.ClientId
import pl.cezarysanecki.parkingdomain.parking.api.OccupationId
import pl.cezarysanecki.parkingdomain.reservation.api.ReservationId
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
      def result = facade.chargeForNotUsedReservation(clientId, reservationId)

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
      def first = facade.chargeForNotUsedReservation(clientId, reservationId)
    and:
      def second = facade.chargeForNotUsedReservation(clientId, reservationId)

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
      facade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()))
      facade.chargeForNotUsedReservation(clientId, new ReservationId(UUID.randomUUID()))

    then:
      InMemoryRepositories.FEE_DATABASE.values()*.clientId() == [clientId, clientId]
  }

  def "charges a towed vehicle once per occupation using its configured price"() {
    given:
      def facade = facadeWithPrice(Money.of("50", "USD"), Money.of("125.75", "USD"))
      def clientId = ClientId.newOne()
      def firstOccupation = OccupationId.newOne()
      def secondOccupation = OccupationId.newOne()

    expect:
      facade.chargeForTowedVehicle(clientId, firstOccupation) == Result.Success
      facade.chargeForTowedVehicle(clientId, firstOccupation) == Result.Rejection
      facade.chargeForTowedVehicle(clientId, secondOccupation) == Result.Success

    and:
      def fees = InMemoryRepositories.FEE_DATABASE.values()
      fees.size() == 2
      fees*.occupationId().toSet() == [firstOccupation, secondOccupation].toSet()
      fees.every {
        it.clientId() == clientId &&
            it.reservationId() == null &&
            it.type() == FeeType.TOWED_VEHICLE &&
            it.amount() == Money.of("125.75", "USD") &&
            it.chargedAt() == NOW
      }
  }

  private FeeFacade facadeWithPrice(Money price, Money towingPrice = Money.of("50", "USD")) {
    return new FeeFacade(
        new InMemoryFeeRepository(),
        new PriceList([
            (FeeType.NOT_USED_RESERVATION): price,
            (FeeType.TOWED_VEHICLE): towingPrice
        ]),
        dateProvider)
  }

}
