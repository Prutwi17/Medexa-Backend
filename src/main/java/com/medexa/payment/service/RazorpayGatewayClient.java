package com.medexa.payment.service;

import com.medexa.checkout.config.RazorpayProperties;
import com.medexa.common.exception.BadRequestException;
import com.medexa.common.exception.BusinessRuleException;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class RazorpayGatewayClient {

    private static final String RAZORPAY_API_BASE = "https://api.razorpay.com/v1";
    private static final Pattern SAFE_GATEWAY_ID = Pattern.compile("^[A-Za-z0-9_]{6,80}$");

    private final RazorpayProperties razorpayProperties;
    private final ObjectMapper objectMapper;
    private final Environment environment;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public record GatewayOrderResult(String orderId, long amountPaise, String currency, boolean remoteCreated) {
    }

    public record GatewayPaymentSnapshot(
            String paymentId,
            String orderId,
            String status,
            long amountPaise,
            String currency,
            String errorCode,
            String errorDescription
    ) {
    }

    public record GatewayRefundResult(String refundId, String status, long amountPaise) {
    }

    @PostConstruct
    void validateProdConfiguration() {
        if (environment.acceptsProfiles(Profiles.of("prod")) && !isLiveGatewayConfigured()) {
            throw new IllegalStateException(
                    "Razorpay live/test credentials must be configured when running with the 'prod' profile."
            );
        }
    }

    public boolean isLiveGatewayConfigured() {
        String keyId = razorpayProperties.getKeyId();
        String keySecret = razorpayProperties.getKeySecret();
        return keyId != null && !keyId.isBlank()
                && keySecret != null && !keySecret.isBlank()
                && !"rzp_test_medexa_local".equals(keyId)
                && !"your_razorpay_key_id".equals(keyId);
    }

    public GatewayOrderResult createOrder(String receipt, long amountPaise, String currency) {
        if (!isLiveGatewayConfigured()) {
            return new GatewayOrderResult("rzp_ord_" + receipt.toLowerCase(), amountPaise, currency, false);
        }

        try {
            String body = objectMapper.writeValueAsString(java.util.Map.of(
                    "amount", amountPaise,
                    "currency", currency,
                    "receipt", receipt,
                    "payment_capture", 1
            ));
            HttpResponse<String> response = sendRequest("POST", "/orders", body);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Razorpay order creation failed ({}): {}", response.statusCode(), response.body());
                throw new BusinessRuleException("Unable to initialize payment order with Razorpay.");
            }
            JsonNode json = objectMapper.readTree(response.body());
            return new GatewayOrderResult(
                    json.path("id").asText(),
                    json.path("amount").asLong(amountPaise),
                    json.path("currency").asText(currency),
                    true
            );
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Razorpay order creation communication error: {}", ex.getMessage());
            throw new BusinessRuleException("Payment gateway is temporarily unreachable. Retry checkout preparation.");
        }
    }

    public GatewayPaymentSnapshot fetchPayment(String razorpayPaymentId) {
        String safeId = validateGatewayId(razorpayPaymentId, "Razorpay payment ID");
        if (!isLiveGatewayConfigured()) {
            return new GatewayPaymentSnapshot(safeId, null, "captured", 0L, "INR", null, null);
        }

        try {
            HttpResponse<String> response = sendRequest("GET", "/payments/" + safeId, null);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Razorpay fetch payment {} returned HTTP {}", safeId, response.statusCode());
                throw new BusinessRuleException("Could not verify payment status from Razorpay gateway.");
            }
            JsonNode json = objectMapper.readTree(response.body());
            return toPaymentSnapshot(json);
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Unable to query Razorpay payment verification API.");
        }
    }

    public GatewayPaymentSnapshot fetchLatestPaymentForOrder(String razorpayOrderId) {
        String safeOrderId = validateGatewayId(razorpayOrderId, "Razorpay order ID");
        if (!isLiveGatewayConfigured()) {
            return null;
        }

        try {
            HttpResponse<String> response = sendRequest("GET", "/orders/" + safeOrderId + "/payments", null);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return null;
            }
            JsonNode items = objectMapper.readTree(response.body()).path("items");
            if (!items.isArray() || items.isEmpty()) {
                return null;
            }
            JsonNode chosen = items.get(items.size() - 1);
            for (JsonNode candidate : items) {
                if ("captured".equalsIgnoreCase(candidate.path("status").asText())) {
                    chosen = candidate;
                    break;
                }
            }
            return toPaymentSnapshot(chosen);
        } catch (Exception ex) {
            log.warn("Unable to inspect Razorpay order payments for {}: {}", safeOrderId, ex.getMessage());
            return null;
        }
    }

    public GatewayRefundResult createRefund(
            String razorpayPaymentId,
            long amountPaise,
            String refundReference,
            String reason) {
        String safePaymentId = validateGatewayId(razorpayPaymentId, "Razorpay payment ID");
        if (!isLiveGatewayConfigured()) {
            return new GatewayRefundResult("rfnd_" + refundReference.toLowerCase(), "processed", amountPaise);
        }

        try {
            String body = objectMapper.writeValueAsString(java.util.Map.of(
                    "amount", amountPaise,
                    "speed", "normal",
                    "receipt", refundReference,
                    "notes", java.util.Map.of("reason", reason != null ? reason : "Order refund")
            ));
            HttpResponse<String> response = sendRequest(
                    "POST",
                    "/payments/" + safePaymentId + "/refund",
                    body
            );
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Razorpay refund creation failed ({}): {}", response.statusCode(), response.body());
                throw new BusinessRuleException("Razorpay refund processing failed: HTTP " + response.statusCode());
            }
            JsonNode json = objectMapper.readTree(response.body());
            return new GatewayRefundResult(
                    json.path("id").asText(),
                    json.path("status").asText("processed"),
                    json.path("amount").asLong(amountPaise)
            );
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Unable to reach Razorpay refund gateway API.");
        }
    }

    private String validateGatewayId(String id, String label) {
        if (id == null || !SAFE_GATEWAY_ID.matcher(id.trim()).matches()) {
            throw new BadRequestException("Invalid " + label + " format.");
        }
        return id.trim();
    }

    private GatewayPaymentSnapshot toPaymentSnapshot(JsonNode json) {
        return new GatewayPaymentSnapshot(
                json.path("id").asText(null),
                json.path("order_id").asText(null),
                json.path("status").asText(null),
                json.path("amount").asLong(0L),
                json.path("currency").asText(null),
                json.path("error_code").asText(null),
                json.path("error_description").asText(null)
        );
    }

    private HttpResponse<String> sendRequest(String method, String path, String jsonBody) throws Exception {
        String auth = Base64.getEncoder().encodeToString(
                (razorpayProperties.getKeyId() + ":" + razorpayProperties.getKeySecret())
                        .getBytes(StandardCharsets.UTF_8)
        );
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(RAZORPAY_API_BASE + path))
                .timeout(Duration.ofSeconds(8))
                .header("Authorization", "Basic " + auth)
                .header("Content-Type", "application/json");
        if ("POST".equals(method)) {
            builder.POST(HttpRequest.BodyPublishers.ofString(jsonBody != null ? jsonBody : "{}"));
        } else {
            builder.GET();
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
