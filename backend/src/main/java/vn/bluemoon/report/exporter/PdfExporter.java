package vn.bluemoon.report.exporter;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import vn.bluemoon.common.exception.BusinessRuleException;

public final class PdfExporter {

    private PdfExporter() {}

    public static byte[] table(String title, List<String> headers, List<List<String>> rows) {
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PdfWriter.getInstance(document, output);
            document.open();
            Font font = unicodeFont(com.lowagie.text.Font.NORMAL);
            Font bold = unicodeFont(com.lowagie.text.Font.BOLD);
            document.add(new Phrase(title, bold));
            document.add(com.lowagie.text.Chunk.NEWLINE);

            PdfPTable table = new PdfPTable(headers.size());
            table.setWidthPercentage(100);
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, bold));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cell);
            }
            for (List<String> values : rows) {
                for (int i = 0; i < headers.size(); i++) {
                    String value = i < values.size() ? values.get(i) : "";
                    table.addCell(new PdfPCell(new Phrase(value == null ? "" : value, font)));
                }
            }
            document.add(table);
            document.close();
            return output.toByteArray();
        } catch (Exception ex) {
            throw new BusinessRuleException("Cannot generate PDF report");
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
    }

    private static Font unicodeFont(int style) {
        try {
            ClassPathResource resource = new ClassPathResource("fonts/NotoSans.ttf");
            byte[] data = resource.getContentAsByteArray();
            BaseFont baseFont = BaseFont.createFont(
                    "NotoSans.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED,
                    true, data, null);
            return new Font(baseFont, 9, style);
        } catch (Exception ex) {
            throw new BusinessRuleException("Embedded Vietnamese font is unavailable");
        }
    }
}
