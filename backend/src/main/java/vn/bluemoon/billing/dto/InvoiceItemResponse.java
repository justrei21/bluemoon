package vn.bluemoon.billing.dto;

import java.math.BigDecimal;
import vn.bluemoon.fee.entity.FeeTypeCode;

public record InvoiceItemResponse(
        Long id,
        Long billId,
        FeeTypeCode feeTypeCode,
        BigDecimal amount,
        BigDecimal unitPrice,
        BigDecimal area,
        Integer vehicleCount,
        boolean active
) {}
