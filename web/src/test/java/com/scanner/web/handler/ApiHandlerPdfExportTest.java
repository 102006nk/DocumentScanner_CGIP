package com.scanner.web.handler;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiHandlerPdfExportTest {
    @Test
    void exportsAllImagesInOrderWithEachSupportedPageSize() throws Exception {
        List<BufferedImage> images = List.of(
                new BufferedImage(40, 80, BufferedImage.TYPE_INT_RGB),
                new BufferedImage(80, 40, BufferedImage.TYPE_INT_RGB),
                new BufferedImage(60, 60, BufferedImage.TYPE_INT_RGB));

        assertPdf(images, "A4", PDRectangle.A4.getWidth(), PDRectangle.A4.getHeight());
        assertPdf(images, "LETTER", PDRectangle.LETTER.getWidth(), PDRectangle.LETTER.getHeight());
        assertFitPdf(images);
    }

    private static void assertPdf(List<BufferedImage> images, String pageSize, float width, float height)
            throws Exception {
        try (PDDocument document = Loader.loadPDF(ApiHandler.createMultiPagePdf(images, pageSize))) {
            assertEquals(images.size(), document.getNumberOfPages());
            for (int index = 0; index < images.size(); index++) {
                PDRectangle bounds = document.getPage(index).getMediaBox();
                assertEquals(width, bounds.getWidth(), 0.1f);
                assertEquals(height, bounds.getHeight(), 0.1f);
            }
        }
    }

    private static void assertFitPdf(List<BufferedImage> images) throws Exception {
        try (PDDocument document = Loader.loadPDF(ApiHandler.createMultiPagePdf(images, "FIT"))) {
            assertEquals(images.size(), document.getNumberOfPages());
            for (int index = 0; index < images.size(); index++) {
                PDRectangle bounds = document.getPage(index).getMediaBox();
                assertEquals(images.get(index).getWidth(), bounds.getWidth(), 0.1f);
                assertEquals(images.get(index).getHeight(), bounds.getHeight(), 0.1f);
            }
        }
    }
}
