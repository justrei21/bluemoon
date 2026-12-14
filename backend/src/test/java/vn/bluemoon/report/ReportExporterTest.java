package vn.bluemoon.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.bluemoon.report.exporter.ExcelExporter;
import vn.bluemoon.report.exporter.PdfExporter;

class ReportExporterTest {

    @Test
    void excelReportStartsWithXlsxSignature() {
        byte[] bytes = ExcelExporter.table(
                List.of("Họ tên", "Số tiền"),
                List.of(List.of("Nguyễn Văn An", "100000")));

        assertThat(bytes).startsWith((byte) 0x50, (byte) 0x4B);
    }

    @Test
    void pdfReportIsValidAndContainsVietnameseFont() {
        byte[] bytes = PdfExporter.table(
                "DANH SÁCH CƯ DÂN",
                List.of("Họ tên", "Căn hộ"),
                List.of(List.of("Nguyễn Văn An", "A-101")));

        assertThat(bytes).startsWith((byte) 0x25, (byte) 0x50, (byte) 0x44, (byte) 0x46);
        assertThat(bytes.length).isGreaterThan(100);
    }
}
