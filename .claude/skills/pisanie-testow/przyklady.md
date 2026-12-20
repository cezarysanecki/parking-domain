# Przykłady (fragmenty z repo)

## P1. Tabela progów: −1 / próg / +1, wynik po `||`
`src/test/.../cleaning/CleaningFacadeSpec.groovy`, mock efektu ubocznego z liczbą wywołań w tabeli:

```groovy
def "calling cleaning at #time is #expected because parking spots can be cleaned only during technical break (1:00-5:00)"() {
  given:
    dateProvider.passMinutes(time.toSecondOfDay().intdiv(60))

  when:
    def result = cleaningFacade.callCleaning()

  then:
    result == expected
    calls * externalCleaningService.call()

  where:
    time                  || expected         | calls
    LocalTime.of(0, 59)   || Result.Rejection | 0
    LocalTime.of(1, 0)    || Result.Success   | 1
    LocalTime.of(4, 59)   || Result.Success   | 1
    LocalTime.of(5, 0)    || Result.Rejection | 0
}
```

Stała konfiguracji z komentarzem wskazującym klucz:

```groovy
// business.cleaning.number-of-drives-away-to-consider-parking-spot-dirty
static final int DRIVES_AWAY_TO_CONSIDER_DIRTY = 20
```

## P2. Niezmiennik konstruktora: jedno wywołanie w `when`, przygotowanie poza
`RequesterSpec`:

```groovy
def "requester cannot be created with more requests than limit"() {
  when:
    requesterWith(1, 2)

  then:
    def exception = thrown(IllegalStateException)
    exception.message == "current usage cannot exceed limit"
}

private static Requester requesterWith(int limit, int currentRequests) {
  def requests = (0..<currentRequests).collect { RequestId.newOne() }
  return new Requester(new RequesterId(UUID.randomUUID()), requests, limit, Version.zero())
}
```

Nazwa z parametrami i wynikiem, `expect:` dla czystej funkcji:

```groovy
def "requester with limit #limit and #current request(s) can append next one: #expected"() {
  given:
    def requester = requesterWith(limit, current)

  expect:
    requester.canAppend(RequestId.newOne()) == expected

  where:
    limit | current || expected
    1     | 0       || true
    1     | 1       || false
    3     | 2       || true
    3     | 3       || false
}
```

## P3. Opisanie obecnego, nieoczywistego zachowania
`ParkingSpotSpec`:

```groovy
def "occupying using reservation ignores other reservations of the parking spot (current behavior)"() {
  given:
    def reservationId = randomReservationId()
    def parkingSpot = parkingSpotWith(4, 0, [
        new Reservation(reservationId, new SpotUnits(4)),
        new Reservation(randomReservationId(), new SpotUnits(4))])

  expect:
    parkingSpot.occupyBy(reservationId).isPresent()
}
```

## P4. Mock tylko współpracownika z efektem ubocznym, `0 * _`, domknięcie na treść
`NotifyingAboutTowedVehicleSpec`:

```groovy
NotificationFacade notificationFacade = Mock()
def repository = new InMemoryOccupationReleaseNotificationRepository()
def facade = new OccupationReleaseNotificationFacade(repository, notificationFacade)

then:
  1 * notificationFacade.notify(new ClientId(occupantId.value()), { it.contains("towed") && it.contains(parkingSpotId.toString()) })
  0 * notificationFacade._
```

Przypadek negatywny jako osobny test:

```groovy
def "occupant is not notified about towing when parking spot is released by force for other reason"() {
  when:
    eventHandler.handle(new ParkingSpotForceReleased(
        OccupationId.newOne(), new OccupantId(UUID.randomUUID()), new ParkingSpotId(UUID.randomUUID()), new SpotUnits(4),
        ParkingSpotForceReleased.Reason.NOT_RELEASED_PARKING_SPOT))

  then:
    0 * notificationFacade._
}
```

`Stub` zamiast `Mock`, gdy tylko zwracam wartość (`FeeFacadeSpec`):

```groovy
DateProvider dateProvider = Stub() {
  now() >> NOW
}
```

## P5. Integracyjny: to, czego in-memory nie sprawdzi
Ograniczenie bazy: pierwszy zapis osobno, drugi z `thrown` (`FeeIntegrationSpec`):

