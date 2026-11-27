package com.scanner.backend.service;

import com.scanner.backend.detection.DocumentDetector;
import com.scanner.backend.detection.MultiDocumentDetector;
import com.scanner.backend.filters.FingerRemovalFilter;
import com.scanner.backend.filters.SharpenDenoiseFilter;
import com.scanner.backend.gpu.GLFilterEngine;
import com.scanner.backend.model.Corners;
import com.scanner.backend.model.FilterMode;
import com.scanner.backend.model.ScanResult;
import com.scanner.backend.transform.CornerOrderer;
import com.scanner.backend.transform.CurvedDewarper;
import com.scanner.backend.transform.PerspectiveTransformer;
import com.scanner.backend.util.ImageConverter;
import com.scanner.backend.util.OpenCvLoader;
import com.scanner.backend.util.PdfExporter;
import org.opencv.core.Mat;
import org.opencv.imgcodecs.Imgcodecs;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

/**
 * The unified facade service that provides the complete document scanning pipeline.
 * This is the ONLY class the frontend invokes.
 * Strictly adheres to backend separation: NO JavaFX imports.
 */
public class ScannerService {
    private static final Logger LOGGER = Logger.getLogger(ScannerService.class.getName());

    static {
        OpenCvLoader.init();
    }

    private final DocumentDetector documentDetector;
    private final CornerOrderer cornerOrderer;
    private final PerspectiveTransformer perspectiveTransformer;
    private final GLFilterEngine filterEngine;
    private final CurvedDewarper curvedDewarper;
    private final MultiDocumentDetector multiDocumentDetector;
    private final FingerRemovalFilter fingerRemovalFilter;

    // Active state
    private Mat originalMat;
    private Mat warpedMat;
    private Mat processedMat;
    private Corners currentCorners;
    private FilterMode currentFilterMode = FilterMode.ORIGINAL;
    private int totalRotationDegrees = 0;
    private boolean lastGpuUsed = false;
    private String currentSourcePath = "";

    public ScannerService() {
        this.cornerOrderer = new CornerOrderer();
        this.documentDetector = new DocumentDetector();
        this.perspectiveTransformer = new PerspectiveTransformer();
        this.filterEngine = new GLFilterEngine();
        this.curvedDewarper = new CurvedDewarper();
        this.multiDocumentDetector = new MultiDocumentDetector();
        this.fingerRemovalFilter = new FingerRemovalFilter();
    }

    /**
     * Loads an image from the specified file path.
     */
    public synchronized ScanResult loadImage(String path) {
        if (path == null || path.trim().isEmpty()) {
            throw new IllegalArgumentException("Image path cannot be empty");
        }

        File file = new File(path);
        if (!file.exists() || !file.canRead()) {
            throw new IllegalArgumentException("File does not exist or cannot be read: " + path);
        }

        cleanupCurrentImages();
        this.currentSourcePath = path;

        cleanupCurrentImages();
        this.currentSourcePath = path;

        // Load image using OpenCV Imgcodecs
        Mat loaded = Imgcodecs.imread(file.getAbsolutePath(), Imgcodecs.IMREAD_COLOR);
        if (loaded == null || loaded.empty()) {
            throw new IllegalArgumentException("Failed to decode image from: " + path);
        }

        this.originalMat = loaded;
        this.totalRotationDegrees = 0;
        this.currentFilterMode = FilterMode.ORIGINAL;

        // Automatically detect corners on load
        DocumentDetector.DetectionResult detection = documentDetector.detect(originalMat);
        this.currentCorners = detection.getCorners();

        // Warp and create initial scan
        return scan();
    }

    public ScanResult loadImage(Path path) {
        return loadImage(path.toAbsolutePath().toString());
    }

    public ScanResult loadImage(File file) {
        return loadImage(file.getAbsolutePath());
    }

    /**
     * Re-runs auto-detection on the original image.
     */
    public synchronized Corners autoDetect() {
        ensureLoaded();
        DocumentDetector.DetectionResult detection = documentDetector.detect(originalMat);
        this.currentCorners = detection.getCorners();
        return this.currentCorners;
    }

    /**
     * Sets custom corners (e.g. from user manual adjustment via UI corner handles).
     */
    public synchronized void setCorners(Corners corners) {
        if (corners == null) {
            throw new IllegalArgumentException("Corners cannot be null");
        }
        this.currentCorners = corners;
    }

