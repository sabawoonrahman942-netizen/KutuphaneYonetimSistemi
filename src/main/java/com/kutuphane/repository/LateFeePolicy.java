package com.kutuphane.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;

@FunctionalInterface
public interface LateFeePolicy {
    double calculate(int days, double rate);

    static LateFeePolicy daily() {
        return (days, rate) -> BigDecimal.valueOf(rate).multiply(BigDecimal.valueOf(Math.max(0, days)))
                .setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}