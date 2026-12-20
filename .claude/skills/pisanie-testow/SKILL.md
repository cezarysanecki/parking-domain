---
name: pisanie-testow
description: Zasady pisania testów (Spock/Groovy) w tym repo: który poziom wybrać (jednostkowy, akceptacyjny, integracyjny), kiedy mockować, jak nazywać i układać przypadki. Użyj przy dodawaniu lub zmienianiu testów w src/test, src/acceptance-tests, src/integration.
---

# Pisanie testów

Zasady wyprowadzone z istniejących testów. Fragmenty kodu: [przyklady.md](przyklady.md) (numery w nawiasach, np. P3, to sekcje tego pliku).

## 1. Co testuję

- **Reguły biznesowe i ich granice**, nie implementację. Typowy przedmiot testu: czy da się coś zrobić przy danym stanie (`canAppend`, `canOccupy`, `occupyBy`, `canRequestFor`, `within`, `intersects`).
- **Progi zawsze z sąsiadami: próg−1, próg, próg+1** (19/20/21 zajęć → brudne miejsce; 14/15/16 min → rezerwacja niewykorzystana; 59/60/61 min → aktywacja). Pomiń sąsiada tylko wtedy, gdy go nie ma (0 jako dolna granica). (P1)
- **Niezmienniki konstruktorów**: komunikat wyjątku sprawdzam dosłownie (`exception.message == "..."`) albo `contains` dla fragmentu (Money). (P2)
- **Stan początkowy** obiektu (`create`/`newOne`): jeden test sprawdzający wszystkie pola naraz (pusty, wersja zero, id zgodne z klientem).
- **Kombinacje i izolacja**: „liczone per miejsce", „każda rezerwacja osobno", „tylko właściciel płaci", „ta sama rezerwacja tylko raz". To osobne przypadki, nie część progu.
- **Zachowanie obecne, także dziwne**: gdy reguła jest nieoczywista, nazwa mówi to wprost, np. `(current behavior)`. (P3)
- **Efekt, nie tylko status**: test HTTP sprawdza status/contentType/problem **i** skutek w aplikacji (ile miejsca zostało w widoku). Test odrzucenia sprawdza, że stan się nie zmienił.
- **Kontrakt wiązania konfiguracji z kodem**: np. cron joba odpytany przez `CronExpression` w teście akceptacyjnym, zamiast powtarzać godzinę w teście.

## 2. Poziom testu

Dobieram najniższy poziom, który naprawdę dotyka ryzyka.

| Poziom | Kiedy | Czego używam |
|---|---|---|
| **Jednostkowy** `src/test`, `<Klasa>Spec` w pakiecie testowanej klasy | reguła w agregacie / obiekcie wartości / fasadzie / handlerze, tabele progów | czyste obiekty domenowe, `InMemory*Repository`, `LocalDateProvider`, mocki Spocka |
| **Akceptacyjny** `src/acceptance-tests`, `<Scenariusz>AcceptanceSpec extends BaseAcceptanceSpec` | scenariusz biznesowy przez kilka modułów, upływ czasu, joby, HTTP | Spring profil `local`, in-memory, tylko publiczne `*Facade` i `*UseCase`, widoki (`View*Repository`) do asercji |
| **Integracyjny** `src/integration`, `<Temat>IntegrationSpec extends BaseIntegrationSpec` | to, czego in-memory nie udowodni: SQL/JOOQ, ograniczenia bazy, optimistic locking, transakcyjność, produkcyjne okablowanie eventów | Postgres z Testcontainers, `@Autowired` repozytoria i fasady |

Ten sam próg bywa zapisany na dwóch poziomach z celem: jednostkowy sprawdza regułę (`InMemoryReservationRepositorySpec`), integracyjny sprawdza, że **prawdziwe zapytanie SQL** ma te same granice (`ReservationTimeBoundariesIntegrationSpec`), a akceptacyjny, że cały przepływ przez joby je respektuje. Nie powielam jednak bez powodu: komentarz w teście wskazuje, gdzie dana reguła jest pokryta (`// when a single release makes a spot dirty is covered by CleaningFacadeSpec`), i używam tam wartości minimalizujących ustawienie (próg 1).

