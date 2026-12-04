package edu.kuet.returnloop.packaging;

import edu.kuet.returnloop.shared.Ports.Account;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/borrows")
class BorrowController {
    record Issue(@NotNull UUID qr, @Positive long buyerId) {}
    record Scan(@NotNull UUID qr) {}

    private final BorrowService service;
    BorrowController(BorrowService service) { this.service = service; }

    @PostMapping("/issue") @PreAuthorize("hasRole('SELLER')") @ResponseStatus(HttpStatus.CREATED)
    BorrowService.Receipt issue(@AuthenticationPrincipal Account account, @Valid @RequestBody Issue input) {
        return service.issue(account.id(), input.buyerId(), input.qr());
    }

    @PostMapping("/return") @PreAuthorize("hasRole('SELLER')")
    Map<String,Long> receive(@AuthenticationPrincipal Account account, @Valid @RequestBody Scan input) {
        return Map.of("borrowId", service.receive(account.id(), input.qr()));
    }

    @PostMapping("/lost") @PreAuthorize("hasRole('SELLER')")
    BorrowService.Receipt reportLost(@AuthenticationPrincipal Account account, @Valid @RequestBody Scan input) {
        return service.reportLost(account.id(), input.qr());
    }

    @PostMapping("/sanitize") @PreAuthorize("hasRole('SELLER')") @ResponseStatus(HttpStatus.NO_CONTENT)
    void sanitize(@AuthenticationPrincipal Account account, @Valid @RequestBody Scan input) {
        service.maintain(account.id(), input.qr(), ContainerState::sanitize);
    }

    @PostMapping("/repair") @PreAuthorize("hasRole('SELLER')") @ResponseStatus(HttpStatus.NO_CONTENT)
    void repair(@AuthenticationPrincipal Account account, @Valid @RequestBody Scan input) {
        service.maintain(account.id(), input.qr(), ContainerState::repair);
    }

    @GetMapping("/history") List<Map<String,Object>> history(@AuthenticationPrincipal Account account) {
        return service.history(account);
    }
}
