package vn.bluemoon.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class BillingAmountCalculator {

    private BillingAmountCalculator() {
    }

    static BigDecimal forArea(BigDecimal area, BigDecimal unitPrice) {
        return round(area.multiply(unitPrice));
    }

    static BigDecimal forVehicles(int count, BigDecimal unitPrice) {
        return round(unitPrice.multiply(BigDecimal.valueOf(count)));
    }

    private static BigDecimal round(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.HALF_UP).setScale(2, RoundingMode.UNNECESSARY);
    }
}
