package com.coder_prathamesh.digitalbankingpaymentservice.service;

import com.coder_prathamesh.digitalbankingpaymentservice.dto.CreatePaymentRequest;
import com.coder_prathamesh.digitalbankingpaymentservice.dto.PaymentOrderResponse;
import com.coder_prathamesh.digitalbankingpaymentservice.entity.Payment;
import com.coder_prathamesh.digitalbankingpaymentservice.entity.PaymentStatus;
import com.coder_prathamesh.digitalbankingpaymentservice.repo.PaymentRepo;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepo paymentRepo;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String PAYMENT_COMPLETED_TOPIC = "payment.completed";
    private static final String PAYMENT_FAILED_TOPIC = "payment.failed";

    @Value("${razorpay.key.id}")
    private String razorPayKey;

    @Value("${razorpay.secret.key}")
    private String razorPaySecret;

    /**
     * Create razorpay payment order
     * FLOW:-
     *  1.Create order in razorpay
     *  2.Save payment record in db
     *  3.Return order details to frontend
     *  4.Frontend shows razorpay checkout
     *  5.User pays
     *  6.Razorpay calls checkout
     *
     * @param createPaymentRequest
     * @return
     */
    public PaymentOrderResponse createPaymentOrder(CreatePaymentRequest createPaymentRequest) throws RazorpayException {
        log.info("Create payment order for account: {} amount: {}",
                createPaymentRequest.getAccountNumber(), createPaymentRequest.getAmount());

        RazorpayClient razorpayClient = new RazorpayClient(razorPayKey, razorPaySecret);

        int convertedAmount = createPaymentRequest.getAmount()
                                .multiply(BigDecimal.valueOf(100)).intValue();

        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", convertedAmount);
        orderRequest.put("currency", "INR");
        orderRequest.put("receipt", "rcpt_" +
                System.currentTimeMillis() + UUID.randomUUID().toString()
                                                .replace("-", "").substring(0,10));


        Order razorpayOrder = razorpayClient.orders.create(orderRequest);
        log.info("Razorpay order created: {}", razorpayOrder.get("id").toString());

        //save payment record
        Payment payment = new Payment();
        payment.setRazorpayOrderId(razorpayOrder.get("id").toString());
        payment.setAccountNumber(createPaymentRequest.getAccountNumber());
        payment.setAmount(createPaymentRequest.getAmount());
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.CREATED);
        payment.setDescription(createPaymentRequest.getDescription());

        Payment savedPayment = paymentRepo.save(payment);

        return new PaymentOrderResponse(
                savedPayment.getId(),
                razorpayOrder.get("id").toString(),
                createPaymentRequest.getAmount(),
                "INR",
                "CREATED",
                razorPayKey
        );
    }

    public void handleWebhook(Map<String, Object> payload) {
        log.info("Received Razorpay Webhook: {}", payload.get("event"));

        String event = payload.get("event").toString();

        if ("payment.captured".equals(event)) {
            handlePaymentSuccess(payload);
        }
        else if ("payment.failed".equals(event)) {
            handlePaymentFailure(payload);
        }
    }

    public void handlePaymentSuccess(Map<String, Object> payload) {
        try {
            Map<String, Object> paymentData = extractPaymentData(payload);
            String orderId = (String) paymentData.get("order_id");
            String paymentId = (String) paymentData.get("id");

            Payment payment = paymentRepo.findByRazorpayOrderId(orderId).orElseThrow(() ->
                    new RuntimeException("Payment not found for order: {}" + orderId));

            payment.setRazorpayPaymentId(orderId);
            payment.setStatus(PaymentStatus.COMPLETED);
            paymentRepo.save(payment);

            //publish payment completed event
            Map<String, Object> event = new HashMap<>();
            event.put("paymentId", payment.getId());
            event.put("accountNumber", payment.getAccountNumber());
            event.put("amount", payment.getAmount());
            event.put("razorpayPaymentId", paymentId);

            kafkaTemplate.send(PAYMENT_COMPLETED_TOPIC, payment.getId(), event);
            log.info("Payment completed: {}", payment.getId());

        } catch (Exception e) {
            log.error("Error handling payment success: {}", e.getMessage());
        }
    }

    public void handlePaymentFailure(Map<String, Object> payload) {
        try {
            Map<String, Object> paymentData = extractPaymentData(payload);
            String orderId = (String) paymentData.get("order_id");

            Payment payment = paymentRepo.findByRazorpayOrderId(orderId).orElseThrow(() ->
                    new RuntimeException("Payment not found for order: {}" + orderId));

            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Payment failed via Razorpay");
            paymentRepo.save(payment);

            Map<String, Object> event = new HashMap<>();
            event.put("paymentId", payment.getId());
            event.put("accountNumber", payment.getAccountNumber());
            event.put("amount", payment.getAmount());
            event.put("reason", "Payment failed via Razorpay");

            kafkaTemplate.send(PAYMENT_FAILED_TOPIC, payment.getId(), event);
            log.info("Payment failed: {}", payment.getId());

        } catch (Exception e) {
            log.error("Error handling payment failure: {}", e.getMessage());
        }
    }

    private Map<String, Object> extractPaymentData(Map<String, Object> payload) {
        Map<String, Object> entity = (Map<String, Object>) payload.get("payload");
        Map<String, Object> paymentWrapper = (Map<String, Object>) entity.get("payment");

        return (Map<String, Object>) paymentWrapper.get("entity");
    }



}
