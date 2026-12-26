package com.khqrpay.payment.repo;

import com.khqrpay.payment.domain.Merchant;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface MerchantRepository extends ReactiveCrudRepository<Merchant, String> {
}
