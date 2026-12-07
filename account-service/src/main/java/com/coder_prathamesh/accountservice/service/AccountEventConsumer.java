package com.coder_prathamesh.accountservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class AccountEventConsumer {

        private final AccountService accountService;

        @KafkaListener(topics = "transaction_completed")
        public void consumeTransactionCompleted(
                @Payload Map<String, Object> payload
                ) {

            try {
                String receiverAccountNumber = (String) payload.get("receiverAccountNumber");
                BigDecimal amount = new BigDecimal(payload.get("amount").toString());
                log.info("Crediting account {} with amount {}", receiverAccountNumber, amount);
                accountService.creditAmount(receiverAccountNumber, amount);
            } catch (Exception e) {
                log.error("Error processing transaction completed event: {}", e.getMessage());
            }
        }

        @KafkaListener(topics = "fraud_detected")
        public void consumeFraudDetected(
                @Payload Map<String, Object> payload
        ) {
            try {
                String accountNumber = (String) payload.get("accountNumber");
                log.info("Blocking account {} due to fraud detection", accountNumber);
                accountService.blockAccount(accountNumber);
            } catch (Exception e) {
                log.error("Error processing fraud detected event: {}", e.getMessage());
            }
        }
}
