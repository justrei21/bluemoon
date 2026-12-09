package vn.bluemoon.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BillingAmountCalculatorTest {

    @Test
    void roundsEachAreaBillToWholeDongUsingHalfUp() {
        BigDecimal amount = BillingAmountCalculator.forArea(
                new BigDecimal("65.01"),
                new BigDecimal("2500.50"));

        assertThat(amount).isEqualByComparingTo("162558.00");
    }

    @Test
    void calculatesParkingBillFromVehicleCountAndUnitPrice() {
        BigDecimal amount = BillingAmountCalculator.forVehicles(
                3,
                new BigDecimal("70000.00"));

        assertThat(amount).isEqualByComparingTo("210000.00");
    }
}
