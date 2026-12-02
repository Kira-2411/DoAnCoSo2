package com.akashi.cinema.service;

import com.akashi.cinema.entity.Promotion;
import com.akashi.cinema.enums.DiscountType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class PricingService {

    /**
     * BR-PRC-01: Giá 1 ghế = base_price * price_multiplier, làm tròn HALF_UP đến đồng (số nguyên VNĐ).
     */
    public long calculateSeatPrice(Long basePrice, BigDecimal priceMultiplier) {
        long base = basePrice != null ? basePrice : 0L;
        BigDecimal mult = priceMultiplier != null ? priceMultiplier : BigDecimal.ONE;
        return BigDecimal.valueOf(base)
                .multiply(mult)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
    }

    /**
     * BR-PROMO-02:
     * - PERCENT: floor(subtotal * discount_value / 100)
     * - FIXED: min(discount_value, subtotal)
     */
    public long calculateDiscount(Promotion promotion, long subtotal) {
        if (promotion == null || subtotal <= 0) {
            return 0L;
        }
        long val = promotion.getDiscountValue() != null ? promotion.getDiscountValue() : 0L;
        if (promotion.getDiscountType() == DiscountType.PERCENT) {
            return (subtotal * val) / 100L;
        }
        return Math.min(val, subtotal);
    }

    /**
     * BR-PRC-04: total_price = max(0, subtotal - discount_amount).
     */
    public long calculateTotalPrice(long subtotal, long discountAmount) {
        return Math.max(0L, subtotal - Math.max(0L, discountAmount));
    }
}