```groovy
when:
  feeRepository.saveNew(fee())

then:
  noExceptionThrown()

when:
  feeRepository.saveNew(fee())

then:
  thrown(IntegrityConstraintViolationException)
```

Rollback transakcji przez wymuszony błąd w listenerze (`ReleasingParkingSpotIsAtomicIntegrationSpec`):

```groovy
@Import(FailingReleaseListener)
class ReleasingParkingSpotIsAtomicIntegrationSpec extends BaseIntegrationSpec {

  def "releasing parking spot is rolled back when something fails later in the same transaction"() {
    given:
      def parkingSpotId = new ParkingSpotId(UUID.randomUUID())
      def occupationId = occupy(parkingSpotId, new SpotUnits(2))
    and:
      failingReleaseListener.failFor(parkingSpotId)

    when:
      parkingFacade.release(occupationId)

    then:
      thrown(SimulatedFailure)
    and:
      parkingRepository.loadBy(parkingSpotId).occupiedSpace() == 2
  }
```

Dane odizolowane od jobów na prawdziwym zegarze (`ReservationTimeBoundariesIntegrationSpec`):

```groovy
// far in the future: Quartz reservation jobs run on the real clock and never pick these reservations up
static final Instant NOW = Instant.parse("2100-01-01T10:00:00Z")
```

## P6. Akceptacyjny: czas, scenariusz przez use case, efekt w widoku
`BaseAcceptanceSpec`:

```groovy
void currentTimeIs(int hour, int minute = 0) {
  dateProvider.setCurrentDate(CURRENT_DATE)
  dateProvider.passMinutes(hour * 60 + minute)
}
```

`ChargingFeeForNotUsedReservationAcceptanceSpec` (tabela z kolumną `description` w nazwie, próg 14/15/16):

```groovy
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
```

Godziny ≥ 24 i komentarz do konwencji (`ClosingParkingAcceptanceSpec`):

```groovy
where: // hour 24+ = next day
  hour | minute || called
  24   | 59     || false
  25   | 0      || true
  28   | 59     || true
  29   | 0      || false
```

Scenariusz, w którym sedno to kolejność: `expect:` pośrodku i drugi `when` (`ClosingParkingAcceptanceSpec`):

```groovy
expect:
  parkingFacade.findAllOccupations() == [occupationId]

when:
  def result = removeOccupationByForceUseCase.run(occupationId, ParkingSpotForceReleased.Reason.VEHICLE_TOWED)

then:
  result
  parkingFacade.findAllOccupations().isEmpty()
```

## P7. HTTP: status + efekt w aplikacji, ciało jako obiekt
`EntityNotFoundHttpApiAcceptanceSpec`:

```groovy
when:
  def response = api.occupy(new OccupyParkingSpotBody(
      occupantId: unknownClientId, parkingSpotId: parkingSpotId.value(), vehicleType: "CAR"))

then:
  response.status == 404
  response.contentType == "application/problem+json"
  response.problem.title == "Not Found"
  response.problem.detail == "No occupant found with id " + unknownClientId
and:
  viewFreeCurrentParkingSpotsRepository.queryParkingSpots()
      .find { it.parkingSpotId() == parkingSpotId.value() }
      .spaceLeft() == 4
```

Poprawne ciało zmieniane tylko w testowanym polu (`VehicleTypeHttpApiAcceptanceSpec`):

```groovy
def "occupying parking spot by #vehicleType takes #units unit(s) of parking spot"() {
  when:
    def status = api.occupy(occupyBody(vehicleType: vehicleType)).status

  then:
    status == 200
    spaceLeftOnParkingSpot() == 4 - units

  where:
    vehicleType  || units
    "CAR"        || 4
    "MOTORCYCLE" || 2
    "SCOOTER"    || 1
}
```

## P8. Pomocniki na końcu klasy, `with` do wielu pól
`FeeFacadeSpec`:

```groovy
with(fees.first()) {
  it.clientId() == clientId
  it.reservationId() == reservationId
  it.type() == FeeType.NOT_USED_RESERVATION
  it.amount() == Money.of(price, "USD")
  it.chargedAt() == NOW
}

private FeeFacade facadeWithPrice(Money price) {
  return new FeeFacade(
      new InMemoryFeeRepository(),
      new PriceList([(FeeType.NOT_USED_RESERVATION): price]),
      dateProvider)
}
```
