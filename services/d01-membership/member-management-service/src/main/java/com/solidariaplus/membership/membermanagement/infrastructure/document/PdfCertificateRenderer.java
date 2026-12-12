package com.solidariaplus.membership.membermanagement.infrastructure.document;

import com.solidariaplus.membership.membermanagement.domain.model.CertificateData;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateRenderer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.encoding.WinAnsiEncoding;
import org.springframework.stereotype.Component;

/**
 * One-page certificate in Spanish, the language of the members. The wording follows RN-01-11: the
 * certificate evidences accumulated contributions and never presents the holder as owner of capital.
 */
@Component
public class PdfCertificateRenderer implements CertificateRenderer {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-EC"));
    private static final float MARGIN = 72;

    @Override
    public byte[] render(CertificateData data) {
        PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument document = new PDDocument();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                float top = page.getMediaBox().getHeight() - MARGIN;
                line(content, bold, 16, top, "Solidaria+");
                line(content, bold, 14, top - 36, "Certificado de aportaciones acumuladas");
                line(content, regular, 12, top - 72, "Certificado N.\u00ba " + data.certificateNumber());
                line(content, regular, 12, top - 96, "Titular: " + printable(data.holderName()));
                line(content, regular, 12, top - 114, "Socio N.\u00ba " + data.memberNumber());
                line(content, regular, 12, top - 132, "Fecha de emisi\u00f3n: " + DATE.format(data.issuedOn()));
                float y = top - 174;
                for (String text : List.of(
                        "Este certificado evidencia las aportaciones acumuladas del titular.",
                        "Las aportaciones se realizan como ahorro y no constituyen capital social.")) {
                    line(content, regular, 11, y, text);
                    y -= 18;
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("The certificate could not be rendered", e);
        }
    }

    private static void line(PDPageContentStream content, PDFont font, int size, float y, String text)
            throws IOException {
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(MARGIN, y);
        content.showText(text);
        content.endText();
    }

    /** The standard fonts cover WinAnsi; any other character of a name is shown as '?'. */
    private static String printable(String text) {
        StringBuilder result = new StringBuilder(text.length());
        text.codePoints()
                .forEach(point -> result.append(
                        WinAnsiEncoding.INSTANCE.contains((char) point) && point <= 0xFFFF ? (char) point : '?'));
        return result.toString();
    }
}
