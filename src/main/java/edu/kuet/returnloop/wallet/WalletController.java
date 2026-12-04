package edu.kuet.returnloop.wallet;

import edu.kuet.returnloop.shared.Ports.Account;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/wallets")
class WalletController {
    record TopUp(@NotNull @Positive @Digits(integer=10,fraction=2) BigDecimal amount) {}

    private final WalletService wallet;
    WalletController(WalletService wallet) { this.wallet = wallet; }

    @GetMapping("/balance") @PreAuthorize("hasRole('BUYER')")
    Map<String,BigDecimal> balance(@AuthenticationPrincipal Account account) {
        return Map.of("balance", wallet.balances(account.id()));
    }

    @PostMapping("/top-up") @PreAuthorize("hasRole('BUYER')") @ResponseStatus(HttpStatus.CREATED)
    Map<String,BigDecimal> topUp(@AuthenticationPrincipal Account account, @Valid @RequestBody TopUp input) {
        return Map.of("balance", wallet.topUp(account.id(), input.amount()));
    }

    @GetMapping("/transactions") @PreAuthorize("hasRole('BUYER')")
    List<Map<String,Object>> history(@AuthenticationPrincipal Account account) {
        return wallet.history(account.id());
    }

    @GetMapping("/transactions/{buyer}") @PreAuthorize("hasRole('ADMIN')")
    List<Map<String,Object>> audit(@PathVariable long buyer) { return wallet.history(buyer); }
}
