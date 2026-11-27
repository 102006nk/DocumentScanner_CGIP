package com.scanner.backend.model;

import java.awt.image.BufferedImage;

/**
 * Encapsulates the complete result of a scan operation, including images at each stage,
 * detected corners, applied filter mode, rotation, and GPU acceleration status.
 */
public class ScanResult {
    private final BufferedImage originalImage;
    private final BufferedImage scannedImage;
    private final BufferedImage processedImage;
    private final Corners corners;
    private final FilterMode filterMode;
    private final int rotationDegrees;
    private final boolean gpuAccelerated;
    private final long processingTimeMs;
    private final String statusMessage;

    public ScanResult(BufferedImage originalImage,
                      BufferedImage scannedImage,
                      BufferedImage processedImage,
                      Corners corners,
                      FilterMode filterMode,
                      int rotationDegrees,
                      boolean gpuAccelerated,
                      long processingTimeMs,
                      String statusMessage) {
        this.originalImage = originalImage;
        this.scannedImage = scannedImage;
        this.processedImage = processedImage;
        this.corners = corners;
        this.filterMode = filterMode;
        this.rotationDegrees = rotationDegrees;
        this.gpuAccelerated = gpuAccelerated;
        this.processingTimeMs = processingTimeMs;
        this.statusMessage = statusMessage;
    }

    public BufferedImage getOriginalImage() {
        return originalImage;
    }

    public BufferedImage getScannedImage() {
        return scannedImage;
    }

    public BufferedImage getProcessedImage() {
        return processedImage;
    }

    public Corners getCorners() {
        return corners;
    }

    public FilterMode getFilterMode() {
        return filterMode;
    }

    public int getRotationDegrees() {
        return rotationDegrees;
    }

    public boolean isGpuAccelerated() {
        return gpuAccelerated;
    }

    public long getProcessingTimeMs() {
        return processingTimeMs;
    }

    public String getStatusMessage() {
        return statusMessage;
    }
}