    /**
     * Warps the document according to current corners, applies the current filter mode and rotation.
     */
    public synchronized ScanResult scan() {
        ensureLoaded();
        long startTime = System.currentTimeMillis();

        if (currentCorners == null) {
            autoDetect();
        }

        // 1. Perspective Transform
        if (warpedMat != null && !warpedMat.empty()) {
            warpedMat.release();
        }
        warpedMat = perspectiveTransformer.transform(originalMat, currentCorners);

        // 2. Apply Rotation if any
        if (totalRotationDegrees != 0) {
            Mat rotated = perspectiveTransformer.rotate(warpedMat, totalRotationDegrees);
            warpedMat.release();
            warpedMat = rotated;
        }

        // 3. Apply Filter
        return reapplyFilterInternal(startTime);
    }

    /**
     * Applies a new filter mode (e.g. Grayscale, B&W, Magic Color, Shadow Removal).
     */
    public synchronized ScanResult applyFilter(FilterMode mode) {
        ensureLoaded();
        if (warpedMat == null || warpedMat.empty()) {
            return scan();
        }
        this.currentFilterMode = (mode != null) ? mode : FilterMode.ORIGINAL;
        return reapplyFilterInternal(System.currentTimeMillis());
    }

    private ScanResult reapplyFilterInternal(long startTime) {
        if (processedMat != null && !processedMat.empty()) {
            processedMat.release();
        }

        this.lastGpuUsed = filterEngine.isGpuAvailableFor(currentFilterMode);
        processedMat = filterEngine.applyFilter(warpedMat, currentFilterMode);

        long elapsed = System.currentTimeMillis() - startTime;
        String status = String.format("Scan processed in %d ms (%s)",
                elapsed, lastGpuUsed ? "GPU Shader" : "CPU Pipeline");

        BufferedImage origImg = ImageConverter.matToBufferedImage(originalMat);
        BufferedImage warpImg = ImageConverter.matToBufferedImage(warpedMat);
        BufferedImage procImg = ImageConverter.matToBufferedImage(processedMat);

        return new ScanResult(
                origImg,
                warpImg,
                procImg,
                currentCorners,
                currentFilterMode,
                totalRotationDegrees,
                lastGpuUsed,
                elapsed,
                status
        );
    }

    /**
     * Rotates the scanned document by the specified relative degrees (+90 or -90).
     */
    public synchronized ScanResult rotate(int relativeDegrees) {
        ensureLoaded();
        this.totalRotationDegrees = ((this.totalRotationDegrees + relativeDegrees) % 360 + 360) % 360;
        return scan();
    }

    /**
     * Saves the current processed scan to the specified file path in the given format (PNG, JPG).
     */
    public synchronized boolean save(String outputPath, String format) {
        ensureLoaded();
        if (processedMat == null || processedMat.empty()) {
            throw new IllegalStateException("No scanned image available to save");
        }

        File target = new File(outputPath);
        if (!target.getName().toLowerCase().endsWith("." + format.toLowerCase())) {
            target = new File(target.getAbsolutePath() + "." + format.toLowerCase());
        }

        return Imgcodecs.imwrite(target.getAbsolutePath(), processedMat);
    }

    public boolean save(Path path, String format) {
        return save(path.toAbsolutePath().toString(), format);
    }

    public boolean save(File file, String format) {
        return save(file.getAbsolutePath(), format);
    }

    /**
     * Exports a list of images (or current scan) to a single multi-page PDF.
     */
    public synchronized void exportPdf(List<BufferedImage> images, File outputFile) throws IOException {
        PdfExporter.exportToPdf(images, outputFile);
    }

    /**
     * Exports current scan to a single-page PDF.
     */
    public synchronized void exportCurrentPdf(File outputFile) throws IOException {
        ensureLoaded();
        BufferedImage img = getProcessedImage();
        if (img == null) {
            throw new IllegalStateException("No processed image to export");
        }
        PdfExporter.exportToPdf(List.of(img), outputFile);
    }

    // === Phase 2 & 3 Enhancements ===

