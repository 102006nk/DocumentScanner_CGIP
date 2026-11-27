package com.scanner.backend.util;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Utility for exporting scanned images to high-resolution multi-page PDF documents.
 */
public final class PdfExporter {

    private PdfExporter() {}

    /**
     * Exports a list of images to a single PDF document.
     */
    public static void exportToPdf(List<BufferedImage> images, File outputFile) throws IOException {
        if (images == null || images.isEmpty()) {
            throw new IllegalArgumentException("No images provided for PDF export");
        }

        try (PDDocument document = new PDDocument()) {
            for (BufferedImage img : images) {
                if (img == null) continue;

                PDRectangle pageSize = new PDRectangle(img.getWidth(), img.getHeight());
                PDPage page = new PDPage(pageSize);
                document.addPage(page);

                PDImageXObject pdImage = LosslessFactory.createFromImage(document, img);
                try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                    contentStream.drawImage(pdImage, 0, 0, img.getWidth(), img.getHeight());
                }
            }
            document.save(outputFile);
        }
    }
}
