package com.coder_prathamesh.digitalbanking_transactionservice.service;

import com.coder_prathamesh.digitalbanking_transactionservice.client.AccountServiceClient;
import com.coder_prathamesh.digitalbanking_transactionservice.dto.TransactionRequest;
import com.coder_prathamesh.digitalbanking_transactionservice.dto.TransactionResponse;
import com.coder_prathamesh.digitalbanking_transactionservice.entity.Transaction;
import com.coder_prathamesh.digitalbanking_transactionservice.entity.TransactionStatus;
import com.coder_prathamesh.digitalbanking_transactionservice.entity.TransactionType;
import com.coder_prathamesh.digitalbanking_transactionservice.event.TransactionCompletedEvent;
import com.coder_prathamesh.digitalbanking_transactionservice.event.TransactionInitiatedEvent;
import com.coder_prathamesh.digitalbanking_transactionservice.repo.TransactionRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepo transactionRepo;
    private final AccountServiceClient accountServiceClient;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final RedisTemplate<String, String> redisTemplate;

    private static final String TRANSACTION_INITIATED_TOPIC = "transaction.initiated";
    private static final String TRANSACTION_COMPLETED_TOPIC = "transaction_completed";
    private static final String TRANSACTION_REFUNDED_TOPIC = "transaction.refunded";
    private static final String FRAUD_DETECTED_TOPIC = "fraud_detected";

    public TransactionResponse transfer(TransactionRequest transactionRequest) {

        //SAGA STEP 1: Deduct amount from sender's account
        log.info("SAGA START: Initiating transfer from account {} to account {} for amount {}",
                transactionRequest.getSenderAccountNumber(),
                transactionRequest.getReceiverAccountNumber(),
                transactionRequest.getAmount());

        accountServiceClient.deductAmount(
                transactionRequest.getSenderAccountNumber(),
                transactionRequest.getAmount()
        );

        Transaction transaction = Transaction.builder()
                .senderAccountNumber(transactionRequest.getSenderAccountNumber())
                .receiverAccountNumber(transactionRequest.getReceiverAccountNumber())
                .amount(transactionRequest.getAmount())
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.PROCESSING)
                .description(transactionRequest.getDescription())
                .referenceNumber(UUID.randomUUID().toString())
                .build();

        Transaction savedTransaction = transactionRepo.save(transaction);
        log.info("Saved transaction {}", savedTransaction.getId());

        //SAGA STEP 2: publish for fraud check
        TransactionInitiatedEvent event = TransactionInitiatedEvent.builder()
                .transactionId(savedTransaction.getId())
                .senderAccountNumber(savedTransaction.getSenderAccountNumber())
                .receiverAccountNumber(savedTransaction.getReceiverAccountNumber())
                .amount(savedTransaction.getAmount())
                .description(savedTransaction.getDescription())
                .build();

        kafkaTemplate.send(TRANSACTION_INITIATED_TOPIC, savedTransaction.getId(), event);
        log.info("SAGA STEP 2: Published transaction initiated event for transactionId: {}", savedTransaction.getId());

        return mapToResponse(savedTransaction);
    }

    private TransactionResponse mapToResponse(Transaction transaction) {
        return TransactionResponse.builder()
                .id(transaction.getId())
                .senderAccountNumber(transaction.getSenderAccountNumber())
                .receiverAccountNumber(transaction.getReceiverAccountNumber())
                .amount(transaction.getAmount())
                .type(transaction.getType())
                .status(transaction.getStatus())
                .description(transaction.getDescription())
                .failureReason(transaction.getFailureReason())
                .referenceNumber(transaction.getReferenceNumber())
                .createdAt(transaction.getCreatedAt())
                .completedAt(transaction.getCompletedAt())
                .build();
    }

    public TransactionResponse getTransaction(String transactionId) {
        Transaction transaction = transactionRepo.findById(transactionId).orElseThrow(() ->
                new RuntimeException("Transaction not found" + transactionId));

        return mapToResponse(transaction);
    }

    public List<TransactionResponse> getTransactionHistory(String accountNumber) {

        return transactionRepo.findBySenderAccountNumberOrderByCreatedAtDesc(accountNumber)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public TransactionResponse verifyOtp(String transactionId, String otp) {
        log.info("OTP verification for the transaction: {}", transactionId);

        Transaction transaction = transactionRepo.findById(transactionId).orElseThrow(() ->
                new RuntimeException("Transaction not found" + transactionId));

        String otpKey = "verification:otp" + transactionId;
        String storedOtp = redisTemplate.opsForValue().get(otpKey);

        if (storedOtp == null) {
            log.warn("OTP expired for transaction: {}", transactionId);
            compensateTransaction(transaction, "OTP expired - Transaction cancelled. Amount refunded");
            return mapToResponse(transaction);
        }

        if (!storedOtp.equals(otp)) {
            //block account and refund
            log.warn("Incorrect OTP - Blocking account and Refunding: {}", transactionId);
            redisTemplate.delete(otpKey);
            blockAccountAndCompensate(transaction, "Incorrect OTP entered - transaction cancelled." +
                    " Account blocked for security");

            return mapToResponse(transaction);
        }

        //correct otp complete transaction
        log.info("OTP verified - completing transaction: {}", transactionId);
        redisTemplate.delete(otpKey);
        completeTransaction(transaction);

        return mapToResponse(transaction);
    }

    private void compensateTransaction(Transaction transaction, String reason) {
        log.info("SAGA COMPENSATION - refunding: {} amount: {}",
                transaction.getSenderAccountNumber(), transaction.getAmount());

        //credit money back to sender synchronously
        accountServiceClient.creditAmount(transaction.getSenderAccountNumber(), transaction.getAmount());
        transaction.setStatus(TransactionStatus.FLAGGED);
        transaction.setFailureReason(reason + " - SAGA Compensation executed, amount refunded at "
                + LocalDateTime.now());
        transactionRepo.save(transaction);

        //publish refund event - notification service will alert user
        Map<String, Object> refundEvent = new HashMap<>();
        refundEvent.put("transactionId", transaction.getId());
        refundEvent.put("senderAccountNumber", transaction.getSenderAccountNumber());
        refundEvent.put("amount", transaction.getAmount());
        refundEvent.put("reason", reason);

        kafkaTemplate.send(TRANSACTION_REFUNDED_TOPIC, transaction.getId(), refundEvent);

        log.info("SAGA COMPENSATION COMPLETE - {} refunded to {}",
                transaction.getAmount(), transaction.getSenderAccountNumber());

    }

    private void blockAccountAndCompensate(Transaction transaction, String reason) {
        //publish fraud.detected -> Account service will block account
        Map<String, Object> fraudEvent = new HashMap<>();
        fraudEvent.put("transactionId", transaction.getId());
        fraudEvent.put("senderAccountNumber", transaction.getSenderAccountNumber());
        fraudEvent.put("reason", reason);

        kafkaTemplate.send(FRAUD_DETECTED_TOPIC, transaction.getSenderAccountNumber(), fraudEvent);
        log.warn("fraud.detected published - account: {} will be blocked, kindly contact to the bank",
                transaction.getSenderAccountNumber());

        //SAGA Compensation - refund sender
        compensateTransaction(transaction, reason);
    }

    private void completeTransaction(Transaction transaction) {
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(LocalDateTime.now());
        transactionRepo.save(transaction);

        TransactionCompletedEvent completedEvent = TransactionCompletedEvent.builder()
                .transactionId(transaction.getId())
                .senderAccountNumber(transaction.getSenderAccountNumber())
                .receiverAccountNumber(transaction.getReceiverAccountNumber())
                .amount(transaction.getAmount())
                .description(transaction.getDescription())
                .build();

        kafkaTemplate.send(TRANSACTION_COMPLETED_TOPIC, transaction.getId(), completedEvent);
        log.info("SAGA COMPENSATION COMPLETE - {} completed", transaction.getId());
    }

    public void processCleanResult(String transactionId) {

        Transaction transaction = transactionRepo.findById(transactionId).orElseThrow(() ->
                new RuntimeException("Transaction not found" + transactionId));

        if (transaction.getStatus() != TransactionStatus.PROCESSING) {
            log.warn("Transaction {} Not PROCESSING - SKIPPING", transactionId);
            return;
        }
        completeTransaction(transaction);
    }












}