    /**
     * Applies parameterized sharpening and denoising to the current scan.
     */
    public synchronized ScanResult applySharpenDenoise(double sharpenFactor, int denoiseRadius) {
        ensureLoaded();
        if (warpedMat == null || warpedMat.empty()) {
            scan();
        }

        long start = System.currentTimeMillis();
        SharpenDenoiseFilter filter = new SharpenDenoiseFilter(sharpenFactor, denoiseRadius);
        Mat adjusted = filter.apply(warpedMat);

        if (processedMat != null && !processedMat.empty()) {
            processedMat.release();
        }
        processedMat = filterEngine.applyFilter(adjusted, currentFilterMode);
        adjusted.release();

        long elapsed = System.currentTimeMillis() - start;
        return new ScanResult(
                ImageConverter.matToBufferedImage(originalMat),
                ImageConverter.matToBufferedImage(warpedMat),
                ImageConverter.matToBufferedImage(processedMat),
                currentCorners,
                currentFilterMode,
                totalRotationDegrees,
                false,
                elapsed,
                "Applied Sharpen/Denoise adjustment in " + elapsed + " ms"
        );
    }

    /**
     * Experimental: Dewarp a curved book or notebook page.
     */
    public synchronized ScanResult applyCurvedDewarp(double curvatureDepth) {
        ensureLoaded();
        if (warpedMat == null || warpedMat.empty()) {
            scan();
        }

        long start = System.currentTimeMillis();
        Mat dewarped = curvedDewarper.dewarp(warpedMat, curvatureDepth);

        if (processedMat != null && !processedMat.empty()) {
            processedMat.release();
        }
        processedMat = filterEngine.applyFilter(dewarped, currentFilterMode);
        dewarped.release();

        long elapsed = System.currentTimeMillis() - start;
        return new ScanResult(
                ImageConverter.matToBufferedImage(originalMat),
                ImageConverter.matToBufferedImage(warpedMat),
                ImageConverter.matToBufferedImage(processedMat),
                currentCorners,
                currentFilterMode,
                totalRotationDegrees,
                false,
                elapsed,
                "Curved dewarping applied in " + elapsed + " ms"
        );
    }

    /**
     * Experimental: Detect multiple documents in the image.
     */
    public synchronized List<Corners> detectMultiple() {
        ensureLoaded();
        return multiDocumentDetector.detectMultiple(originalMat);
    }

    /**
     * Experimental: Finger and hand removal near borders using inpainting.
     */
    public synchronized ScanResult applyFingerRemoval() {
        ensureLoaded();
        if (warpedMat == null || warpedMat.empty()) {
            scan();
        }

        long start = System.currentTimeMillis();
        Mat cleaned = fingerRemovalFilter.apply(warpedMat);

        if (processedMat != null && !processedMat.empty()) {
            processedMat.release();
        }
        processedMat = filterEngine.applyFilter(cleaned, currentFilterMode);
        cleaned.release();

        long elapsed = System.currentTimeMillis() - start;
        return new ScanResult(
                ImageConverter.matToBufferedImage(originalMat),
                ImageConverter.matToBufferedImage(warpedMat),
                ImageConverter.matToBufferedImage(processedMat),
                currentCorners,
                currentFilterMode,
                totalRotationDegrees,
                false,
                elapsed,
                "Finger occlusion removal applied in " + elapsed + " ms"
        );
    }

    // === Getters & State Inspection ===

    public synchronized BufferedImage getOriginalImage() {
        return ImageConverter.matToBufferedImage(originalMat);
    }

    public synchronized BufferedImage getScannedImage() {
        return ImageConverter.matToBufferedImage(warpedMat);
    }

    public synchronized BufferedImage getProcessedImage() {
        return ImageConverter.matToBufferedImage(processedMat);
    }

    public synchronized Corners getCorners() {
        return currentCorners;
    }

    public FilterMode getCurrentFilterMode() {
        return currentFilterMode;
    }

    public boolean isGpuAccelerated() {
        return filterEngine.isGpuAvailable();
    }

    public String getCurrentSourcePath() {
        return currentSourcePath;
    }

    private void ensureLoaded() {
        if (originalMat == null || originalMat.empty()) {
            throw new IllegalStateException("No image has been loaded yet. Please call loadImage() first.");
        }
    }

    private void cleanupCurrentImages() {
        if (originalMat != null && !originalMat.empty()) {
            originalMat.release();
            originalMat = null;
        }
        if (warpedMat != null && !warpedMat.empty()) {
            warpedMat.release();
            warpedMat = null;
        }
        if (processedMat != null && !processedMat.empty()) {
            processedMat.release();
            processedMat = null;
        }
    }
}
