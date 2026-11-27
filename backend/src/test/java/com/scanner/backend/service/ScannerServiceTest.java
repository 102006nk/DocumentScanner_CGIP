package com.scanner.backend.service;

import com.scanner.backend.model.Corners;
import com.scanner.backend.model.FilterMode;
import com.scanner.backend.model.ScanResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScannerServiceTest {

    private ScannerService service;
    private File sampleFile;

    @BeforeEach
    void setUp() {
        service = new ScannerService();
        sampleFile = new File("../samples/sample_receipt.jpg");
        if (!sampleFile.exists()) {
            sampleFile = new File("samples/sample_receipt.jpg");
        }
    }

    @Test
    void testEndToEndScanningPipeline() throws IOException {
        if (!sampleFile.exists()) return;

        // 1. Load Image
        ScanResult result = service.loadImage(sampleFile);
        assertNotNull(result);
        assertNotNull(result.getOriginalImage());
        assertNotNull(result.getScannedImage());
        assertNotNull(result.getProcessedImage());
        assertNotNull(result.getCorners());

        // 2. Auto-Detect
        Corners corners = service.autoDetect();
        assertNotNull(corners);

        // 3. Filters
        for (FilterMode mode : FilterMode.values()) {
            ScanResult filterResult = service.applyFilter(mode);
            assertNotNull(filterResult);
            assertNotNull(filterResult.getProcessedImage());
            assertEquals(mode, filterResult.getFilterMode());
        }

        // 4. Rotation
        ScanResult rotated = service.rotate(90);
        assertNotNull(rotated);
        assertEquals(90, rotated.getRotationDegrees());

        // 5. Save Output Image
        File tempOutput = File.createTempFile("test_scan_output", ".png");
        tempOutput.deleteOnExit();
        boolean saved = service.save(tempOutput.getAbsolutePath(), "png");
        assertTrue(saved);
        assertTrue(tempOutput.exists());
        assertTrue(tempOutput.length() > 0);

        // 6. Export PDF
        File tempPdf = File.createTempFile("test_scan_doc", ".pdf");
        tempPdf.deleteOnExit();
        service.exportCurrentPdf(tempPdf);
        assertTrue(tempPdf.exists());
        assertTrue(tempPdf.length() > 0);

        // 7. Sharpen / Denoise
        ScanResult adjusted = service.applySharpenDenoise(1.2, 3);
        assertNotNull(adjusted.getProcessedImage());

        // 8. Curved Dewarping (Phase 3)
        ScanResult dewarped = service.applyCurvedDewarp(0.05);
        assertNotNull(dewarped.getProcessedImage());

        // 9. Finger Removal (Phase 3)
        ScanResult fingerCleaned = service.applyFingerRemoval();
        assertNotNull(fingerCleaned.getProcessedImage());
    }

    @Test
    void testMultiDocumentDetection() {
        File multiDocFile = new File("../samples/sample_multi_doc.jpg");
        if (!multiDocFile.exists()) {
            multiDocFile = new File("samples/sample_multi_doc.jpg");
        }
        if (!multiDocFile.exists()) return;

        service.loadImage(multiDocFile);
        List<Corners> multi = service.detectMultiple();
        assertNotNull(multi);
    }

}
