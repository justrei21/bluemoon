package vn.bluemoon.billing.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UtilityBillSingleRequestTest {

    @Test
    void deserializesTheFlatSingleBillContract() throws Exception {
        var objectMapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .build();
        String json = """
                {
                  "year": 2028,
                  "month": 2,
                  "dueDate": "2028-02-20",
                  "apartmentCode": "T06-01",
                  "feeTypeCode": "WATER",
                  "amount": 125000.00,
                  "usageQuantity": 12.50,
                  "providerNoticeCode": "WATER-2028-02"
                }
                """;

        UtilityBillSingleRequest request = objectMapper.readValue(json, UtilityBillSingleRequest.class);

        assertThat(request.apartmentCode()).isEqualTo("T06-01");
        assertThat(request.feeTypeCode()).isEqualTo(UtilityFeeTypeCode.WATER);
        assertThat(request.amount()).isEqualByComparingTo(new BigDecimal("125000.00"));
        assertThat(request.usageQuantity()).isEqualByComparingTo(new BigDecimal("12.50"));
        assertThat(request.providerNoticeCode()).isEqualTo("WATER-2028-02");
    }
}
