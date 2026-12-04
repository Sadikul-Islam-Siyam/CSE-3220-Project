package edu.kuet.returnloop.packaging;

import edu.kuet.returnloop.shared.Ports.Account;
import edu.kuet.returnloop.shared.WebErrors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inspections")
class InspectionController {
    record Input(@Positive long borrowId, @NotNull ContainerState.Condition condition,
            @NotNull @Size(max=500) String notes) {}

    private final BorrowService service;
    private final JdbcClient db;
    InspectionController(BorrowService service, JdbcClient db) { this.service = service; this.db = db; }

    @PostMapping @PreAuthorize("hasRole('SELLER')") @ResponseStatus(HttpStatus.CREATED)
    BorrowService.Receipt inspect(@AuthenticationPrincipal Account account, @Valid @RequestBody Input input) {
        return service.inspect(account.id(), input.borrowId(), input.condition(), input.notes());
    }

    @GetMapping("/borrow/{id}") @PreAuthorize("hasAnyRole('SELLER','ADMIN')")
    Map<String,Object> get(@AuthenticationPrincipal Account account, @PathVariable long id) {
        return db.sql("""
                SELECT * FROM inspections WHERE borrow_id=:id AND (inspector_id=:seller OR :admin)
                """).param("id", id).param("seller", account.id()).param("admin", account.role().equals("ADMIN"))
                .query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional().orElseThrow(() -> WebErrors.missing("Inspection not found"));
    }
}
