package vn.bluemoon.billing.dto;

import vn.bluemoon.fee.entity.FeeTypeCode;

public enum UtilityFeeTypeCode {
    ELECTRICITY,
    WATER,
    INTERNET;

    public FeeTypeCode toFeeTypeCode() {
        return FeeTypeCode.valueOf(name());
    }
}
