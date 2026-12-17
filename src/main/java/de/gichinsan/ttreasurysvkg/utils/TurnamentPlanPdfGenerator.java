package de.gichinsan.ttreasurysvkg.utils;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageData;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.event.AbstractPdfDocumentEvent;
import com.itextpdf.kernel.pdf.event.AbstractPdfDocumentEventHandler;
import com.itextpdf.kernel.pdf.event.PdfDocumentEvent;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import de.gichinsan.ttreasurysvkg.utils.RoundRobinPlanner.Match;
import de.gichinsan.ttreasurysvkg.utils.RoundRobinPlanner.Plan;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

public final class TurnamentPlanPdfGenerator {

    private static final float LOGO_WIDTH = 48;
    private static final float LOGO_HEIGHT = 32;
    private static final float PAGE_MARGIN = 36;

    private TurnamentPlanPdfGenerator() {
    }

    public static byte[] generate(Plan plan, byte[] logoBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(output);
        PdfDocument pdfDocument = new PdfDocument(writer);
        Document document = new Document(pdfDocument, PageSize.A4);
        document.setMargins(76, PAGE_MARGIN, PAGE_MARGIN, PAGE_MARGIN);

        ImageData logo = ImageDataFactory.create(logoBytes);
        pdfDocument.addEventHandler(PdfDocumentEvent.END_PAGE, new AbstractPdfDocumentEventHandler() {
            @Override
            protected void onAcceptedEvent(AbstractPdfDocumentEvent event) {
                PdfDocumentEvent documentEvent = (PdfDocumentEvent) event;
                Rectangle pageSize = documentEvent.getPage().getPageSize();
                float logoY = pageSize.getTop() - LOGO_HEIGHT - 16;
                PdfCanvas canvas = new PdfCanvas(documentEvent.getPage());
                canvas.addImageFittedIntoRectangle(logo,
                        new Rectangle(PAGE_MARGIN, logoY, LOGO_WIDTH, LOGO_HEIGHT), false);
                canvas.addImageFittedIntoRectangle(logo,
                        new Rectangle(pageSize.getRight() - PAGE_MARGIN - LOGO_WIDTH,
                                logoY, LOGO_WIDTH, LOGO_HEIGHT), false);
            }
        });

        PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        document.add(new Paragraph("Turnierplan").setFont(boldFont).setFontSize(16));

        Table table = new Table(new float[]{0.7f, 0.8f, 1, 1, 3, 3, 1})
                .useAllAvailableWidth()
                .setFontSize(8);
        table.addHeaderCell("Feld");
        table.addHeaderCell("Runde");
        table.addHeaderCell("Startzeit");
        table.addHeaderCell("Endzeit");
        table.addHeaderCell("Team 1");
        table.addHeaderCell("Team 2");
        table.addHeaderCell("Ergebnis");

        for (Match match : plan.matches()) {
            table.addCell(String.valueOf(match.field()));
            table.addCell(String.valueOf(match.round()));
            table.addCell(match.startText());
            table.addCell(match.endText());
            table.addCell(match.teamOne());
            table.addCell(match.teamTwo());
            table.addCell("");
        }

        document.add(table);
        document.close();
        return output.toByteArray();
    }
}
