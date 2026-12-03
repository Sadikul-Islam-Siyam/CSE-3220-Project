package edu.kuet.returnloop.identity;

import edu.kuet.returnloop.shared.Ports;
import edu.kuet.returnloop.shared.WebErrors;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
class Partners implements Ports.Directory {
    private final JdbcClient db;
    Partners(JdbcClient db) { this.db = db; }

    @Override
    public long sellerPartner(long sellerId) {
        return db.sql("SELECT id FROM partners WHERE seller_id=:id AND active")
                .param("id", sellerId).query(Long.class).optional()
                .orElseThrow(() -> WebErrors.conflict("Seller has no active partner location"));
    }

    @Override
    public void requirePartner(long id) {
        if (!db.sql("SELECT active FROM partners WHERE id=:id").param("id", id)
                .query(Boolean.class).optional().orElse(false)) throw WebErrors.missing("Active partner not found");
    }

    @Override
    public void requireBuyer(long id) {
        requireUserRole(id, "BUYER");
    }

    void requireUserRole(long id, String role) {
        if (db.sql("SELECT id FROM users WHERE id=:id AND role=:role")
                .param("id", id).param("role", role).query(Long.class).optional().isEmpty())
            throw WebErrors.missing(role + " account not found");
    }

    List<Map<String, Object>> list() {
        return db.sql("SELECT * FROM partners ORDER BY id").query().listOfRows();
    }

    Map<String, Object> find(long id) {
        return db.sql("SELECT * FROM partners WHERE id=:id").param("id", id).query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional().orElseThrow(() -> WebErrors.missing("Partner not found"));
    }

    Map<String, Object> add(long seller, String name, String address) {
        requireUserRole(seller, "SELLER");
        long id = db.sql("INSERT INTO partners(seller_id,name,address) VALUES (:seller,:name,:address) RETURNING id")
                .param("seller", seller).param("name", name).param("address", address).query(Long.class).single();
        return find(id);
    }

    Map<String, Object> update(long id, String name, String address) {
        int count = db.sql("UPDATE partners SET name=:name,address=:address WHERE id=:id")
                .param("name", name).param("address", address).param("id", id).update();
        if (count == 0) throw WebErrors.missing("Partner not found");
        return find(id);
    }

    void deactivate(long id) {
        if (db.sql("UPDATE partners SET active=false WHERE id=:id").param("id", id).update() == 0)
            throw WebErrors.missing("Partner not found");
    }
}