Zasady poziomów:
- Jednostkowy: bez Springa. Klasy package-private dostępne przez ten sam pakiet.
- Akceptacyjny: czas wyłącznie przez `currentTimeIs(h, m)` i `dateProvider.passHours/passMinutes`, nigdy `Instant.now()`. Zajmowanie miejsc wymaga godzin otwarcia (`DURING_OCCUPYING_HOURS` w `setup()`). Godzina ≥ 24 = następny dzień. Joby uruchamiam przez ich use case.
- Akceptacyjny HTTP: przez `ParkingHttpApi` (MockMvc), ciało jako obiekt, nie ręczny JSON. Buduję poprawne ciało i zmieniam tylko to, co testuję. (P6)
- Integracyjny: dane w bazie współdzielonej, więc **losowe UUID** zamiast czyszczenia, albo `setup()` kasujące tabelę, gdy asercja dotyczy całej tabeli. Daty z dalekiej przyszłości (`2100-01-01`), by joby Quartz na prawdziwym zegarze nie ruszały danych. Nie zależę od zegara tam, gdzie się da (używam `release()`, repozytoriów zamiast fasady) i piszę o tym w komentarzu klasy.
- Integracyjny, awaria: wymuszam błąd przez wstrzyknięty listener (`@Import`, `failFor(id)`) i sprawdzam rollback. (P5)
- Integracyjny, ograniczenia: pierwszy zapis w osobnym `when`/`then: noExceptionThrown()`, drugi z `thrown(...)`. (P5)

## 3. Mocki

- **Mockuję tylko współpracowników z efektem ubocznym poza testowaną jednostką**: `ExternalCleaningService`, `NotificationFacade`, `FeeFacade` (przy testowaniu handlera). Obiekty domenowe i repozytoria: prawdziwe, in-memory.
- **`Mock()`**, gdy sprawdzam interakcję (`1 * x.call()`, `calls * x.call()` z tabeli). **`Stub()`**, gdy tylko zwracam wartość (`DateProvider` → `now() >> NOW`).
- Dla handlerów/fasad powiadamiających: dokładna liczba wywołań i zamknięcie przez **`0 * _`** albo `0 * notificationFacade._`, żeby wychwycić dodatkowe wywołania. Zawartość wiadomości sprawdzam domknięciem: `{ it.contains("towed") && it.contains(parkingSpotId.toString()) }`, nie całym tekstem.
- Przypadek „nie powiadamiaj/nie obciążaj" to osobny test z samym `0 * ...`.
- Na poziomie akceptacyjnym i integracyjnym **nie mockuję**. Bez `@MockBean`, `@TestPropertySource`, `@DirtiesContext`: jeden cache'owany kontekst. Efekty sprawdzam przez widoki (`viewFeesRepository.queryFeesFor(...)`).
- Zegar nigdy nie jest mockiem w testach wielomodułowych: `LocalDateProvider` sterowany ręcznie. `Stub` zegara tylko w małym teście jednostkowym z jedną stałą `NOW`.

## 4. Nazwy i układ przypadków

**Nazwy**
- Zdanie po angielsku opisujące regułę biznesową, nie metodę: `"cannot occupy parking spot if capacity is exceeded"`, nie `"testOccupy"`.
- Dla tabel nazwa zawiera parametry i oczekiwany wynik: `"requester with limit #limit and #current request(s) can append next one: #expected"`, `"calling cleaning at #time is #expected because ... (1:00-5:00)"`. Uzasadnienie reguły może być w nazwie po „because".
- Liczba mnoga w nawiasie: `time(s)`, `request(s)`.
- „cannot ..." dla odrzuceń, „... is/are ..." dla stanów, „... only once", „... separately" dla izolacji.
- Klasa: `<Klasa>Spec`, `<Scenariusz>AcceptanceSpec`, `<Temat>IntegrationSpec`. Każda klasa z testami kończy się na `Spec` (inaczej Surefire ją pominie).

