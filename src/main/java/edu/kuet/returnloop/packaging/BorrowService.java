package edu.kuet.returnloop.packaging;

import edu.kuet.returnloop.shared.Ports;
import edu.kuet.returnloop.shared.WebErrors;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.UnaryOperator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class BorrowService {
    record Container(long id, long type, long partner, ContainerState state) {}
    record Terms(BigDecimal deposit, BigDecimal fee, int days) {}
    record Borrow(long id, long container, long buyer, Long receiver, BigDecimal deposit,
            BigDecimal fee, OffsetDateTime due, OffsetDateTime returned, OffsetDateTime settled) {}
    record Receipt(long borrowId, BigDecimal deposit, BigDecimal penalty, BigDecimal refund) {}

    private final JdbcClient db;
    private final ObjectProvider<Ports.Directory> directory;
    private final ObjectProvider<Ports.Escrow> escrow;

    BorrowService(JdbcClient db, ObjectProvider<Ports.Directory> directory, ObjectProvider<Ports.Escrow> escrow) {
        this.db = db;
        this.directory = directory;
        this.escrow = escrow;
    }

    @Transactional
    public Receipt issue(long seller, long buyer, UUID qr) {
        Ports.Directory partners = require(directory);
        long partner = partners.sellerPartner(seller);
        partners.requireBuyer(buyer);
        Container container = lockQr(qr);
        if (container.partner() != partner) throw WebErrors.missing("Container is not at your location");
        ContainerState next = container.state().issue();
        Terms terms = db.sql("SELECT deposit,daily_fee,max_days FROM container_types WHERE id=:id")
                .param("id", container.type()).query((row, n) -> new Terms(row.getBigDecimal(1),
                        row.getBigDecimal(2), row.getInt(3))).single();
        long borrow = db.sql("""
                INSERT INTO borrows(container_id,buyer_id,issuer_id,deposit,daily_fee,due_at)
                VALUES(:container,:buyer,:issuer,:deposit,:fee,:due) RETURNING id
                """).param("container", container.id()).param("buyer", buyer).param("issuer", partner)
                .param("deposit", terms.deposit()).param("fee", terms.fee())
                .param("due", now().plusDays(terms.days())).query(Long.class).single();
        require(escrow).hold(buyer, borrow, terms.deposit());
        setState(container.id(), partner, next);
        return new Receipt(borrow, terms.deposit(), null, null);
    }

    @Transactional
    public long receive(long seller, UUID qr) {
        long partner = require(directory).sellerPartner(seller);
        Container container = lockQr(qr);
        ContainerState next = container.state().receive();
        long borrow = db.sql("""
                UPDATE borrows SET receiver_id=:partner,returned_at=:now
                WHERE container_id=:container AND settled_at IS NULL RETURNING id
                """).param("partner", partner).param("now", now()).param("container", container.id())
                .query(Long.class).single();
        setState(container.id(), partner, next);
        return borrow;
    }

    @Transactional
    public Receipt inspect(long seller, long borrowId, ContainerState.Condition condition, String notes) {
        long partner = require(directory).sellerPartner(seller);
        Borrow borrow = find(borrowId);
        Container container = lock("id", borrow.container());
        borrow = find(borrowId);
        if (!Objects.equals(borrow.receiver(), partner)) throw WebErrors.missing("Return not found at your location");
        if (borrow.settled() != null) throw WebErrors.conflict("Borrow has already been settled");
        ContainerState next = container.state().inspect(condition);
        BigDecimal penalty = PenaltyPolicy.forCondition(condition).assess(borrow.deposit(), borrow.fee(),
                Duration.between(borrow.due(), borrow.returned()));
        db.sql("INSERT INTO inspections(borrow_id,inspector_id,condition,notes) VALUES(:id,:seller,:condition,:notes)")
                .param("id", borrowId).param("seller", seller).param("condition", condition.name()).param("notes", notes).update();
        require(escrow).settle(borrow.buyer(), borrowId, borrow.deposit(), penalty);
        db.sql("UPDATE borrows SET settled_at=:now,penalty=:penalty WHERE id=:id")
                .param("now", now()).param("penalty", penalty).param("id", borrowId).update();
        setState(container.id(), partner, next);
        return new Receipt(borrowId, borrow.deposit(), penalty, borrow.deposit().subtract(penalty));
    }

    @Transactional
    public Receipt reportLost(long seller, UUID qr) {
        long partner = require(directory).sellerPartner(seller);
        Container container = lockQr(qr);
        if (container.partner() != partner) throw WebErrors.missing("Container was not issued at your location");
        ContainerState next = container.state().reportLost();
        Borrow borrow = db.sql("SELECT id FROM borrows WHERE container_id=:id AND settled_at IS NULL")
                .param("id", container.id()).query(Long.class).optional()
                .map(this::find).orElseThrow(() -> WebErrors.conflict("No active borrow"));
        require(escrow).settle(borrow.buyer(), borrow.id(), borrow.deposit(), borrow.deposit());
        db.sql("UPDATE borrows SET settled_at=:now,penalty=deposit WHERE id=:id")
                .param("now", now()).param("id", borrow.id()).update();
        setState(container.id(), partner, next);
        return new Receipt(borrow.id(), borrow.deposit(), borrow.deposit(), BigDecimal.ZERO.setScale(2));
    }

    @Transactional
    public void maintain(long seller, UUID qr, UnaryOperator<ContainerState> action) {
        long partner = require(directory).sellerPartner(seller);
        Container container = lockQr(qr);
        if (container.partner() != partner) throw WebErrors.missing("Container is not at your location");
        setState(container.id(), partner, action.apply(container.state()));
    }

    List<Map<String,Object>> history(Ports.Account account) {
        return switch (account.role()) {
            case "ADMIN" -> db.sql("SELECT * FROM borrows ORDER BY id DESC").query().listOfRows();
            case "SELLER" -> db.sql("SELECT * FROM borrows WHERE issuer_id=:id OR receiver_id=:id ORDER BY id DESC")
                    .param("id", require(directory).sellerPartner(account.id())).query().listOfRows();
            default -> db.sql("SELECT * FROM borrows WHERE buyer_id=:id ORDER BY id DESC")
                    .param("id", account.id()).query().listOfRows();
        };
    }

    private Borrow find(long id) {
        return db.sql("SELECT * FROM borrows WHERE id=:id").param("id", id).query((row, n) ->
                new Borrow(id, row.getLong("container_id"), row.getLong("buyer_id"),
                        row.getObject("receiver_id", Long.class), row.getBigDecimal("deposit"),
                        row.getBigDecimal("daily_fee"), row.getObject("due_at", OffsetDateTime.class),
                        row.getObject("returned_at", OffsetDateTime.class), row.getObject("settled_at", OffsetDateTime.class)))
                .optional().orElseThrow(() -> WebErrors.missing("Borrow not found"));
    }

    private Container lockQr(UUID qr) { return lock("qr", qr); }

    private Container lock(String column, Object key) {
        return db.sql("SELECT id,type_id,partner_id,status FROM containers WHERE " + column + "=:key FOR UPDATE")
                .param("key", key).query((row, n) -> new Container(row.getLong(1), row.getLong(2), row.getLong(3),
                        ContainerState.valueOf(row.getString(4)))).optional()
                .orElseThrow(() -> WebErrors.missing("Container not found"));
    }

    private void setState(long id, long partner, ContainerState state) {
        db.sql("UPDATE containers SET partner_id=:partner,status=:status WHERE id=:id")
                .param("id", id).param("partner", partner).param("status", state.name()).update();
    }

    private static OffsetDateTime now() { return OffsetDateTime.now(ZoneOffset.UTC); }

    private static <T> T require(ObjectProvider<T> provider) {
        T implementation = provider.getIfAvailable();
        if (implementation == null)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Required module is unavailable");
        return implementation;
    }
}
