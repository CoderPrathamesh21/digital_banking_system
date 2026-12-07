package com.coder_prathamesh.accountservice.service;

import com.coder_prathamesh.accountservice.dto.AccountResponse;
import com.coder_prathamesh.accountservice.dto.CreateAccountRequest;
import com.coder_prathamesh.accountservice.entity.Account;
import com.coder_prathamesh.accountservice.entity.AccountStatus;
import com.coder_prathamesh.accountservice.entity.AccountType;
import com.coder_prathamesh.accountservice.repo.AccountRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.SecureRandom;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService {

    private final AccountRepo accountRepo;
    private static final SecureRandom secureRandom = new SecureRandom();

    public AccountResponse createAccount(CreateAccountRequest request) {
        log.info("Create account request: {}", request.getEmail());

        if (accountRepo.existsByEmail(request.getEmail())) {
            log.info("Account with email {} already exists", request.getEmail());
            throw new RuntimeException("Account with email " + request.getEmail() + " already exists");
        }

        Account account = Account.builder()
                .accountHolderName(request.getAccountHolderName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .accountType(request.getAccountType())
                .accountStatus(AccountStatus.ACTIVE)
                .balance(request.getInitialDeposit())
                .accountNumber(generateAccountNumber())
                .dailyTransactionLimit(
                        request.getAccountType() == AccountType.SAVINGS
                                ? new BigDecimal("100000") : new BigDecimal("500000"))
                .build();

        Account savedAccount = accountRepo.save(account);
        log.info("Account created: {}", savedAccount.getAccountNumber());

        return AccountResponse.builder()
                .id(savedAccount.getId())
                .accountNumber(savedAccount.getAccountNumber())
                .accountHolderName(savedAccount.getAccountHolderName())
                .email(savedAccount.getEmail())
                .phone(savedAccount.getPhone())
                .accountType(savedAccount.getAccountType())
                .accountStatus(savedAccount.getAccountStatus())
                .balance(savedAccount.getBalance())
                .dailyTransactionLimit(savedAccount.getDailyTransactionLimit())
                .createdAt(savedAccount.getCreatedAt())
                .build();
    }

    //Generate a unique 12-digit account number
    private String generateAccountNumber() {
        String accountNumber;
        do {
            accountNumber = String.format("%012d", secureRandom.nextLong(1_000_000_000_000L));
        } while (accountRepo.existsByAccountNumber(accountNumber));
        return accountNumber;
    }

    public AccountResponse getAccount(String accountNumber) {

        Account account = accountRepo.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("Account not found with account number: " + accountNumber));

        return AccountResponse.builder()
                .id(account.getId())
                .accountNumber(account.getAccountNumber())
                .accountHolderName(account.getAccountHolderName())
                .email(account.getEmail())
                .phone(account.getPhone())
                .accountType(account.getAccountType())
                .accountStatus(account.getAccountStatus())
                .balance(account.getBalance())
                .dailyTransactionLimit(account.getDailyTransactionLimit())
                .createdAt(account.getCreatedAt())
                .build();
    }

    public BigDecimal getAccountBalance(String accountNumber) {
        Account account = accountRepo.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("Account not found with account number: " + accountNumber));

        return account.getBalance();
    }

    public void blockAccount(String accountNumber) {

        log.info("Block account with account number: {}", accountNumber);
        Account account = accountRepo.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("Account not found with account number: " + accountNumber));

        if (account.getAccountStatus() == AccountStatus.BLOCKED) {
            log.info("Account {} is already blocked", accountNumber);
            throw new RuntimeException("Account is already blocked");
        }

        account.setAccountStatus(AccountStatus.BLOCKED);
        accountRepo.save(account);
        log.info("Account {} has been blocked", accountNumber);
    }

    public void deductAmount(String accountNumber, BigDecimal amount) {

        log.info("Deducting amount {} from account number: {}", amount, accountNumber);
        Account account = accountRepo.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("Account not found with account number: " + accountNumber));

        if (account.getAccountStatus() != AccountStatus.ACTIVE) {
            log.info("Cannot deduct amount from account {}. Current status: {}", accountNumber, account.getAccountStatus());
            throw new RuntimeException("Cannot deduct amount from account with status: " + account.getAccountStatus());
        }

        if (account.getBalance().compareTo(amount) < 0) {
            log.info("Insufficient balance in account {}. Current balance: {}, Attempted deduction: {}",
                      accountNumber, account.getBalance(), amount);
            throw new RuntimeException("Insufficient balance");
        }

        account.setBalance(account.getBalance().subtract(amount));
        accountRepo.save(account);
        log.info("Amount {} deducted from account {}. New balance: {}", amount, accountNumber, account.getBalance());
    }

    public void creditAmount(String accountNumber, BigDecimal amount) {

        log.info("Crediting amount {} to account number: {}", amount, accountNumber);
        Account account = accountRepo.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("Account not found with account number: " + accountNumber));

        if (account.getAccountStatus() != AccountStatus.ACTIVE) {
            log.info("Cannot credit amount to account {}. Current status: {}", accountNumber, account.getAccountStatus());
            throw new RuntimeException("Cannot credit amount to account with status: " + account.getAccountStatus());
        }

        account.setBalance(account.getBalance().add(amount));
        accountRepo.save(account);
        log.info("Amount {} credited to account {}. New balance: {}", amount, accountNumber, account.getBalance());
    }


}
