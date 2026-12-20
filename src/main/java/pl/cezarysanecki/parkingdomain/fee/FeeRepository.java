package pl.cezarysanecki.parkingdomain.fee;

import pl.cezarysanecki.parkingdomain.fee.api.FeeType;

import java.util.UUID;

interface FeeRepository {

  void saveNew(Fee fee);

  boolean existsFor(FeeType type, UUID sourceId);

}
