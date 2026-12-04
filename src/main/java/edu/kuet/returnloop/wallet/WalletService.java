package edu.kuet.returnloop.wallet;

import edu.kuet.returnloop.shared.Ports;
import edu.kuet.returnloop.shared.WebErrors;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
class WalletService implements Ports.Escrow {
    private final JdbcClient db;
    private final ApplicationEventPublisher events;

    WalletService(JdbcClient db, ApplicationEventPublisher events) {
        this.db = db;
        this.events = events;
    }

    BigDecimal balance(long buyer) {
        return db.sql("SELECT balance FROM wallets WHERE buyer_id=:buyer").param("buyer", buyer)
                .query(BigDecimal.class).optional().orElse(BigDecimal.ZERO.setScale(2));
    }

    List<Map<String,Object>> history(long buyer) {
        return db.sql("SELECT * FROM wallet_journal WHERE buyer_id=:buyer ORDER BY id DESC")
                .param("buyer", buyer).query().listOfRows();
    }

    @Transactional
    public BigDecimal topUp(long buyer, BigDecimal requested) {
        BigDecimal amount = LedgerRules.positives(requested);
        BigDecimal next = lock(buyer).add(amount);
        record(buyer, null, "TOPUP", amount, next, Map.of("EXTERNAL", amount.negate(), "BUYER", amount));
        return next;
    }

    @Override @Transactional(propagation=Propagation.MANDATORY)
    public void hold(long buyer, long borrow, BigDecimal requested) {
        BigDecimal deposit = LedgerRules.positives(requested);
        BigDecimal next = lock(buyer).subtract(deposit);
        if (next.signum() < 0)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient wallet balance for the deposit");
        record(buyer, borrow, "HOLD", deposit, next, Map.of("BUYER", deposit.negate(), "ESCROW", deposit));
    }

    @Override @Transactional(propagation=Propagation.MANDATORY)
    public void settle(long buyer, long borrow, BigDecimal deposit, BigDecimal penalty) {
        BigDecimal refund = LedgerRules.refund(deposit, penalty);
        BigDecimal current = lock(buyer);
        Optional<BigDecimal> held = db.sql("""
                SELECT amount FROM wallet_journal WHERE buyer_id=:buyer AND borrow_id=:borrow AND kind='HOLD'
                """).param("buyer", buyer).param("borrow", borrow).query(BigDecimal.class).optional();
        if (held.isEmpty() || held.get().compareTo(deposit) != 0)
            throw WebErrors.conflict("Matching deposit hold not found");
        record(buyer, borrow, "SETTLE", refund, current.add(refund),
                Map.of("ESCROW", deposit.negate(), "BUYER", refund, "FEES", penalty));
        events.publishEvent(new Ports.Settled(buyer, borrow, refund));
    }

    private BigDecimal lock(long buyer) {
        db.sql("INSERT INTO wallets(buyer_id) VALUES (:buyer) ON CONFLICT DO NOTHING").param("buyer", buyer).update();
        return db.sql("SELECT balance FROM wallets WHERE buyer_id=:buyer FOR UPDATE").param("buyer", buyer)
                .query(BigDecimal.class).single();
    }

    private void record(long buyer, Long borrow, String kind, BigDecimal amount, BigDecimal balance,
            Map<String, BigDecimal> postings) {
        LedgerRules.balanced(postings);
        long journal = db.sql("""
                INSERT INTO wallet_journal(buyer_id,borrow_id,kind,amount,balance_after)
                VALUES(:buyer,:borrow,:kind,:amount,:balance) RETURNING id
                """).param("buyer", buyer).param("borrow", borrow).param("kind", kind)
                .param("amount", amount).param("balance", balance).query(Long.class).single();
        postings.forEach((account, delta) -> {
            if (delta.signum() != 0)
                db.sql("INSERT INTO wallet_postings VALUES(:journal,:account,:delta)")
                        .param("journal", journal).param("account", account).param("delta", delta).update();
        });
        db.sql("UPDATE wallets SET balance=:balance WHERE buyer_id=:buyer")
                .param("balance", balance).param("buyer", buyer).update();
    }
}
