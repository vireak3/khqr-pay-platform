package com.khqrpay.notification.delivery;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.springframework.stereotype.Component;

/** The last 200 delivery attempts, newest first, for the dashboard. In memory on purpose. */
@Component
public class DeliveryLog {

    public enum Outcome { DELIVERED, RETRY_SCHEDULED, PARKED, SKIPPED }

    public record Entry(Instant at, String eventId, String merchantId, String transactionRef,
                        BigDecimal amount, String currency, int attempt, Outcome outcome,
                        Integer httpStatus, String detail) {
    }

    private static final int MAX = 200;
    private final Deque<Entry> entries = new ArrayDeque<>();

    public synchronized void add(Entry entry) {
        entries.addFirst(entry);
        while (entries.size() > MAX) {
            entries.removeLast();
        }
    }

    public synchronized List<Entry> recent() {
        return new ArrayList<>(entries);
    }
}
