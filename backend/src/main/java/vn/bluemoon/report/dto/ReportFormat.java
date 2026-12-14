package vn.bluemoon.report.dto;

public enum ReportFormat {
    xlsx,
    pdf;

    public static ReportFormat parse(String value) {
        if (value == null) {
            throw new vn.bluemoon.common.exception.BusinessRuleException("format is required");
        }
        try {
            return valueOf(value.trim().toLowerCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new vn.bluemoon.common.exception.BusinessRuleException(
                    "format must be xlsx or pdf");
        }
    }
}
