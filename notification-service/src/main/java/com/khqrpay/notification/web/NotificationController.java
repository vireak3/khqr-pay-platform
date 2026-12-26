package com.khqrpay.notification.web;

import com.khqrpay.notification.delivery.DeliveryLog;
import com.khqrpay.notification.delivery.DeliveryLog.Entry;
import com.khqrpay.notification.delivery.ParkingLot;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final DeliveryLog deliveryLog;
    private final ParkingLot parkingLot;

    public NotificationController(DeliveryLog deliveryLog, ParkingLot parkingLot) {
        this.deliveryLog = deliveryLog;
        this.parkingLot = parkingLot;
    }

    @GetMapping("/deliveries")
    public List<Entry> deliveries() {
        return deliveryLog.recent();
    }

    @GetMapping("/parking-lot")
    public Map<String, Integer> parkingLot() {
        return Map.of("messages", parkingLot.size());
    }

    @PostMapping("/parking-lot/replay")
    public Map<String, Integer> replay() {
        return Map.of("replayed", parkingLot.replayAll());
    }
}
