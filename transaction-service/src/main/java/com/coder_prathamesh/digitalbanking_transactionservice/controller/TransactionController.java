package com.coder_prathamesh.digitalbanking_transactionservice.controller;

import com.coder_prathamesh.digitalbanking_transactionservice.dto.TransactionRequest;
import com.coder_prathamesh.digitalbanking_transactionservice.dto.TransactionResponse;
import com.coder_prathamesh.digitalbanking_transactionservice.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("api/v1/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping("transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @Valid @RequestBody TransactionRequest request
            ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.transfer(request));

    }

    @GetMapping("/{transactionId}")
    public ResponseEntity<TransactionResponse> getTransaction(
            @PathVariable String transactionId
            ) {
        return ResponseEntity.ok(transactionService.getTransaction(transactionId));
    }

    @GetMapping("/account{accountNumber}")
    public ResponseEntity<List<TransactionResponse>> getTransactionHistory(
            @PathVariable String accountNumber
    ) {
        return ResponseEntity.ok(transactionService.getTransactionHistory(accountNumber));
    }

    @PostMapping("/{transactionId}/verify-otp")
    public ResponseEntity<TransactionResponse> verifyOtp(
            @PathVariable String transactionId,
            @RequestParam String otp
    ) {
        log.info("Verifying OTP for transactionId: {}", transactionId);
        return ResponseEntity.ok(transactionService.verifyOtp(transactionId, otp));
    }


}
