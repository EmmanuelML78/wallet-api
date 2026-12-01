package io.github.emmanuelml78.walletapi.wallet.infrastructure.web;

import static io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.IDEMPOTENCY_KEY;
import static io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.IDEMPOTENT_REPLAYED;

import io.github.emmanuelml78.walletapi.shared.infrastructure.security.CurrentUser;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositResult;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase.OpenWalletCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.WalletQueries;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.DepositRequest;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.DepositResponse;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.LedgerPageResponse;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.OpenWalletRequest;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.WalletResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wallets")
@Tag(name = "Wallets")
class WalletController {

    private final OpenWalletUseCase openWallet;
    private final DepositMoneyUseCase depositMoney;
    private final WalletQueries queries;

    WalletController(OpenWalletUseCase openWallet, DepositMoneyUseCase depositMoney, WalletQueries queries) {
        this.openWallet = openWallet;
        this.depositMoney = depositMoney;
        this.queries = queries;
    }

    @PostMapping
    @Operation(summary = "Open the caller's wallet (one per user; currency defaults to COP)")
    ResponseEntity<WalletResponse> open(@AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody(required = false) OpenWalletRequest request) {
        String currency = request == null ? null : request.currency();
        var wallet = openWallet.open(new OpenWalletCommand(CurrentUser.id(jwt), currency));
        return ResponseEntity.created(URI.create("/api/wallets/me")).body(WalletResponse.from(wallet));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the caller's wallet and current balance")
    WalletResponse me(@AuthenticationPrincipal Jwt jwt) {
        return WalletResponse.from(queries.walletOf(CurrentUser.id(jwt)));
    }

    @PostMapping("/me/deposits")
    @Operation(summary = "Top up the caller's wallet (idempotent with the Idempotency-Key header)")
    ResponseEntity<DepositResponse> deposit(@AuthenticationPrincipal Jwt jwt,
                                            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
                                            @Valid @RequestBody DepositRequest request) {
        DepositResult result = depositMoney.deposit(
                new DepositCommand(CurrentUser.id(jwt), request.amount(), idempotencyKey));
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .header(IDEMPOTENT_REPLAYED, String.valueOf(result.replayed()))
                .body(DepositResponse.from(result.deposit(), result.walletBalance()));
    }

    @GetMapping("/me/ledger")
    @Operation(summary = "List the caller's balance movements, newest first")
    LedgerPageResponse ledger(@AuthenticationPrincipal Jwt jwt,
                              @RequestParam(defaultValue = "0") @Min(0) int page,
                              @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return LedgerPageResponse.from(queries.ledgerOf(CurrentUser.id(jwt), page, size));
    }
}
