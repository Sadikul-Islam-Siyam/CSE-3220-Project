package edu.kuet.returnloop.packaging;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import edu.kuet.returnloop.shared.Ports.Directory;
import edu.kuet.returnloop.shared.WebErrors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
class CatalogController {
    record TypeInput(@NotBlank @Size(max=100) String name,
            @NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal deposit,
            @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal dailyFee,
            @Min(1) @Max(365) int maxDays) {}
    record CatalogLocation(@Positive long typeId, @Positive long partnerId) {}

    private final JdbcClient db;
    private final ObjectProvider<Directory> directories;

    CatalogController(JdbcClient db, ObjectProvider<Directory> directories) {
        this.db = db;
        this.directories = directories;
    }

    @GetMapping("/container-types") List<Map<String,Object>> types() {
        return db.sql("SELECT * FROM container_types ORDER BY id").query().listOfRows();
    }

    @GetMapping("/container-types/{id}") Map<String,Object> type(@PathVariable long id) {
        return db.sql("SELECT * FROM container_types WHERE id=:id").param("id", id)
                .query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional().orElseThrow(() -> WebErrors.missing("Container type not found"));
    }

    @PostMapping("/container-types") @PreAuthorize("hasRole('ADMIN')") @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> addType(@Valid @RequestBody TypeInput input) {
        long id = typeParams("INSERT INTO container_types(name,deposit,daily_fee,max_days) VALUES (:name,:deposit,:fee,:days) RETURNING id",
                input).query(Long.class).single();
        return type(id);
    }

    @PutMapping("/container-types/{id}") @PreAuthorize("hasRole('ADMIN')")
    Map<String,Object> updateType(@PathVariable long id, @Valid @RequestBody TypeInput input) {
        int count = typeParams("UPDATE container_types SET name=:name,deposit=:deposit,daily_fee=:fee,max_days=:days WHERE id=:id",
                input).param("id", id).update();
        if (count == 0) throw WebErrors.missing("Container type not found");
        return type(id);
    }

    @DeleteMapping("/container-types/{id}") @PreAuthorize("hasRole('ADMIN')") @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteType(@PathVariable long id) {
        if (db.sql("DELETE FROM container_types WHERE id=:id").param("id", id).update() == 0)
            throw WebErrors.missing("Container type not found");
    }

    @GetMapping("/containers") List<Map<String,Object>> containers() {
        return db.sql("SELECT * FROM containers ORDER BY id").query().listOfRows();
    }

    @GetMapping("/containers/{id}") Map<String,Object> container(@PathVariable long id) {
        return db.sql("SELECT * FROM containers WHERE id=:id").param("id", id)
                .query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional().orElseThrow(() -> WebErrors.missing("Container not found"));
    }

    @GetMapping("/containers/qr/{qr}") Map<String,Object> byQr(@PathVariable UUID qr) {
        return db.sql("SELECT * FROM containers WHERE qr=:qr").param("qr", qr)
                .query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional().orElseThrow(() -> WebErrors.missing("Container not found"));
    }

    @GetMapping(value="/containers/{id}/qr.png", produces=MediaType.IMAGE_PNG_VALUE)
    byte[] qr(@PathVariable long id) throws Exception {
        var matrix = new QRCodeWriter().encode(container(id).get("qr").toString(), BarcodeFormat.QR_CODE, 220, 220);
        var image = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", image);
        return image.toByteArray();
    }

    @PostMapping("/containers") @PreAuthorize("hasRole('ADMIN')") @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> addContainer(@Valid @RequestBody CatalogLocation input) {
        directory().requirePartner(input.partnerId());
        type(input.typeId());
        long id = db.sql("""
                INSERT INTO containers(qr,type_id,partner_id,status)
                VALUES (:qr,:type,:partner,'AVAILABLE') RETURNING id
                """).param("qr", UUID.randomUUID()).param("type", input.typeId())
                .param("partner", input.partnerId()).query(Long.class).single();
        return container(id);
    }

    @PutMapping("/containers/{id}") @PreAuthorize("hasRole('ADMIN')")
    Map<String,Object> move(@PathVariable long id, @Valid @RequestBody CatalogLocation input) {
        directory().requirePartner(input.partnerId());
        type(input.typeId());
        int count = db.sql("""
                UPDATE containers SET type_id=:type,partner_id=:partner WHERE id=:id AND status='AVAILABLE'
                """).param("type", input.typeId()).param("partner", input.partnerId()).param("id", id).update();
        if (count == 0) {
            container(id);
            throw WebErrors.conflict("Only available containers can be moved or reclassified");
        }
        return container(id);
    }

    @DeleteMapping("/containers/{id}") @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT) @Transactional
    void retire(@PathVariable long id) {
        int count = db.sql("""
                UPDATE containers SET status='RETIRED'
                WHERE id=:id AND status IN ('AVAILABLE','CLEANING','DAMAGED','RETIRED')
                """).param("id", id).update();
        if (count == 0) {
            container(id);
            throw WebErrors.conflict("Settle the open borrow before retiring the container");
        }
    }

    private JdbcClient.StatementSpec typeParams(String sql, TypeInput input) {
        return db.sql(sql).param("name", input.name()).param("deposit", input.deposit())
                .param("fee", input.dailyFee()).param("days", input.maxDays());
    }

    private Directory directory() {
        return Optional.ofNullable(directories.getIfAvailable()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity module is required"));
    }
}
