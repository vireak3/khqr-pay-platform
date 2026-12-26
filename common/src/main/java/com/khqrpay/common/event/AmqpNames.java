package com.khqrpay.common.event;

/** RabbitMQ exchange, queue and routing-key names shared by all services. */
public final class AmqpNames {

    /** Topic exchange payment events are published to. */
    public static final String PAYMENTS_EXCHANGE = "payments";
    public static final String PAYMENT_COMPLETED_KEY = "payment.completed";

    /** Settlement: ledger queue and its dead-letter exchange/queue. */
    public static final String SETTLEMENT_QUEUE = "settlement.payment-completed";
    public static final String SETTLEMENT_DLX = "settlement.dlx";
    public static final String SETTLEMENT_DLQ = "settlement.payment-completed.dlq";

    /** Notification: main queue, delayed-retry loop and parking lot. */
    public static final String NOTIFICATION_QUEUE = "notification.payment-completed";
    public static final String NOTIFICATION_RETRY_KEY = "notification.retry";
    public static final String NOTIFICATION_WAIT_EXCHANGE = "notification.wait";
    public static final String NOTIFICATION_WAIT_QUEUE = "notification.wait";
    public static final String NOTIFICATION_PARKING_LOT = "notification.parking-lot";

    private AmqpNames() {
    }
}
