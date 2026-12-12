package vn.bluemoon.fee.dto;

import vn.bluemoon.fee.entity.FeeTypeCode;

public record FeeTypeResponse(
        Long id,
        FeeTypeCode code,
        String name) {
}