**Układ**
- `given:` / `when:` / `then:` oraz `and:`. Etykieta `and:` rozdziela rodzaje asercji (wynik vs stan, `and: "opis"` z uzasadnieniem). `expect:` tylko dla czystych funkcji (kombinacje w tabelach, getter, konwersja).
- **Jedno `when` = jedno zachowanie.** W `when` z `thrown()` jedno wywołanie, które ma rzucić; całe przygotowanie w `given:`/`and:`. Nie wołam `orElseThrow()` w takim `when`. (P2)
- Wieloetapowe scenariusze: kolejne pary `when/then` w jednym teście (reset liczników, optimistic locking), gdy kolejność jest sednem reguły.
- Wynik logiczny porównuję jawnie (`result == true`, `== false`, `== Result.Rejection`), nie przez truthiness.
- Wiele pól jednego obiektu: `with(obiekt) { it.x() == ... }`.
- Tabele `where:` z `||` przed kolumnami wyniku; dane wejściowe kolumnami wyrównanymi do siebie, wiele wyników po `||` rozdzielonych `|`. Gdy tabela steruje opisem, kolumna `description` na końcu. Komentarz przy `where:` wyjaśnia konwencję (`// hour 24+ = next day`).
- Dane testowe: `UUID.randomUUID()` / `XId.newOne()` / `RandomTestUtils.randomPhoneNumber()`, nigdy stałe id. Stałe `static final` dla wartości konfiguracji, z komentarzem z kluczem z `application.yaml` (`// business.parking.minutes-to-consider-reservation-active`). Stała data scenariusza (`2020-10-10`).
- Pomocnicze metody tworzące obiekty na końcu klasy, `private`, nazwane po intencji: `parkingSpotWith(4, occupied, reservations)`, `requesterWith(limit, current)`, `reservationStartingAt(...)`, `facadeWithPrice(...)`, `occupyAndRelease(...)`, `requestAndActivateReservation(...)`. Wspólny krok używany przez ≥2 specyfikacje akceptacyjne wędruje do `BaseAcceptanceSpec`.
- `setup()`/`cleanup()` z `InMemoryRepositories.clearAll()` wszędzie, gdzie stan in-memory jest statyczny (nowa mapa musi trafić do `clearAll()`).
- Brak komentarzy opisujących, co robi kod; komentarze tylko na „dlaczego" (dlaczego 2100 rok, dlaczego ta metoda zamiast fasady, skąd stała).

## 5. Czego nie robię

- Nie testuję getterów, rekordów ani frameworka. Nie mockuję obiektów domenowych.
- Nie używam `Instant.now()` w akceptacyjnych. Nie wysyłam ręcznie sklejonego JSON-a.
- Nie dodaję `@MockBean`/`@DirtiesContext`. Nie uruchamiam specyfikacji równolegle (statyczny stan).
- Nie dodaję testów „na wszelki wypadek" dla przypadków, których reguła nie rozróżnia: tabela ma tylko wiersze różniące się wynikiem lub granicą.
- Nie zmieniam testu, by pasował do błędnego kodu: testy opisują obecne zachowanie, a zmiana reguły to zmiana testu w tym samym commicie.

## 6. Szybka lista kontrolna

1. Który poziom jest najniższy, a nadal dotyka ryzyka?
2. Czy progi mają −1/0/+1?
3. Czy mockuję tylko efekt uboczny poza jednostką, a `0 * _` domyka nadmiarowe wywołania?
4. Czy nazwa jest zdaniem o regule, z `#parametrami` i oczekiwanym wynikiem w tabelach?
5. Czy `when` ma jedno zachowanie, a przy `thrown()` jedno wywołanie?
6. Czy czas, id i konfiguracja pochodzą ze stałych/generatorów, a nie z `now()` ani z literałów rozproszonych po teście?
