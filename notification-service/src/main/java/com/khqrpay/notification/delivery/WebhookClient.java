package com.khqrpay.notification.delivery;

import com.khqrpay.common.security.HmacSigner;
import com.khqrpay.notification.config.NotificationProperties.Webhook;
import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Posts a signed JSON webhook. Any non-2xx answer or I/O error is a failed attempt. */
@Component
public class WebhookClient {

    public static final String SIGNATURE_HEADER = "X-KHQR-Signature";
    public static final String EVENT_ID_HEADER = "X-Event-Id";

    private final RestClient http;

    public WebhookClient(RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = builder.requestFactory(factory).build();
    }

    /** @return the HTTP status on success */
    public int send(Webhook webhook, String eventId, String jsonBody) {
        try {
            return http.post()
                    .uri(webhook.url())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(EVENT_ID_HEADER, eventId)
                    .header(SIGNATURE_HEADER, HmacSigner.sign(webhook.secret(), jsonBody))
                    .body(jsonBody)
                    .retrieve()
                    .toBodilessEntity()
                    .getStatusCode()
                    .value();
        } catch (RestClientResponseException e) {
            throw new WebhookFailedException(e.getStatusCode().value(), "merchant answered " + e.getStatusCode().value());
        } catch (RestClientException e) {
            throw new WebhookFailedException(null, e.getMessage());
        }
    }

    public static class WebhookFailedException extends RuntimeException {
        private final Integer status;

        public WebhookFailedException(Integer status, String message) {
            super(message);
            this.status = status;
        }

        public Integer status() {
            return status;
        }
    }
}
