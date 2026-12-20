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

  static final Instant NOW = Instant.parse("2020-10-10T10:00:00Z")
  static final Money NOT_USED_RESERVATION_PRICE = Money.of("50.00", "USD")
  static final Money EXCEEDED_PARKING_TIME_PRICE = Money.of("100.00", "USD")

  DateProvider dateProvider = Stub() { now() >> NOW }
  FeeFacade feeFacade = new FeeFacade(
      new InMemoryFeeRepository(),
      new PriceList([
          (FeeType.NOT_USED_RESERVATION): NOT_USED_RESERVATION_PRICE,
          (FeeType.EXCEEDED_PARKING_TIME): EXCEEDED_PARKING_TIME_PRICE]),
      dateProvider)

  def setup() {
    InMemoryRepositories.clearAll()
  }

  def cleanup() {
    InMemoryRepositories.clearAll()
  }

  def "charges client for exceeded parking time according to price list"() {
    given:
    def clientId = ClientId.newOne()
    def occupationId = OccupationId.newOne()

    when:
    def result = feeFacade.chargeForExceededParkingTime(clientId, occupationId)

    then:
    result == Result.Success

    and:
    def fees = InMemoryRepositories.FEE_DATABASE.values()
    fees.size() == 1
    with(fees.first()) {
      it.clientId() == clientId
      it.sourceId() == occupationId.value()
      it.type() == FeeType.EXCEEDED_PARKING_TIME
      it.amount() == EXCEEDED_PARKING_TIME_PRICE
      it.chargedAt() == NOW
    }
  }

  def "exceeded parking time is charged only once for the same occupation"() {
    given:
    def clientId = ClientId.newOne()
    def occupationId = OccupationId.newOne()
    feeFacade.chargeForExceededParkingTime(clientId, occupationId)

    when:
    def result = feeFacade.chargeForExceededParkingTime(clientId, occupationId)

    then:
    result == Result.Rejection

    and:
    InMemoryRepositories.FEE_DATABASE.size() == 1
  }

  def "exceeded parking time is charged separately for each occupation"() {
    given:
    def clientId = ClientId.newOne()

    when:
    def first = feeFacade.chargeForExceededParkingTime(clientId, OccupationId.newOne())
    def second = feeFacade.chargeForExceededParkingTime(clientId, OccupationId.newOne())

    then:
    first == Result.Success
    second == Result.Success

    and:
    InMemoryRepositories.FEE_DATABASE.size() == 2
  }

  def "fees of different types for the same source id do not block each other"() {
    given:
    def clientId = ClientId.newOne()
    def sharedId = UUID.randomUUID()

    when:
    def reservationFee = feeFacade.chargeForNotUsedReservation(clientId, new ReservationId(sharedId))
    def parkingTimeFee = feeFacade.chargeForExceededParkingTime(clientId, new OccupationId(sharedId))

    then:
    reservationFee == Result.Success
    parkingTimeFee == Result.Success

    and:
    InMemoryRepositories.FEE_DATABASE.size() == 2
  }

}
