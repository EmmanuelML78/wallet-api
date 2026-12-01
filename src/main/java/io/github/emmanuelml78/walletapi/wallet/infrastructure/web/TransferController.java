package io.github.emmanuelml78.walletapi.wallet.infrastructure.web;

import static io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.IDEMPOTENCY_KEY;
import static io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.IDEMPOTENT_REPLAYED;

import io.github.emmanuelml78.walletapi.shared.infrastructure.security.CurrentUser;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.TransferMoneyUseCase.TransferResult;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.TransferRequest;
import io.github.emmanuelml78.walletapi.wallet.infrastructure.web.WalletDtos.TransferResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
@Tag(name = "Transfers")
class TransferController {

    private final TransferMoneyUseCase transferMoney;

    TransferController(TransferMoneyUseCase transferMoney) {
        this.transferMoney = transferMoney;
    }

    @PostMapping
    @Operation(summary = "Send money from the caller's wallet (idempotent with the Idempotency-Key header)")
    ResponseEntity<TransferResponse> transfer(@AuthenticationPrincipal Jwt jwt,
                                              @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
                                              @Valid @RequestBody TransferRequest request) {
        TransferResult result = transferMoney.transfer(new TransferCommand(
                CurrentUser.id(jwt), request.targetWalletId(), request.amount(), idempotencyKey));
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .header(IDEMPOTENT_REPLAYED, String.valueOf(result.replayed()))
                .body(TransferResponse.from(result.transfer(), result.sourceBalance()));
    }
}
