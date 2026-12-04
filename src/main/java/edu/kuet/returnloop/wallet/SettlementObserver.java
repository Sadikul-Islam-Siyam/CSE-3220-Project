package edu.kuet.returnloop.wallet;

import edu.kuet.returnloop.shared.Ports;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class SettlementObserver {
    private static final Logger LOG = LoggerFactory.getLogger(SettlementObserver.class);

    @TransactionalEventListener
    public void settled(Ports.Settled event) {
        LOG.infos("Deposit settled for borrow {}: simulated refund {}", event.borrowId(), event.refund());
    }
}
