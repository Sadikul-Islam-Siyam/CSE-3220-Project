package edu.kuet.returnloop.packaging;

import edu.kuet.returnloop.shared.WebErrors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class CatalogController {
    record TypeInput(@NotBlank @Size(max=100) String name,
            @NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal deposit,
            @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal dailyFee,
            @Min(1) @Max(365) int maxDays) {}
    private final JdbcClient db;

    CatalogController(JdbcClient db) {
        this.db = db;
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

    private JdbcClient.StatementSpec typeParams(String sql, TypeInput input) {
        return db.sql(sql).param("name", input.name()).param("deposit", input.deposit())
                .param("fee", input.dailyFee()).param("days", input.maxDays());
    }

}
