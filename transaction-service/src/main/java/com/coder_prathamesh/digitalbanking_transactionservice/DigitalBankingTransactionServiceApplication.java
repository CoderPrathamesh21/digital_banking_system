package com.coder_prathamesh.digitalbanking_transactionservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class DigitalBankingTransactionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DigitalBankingTransactionServiceApplication.class, args);
    }

}
