package com.khqrpay.payment.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("merchant")
public record Merchant(@Id String id, String name, String bakongAccountId, String city) {
}
