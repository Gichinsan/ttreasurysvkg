package de.gichinsan.ttreasurysvkg.utils;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.EventType;
import com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor;
import com.itextpdf.kernel.pdf.canvas.parser.data.IEventData;
import com.itextpdf.kernel.pdf.canvas.parser.data.ImageRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.itextpdf.kernel.geom.Vector;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TurnamentPlanPdfGeneratorTest {

    @Test
    void createsMultipagePdfWithPlanContentAndLogosOnEachPage() throws IOException {
        List<RoundRobinPlanner.Match> matches = IntStream.range(0, 50)
                .mapToObj(index -> new RoundRobinPlanner.Match(
                        1, index + 1, LocalTime.of(10, 0), LocalTime.of(10, 10),
                        "Team " + (index + 1), "Team " + (index + 2)))
                .toList();
        byte[] logoBytes;
        try (var logoStream = getClass().getResourceAsStream("/static/img/green_2.png")) {
            assertNotNull(logoStream);
            logoBytes = logoStream.readAllBytes();
        }

        byte[] pdfBytes = TurnamentPlanPdfGenerator.generate(new RoundRobinPlanner.Plan(matches), logoBytes);
        PdfDocument pdfDocument = new PdfDocument(new PdfReader(new ByteArrayInputStream(pdfBytes)));
        try {
            assertTrue(pdfDocument.getNumberOfPages() > 1);
            for (int pageNumber = 1; pageNumber <= pdfDocument.getNumberOfPages(); pageNumber++) {
                List<Float> imageXCoordinates = new ArrayList<>();
                IEventListener imageListener = new IEventListener() {
                    @Override
                    public void eventOccurred(IEventData data, EventType type) {
                        if (type == EventType.RENDER_IMAGE) {
                            ImageRenderInfo imageInfo = (ImageRenderInfo) data;
                            imageXCoordinates.add(imageInfo.getStartPoint().get(Vector.I1));
                        }
                    }

                    @Override
                    public Set<EventType> getSupportedEvents() {
                        return EnumSet.of(EventType.RENDER_IMAGE);
                    }
                };
                new PdfCanvasProcessor(imageListener).processPageContent(pdfDocument.getPage(pageNumber));
                assertEquals(2, imageXCoordinates.size());
                assertTrue(imageXCoordinates.stream().anyMatch(x -> x < 100));
                assertTrue(imageXCoordinates.stream().anyMatch(x -> x > 450));
            }

            String pdfText = IntStream.rangeClosed(1, pdfDocument.getNumberOfPages())
                    .mapToObj(pageNumber -> PdfTextExtractor.getTextFromPage(pdfDocument.getPage(pageNumber)))
                    .reduce("", (allPages, pageText) -> allPages + pageText);
            assertTrue(pdfText.contains("Turnierplan"));
            assertTrue(pdfText.contains("Team 1"));
            assertTrue(pdfText.contains("Team 51"));
            assertTrue(pdfText.contains("Ergebnis"));
        } finally {
            pdfDocument.close();
        }
    }
}
