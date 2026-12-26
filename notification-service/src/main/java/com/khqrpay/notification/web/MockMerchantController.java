package com.khqrpay.notification.web;

import com.khqrpay.common.security.HmacSigner;
import com.khqrpay.notification.config.NotificationProperties;
import com.khqrpay.notification.config.NotificationProperties.Webhook;
import com.khqrpay.notification.delivery.WebhookClient;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stand-in for merchants' own backends, so the demo has somewhere to deliver to. It checks the
 * signature like a real merchant should, then behaves as configured: ok, flaky (fails the
 * first two attempts of each event) or down (always fails).
 * Not routed through the gateway.
 */
@RestController
public class MockMerchantController {

    private static final Logger log = LoggerFactory.getLogger(MockMerchantController.class);

    private final NotificationProperties props;
    private final MockMerchantBehaviors behaviors;
    private final Map<String, Integer> attemptsByEvent = new ConcurrentHashMap<>();

    public MockMerchantController(NotificationProperties props, MockMerchantBehaviors behaviors) {
        this.props = props;
        this.behaviors = behaviors;
    }

    @PostMapping("/mock-merchant/{merchantId}/webhook")
    public ResponseEntity<String> receive(@PathVariable String merchantId,
                                          @RequestHeader(WebhookClient.SIGNATURE_HEADER) String signature,
                                          @RequestHeader(WebhookClient.EVENT_ID_HEADER) String eventId,
                                          @RequestBody String body) {
        Webhook webhook = props.merchants().get(merchantId);
        if (webhook == null || !HmacSigner.verify(webhook.secret(), body, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("bad signature");
        }
        String behavior = behaviors.behaviors().getOrDefault(merchantId, "ok");
        int attempt = attemptsByEvent.merge(eventId, 1, Integer::sum);
        boolean fail = switch (behavior) {
            case "down" -> true;
            case "flaky" -> attempt <= 2;
            default -> false;
        };
        log.info("mock merchant {} ({}) got event {} attempt {} -> {}", merchantId, behavior, eventId, attempt,
                fail ? 503 : 200);
        return fail
                ? ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("try again later")
                : ResponseEntity.ok("received");
    }

    @ConfigurationProperties("mock-merchant")
    public record MockMerchantBehaviors(Map<String, String> behaviors) {
        public Map<String, String> behaviors() {
            return behaviors == null ? Map.of() : behaviors;
        }
    }
}
