package pl.cezarysanecki.parkingdomain.fee;

import static pl.cezarysanecki.parkingdomain._local.InMemoryEntities.FeeEntity;
import static pl.cezarysanecki.parkingdomain._local.InMemoryEntities.FeeSource;
import static pl.cezarysanecki.parkingdomain._local.InMemoryRepositories.FEE_DATABASE;

class InMemoryFeeRepository implements FeeRepository {

  @Override
  public boolean saveNew(Fee fee) {
    var source = new FeeSource(fee.type(), fee.sourceId());
    var entity = new FeeEntity(fee.feeId(), fee.clientId(), source, fee.amount(), fee.chargedAt());
    return FEE_DATABASE.putIfAbsent(source, entity) == null;
  }

}
