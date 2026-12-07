package com.coder_prathamesh.digitalbankingpaymentservice.controller;

import com.coder_prathamesh.digitalbankingpaymentservice.dto.CreatePaymentRequest;
import com.coder_prathamesh.digitalbankingpaymentservice.dto.PaymentOrderResponse;
import com.coder_prathamesh.digitalbankingpaymentservice.service.PaymentService;
import com.razorpay.RazorpayException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("api/v1/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("create-payment-order")
    public ResponseEntity<PaymentOrderResponse> createOrderPayment(
            @Valid @RequestBody CreatePaymentRequest request) throws RazorpayException {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createPaymentOrder(request));
    }

    //razorpay webhook endpoint
    @PostMapping("/webhook")
    public ResponseEntity<String> handleWebhook(@RequestBody Map<String, Object> payload) {
        paymentService.handleWebhook(payload);
        return ResponseEntity.ok("Webhook processed");
    }
}
