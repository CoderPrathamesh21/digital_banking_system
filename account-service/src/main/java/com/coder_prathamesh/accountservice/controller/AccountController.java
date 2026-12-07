package com.coder_prathamesh.accountservice.controller;

import com.coder_prathamesh.accountservice.dto.AccountResponse;
import com.coder_prathamesh.accountservice.dto.CreateAccountRequest;
import com.coder_prathamesh.accountservice.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/accounts")
@Slf4j
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
            @Valid @RequestBody CreateAccountRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountService.createAccount(request));
    }

    @GetMapping("/{accountNumber}")
    public ResponseEntity<AccountResponse> getAccount(
            @PathVariable String accountNumber
    ) {
        return ResponseEntity.ok(accountService.getAccount(accountNumber));
    }

    @GetMapping("/{accountNumber}/balance")
    public ResponseEntity<BigDecimal> getAccountBalance(
            @PathVariable String accountNumber
    ) {
        return ResponseEntity.ok(accountService.getAccountBalance(accountNumber));
    }

    @PutMapping("/{accountNumber}/block")
    public ResponseEntity<String> blockAccount(
            @PathVariable String accountNumber
    ) {
        accountService.blockAccount(accountNumber);
        return ResponseEntity.ok("Account blocked successfully");
    }

    /**
     SAGA STEP 1: Deduct Balance
     This endpoint is called by the Transaction Service to deduct the
     balance from the account when transfer initiated.
     */

    @PutMapping("/{accountNumber}/deduct")
    public ResponseEntity<String> deductAmount(
            @PathVariable String accountNumber,
            @RequestParam BigDecimal amount
    ) {
        accountService.deductAmount(accountNumber, amount);
        return ResponseEntity.ok("Balance deducted successfully");
    }


    /**
     SAGA STEP 1: Compensating transaction endpoint
     CALLED BY TRANSACTION SERVICE IN TWO SCENARIOS:
     1.Fraudulent transaction detected :- refund the amount to the sender's account
     2.Transaction completed:- credit the amount to the receiver's account
     */

    @PutMapping("/{accountNumber}/credit")
    public ResponseEntity<String> creditAmount(
            @PathVariable String accountNumber,
            @RequestParam BigDecimal amount
    ) {
        accountService.creditAmount(accountNumber, amount);
        return ResponseEntity.ok("Balance credited successfully");
    }

}
