package com.scanner.backend.util;

import org.opencv.core.CvType;
import org.opencv.core.Mat;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;

/**
 * High-performance converter between OpenCV Mat and standard Java BufferedImage.
 * Backend only: NO JavaFX imports.
 */
public final class ImageConverter {

    private ImageConverter() {}

    /**
     * Converts an OpenCV Mat (CV_8UC1, CV_8UC3, or CV_8UC4) to a BufferedImage.
     */
    public static BufferedImage matToBufferedImage(Mat mat) {
        if (mat == null || mat.empty()) {
            return null;
        }

        int width = mat.cols();
        int height = mat.rows();
        int channels = mat.channels();
        byte[] sourcePixels = new byte[width * height * channels];
        mat.get(0, 0, sourcePixels);

        int imageType;
        if (channels == 1) {
            imageType = BufferedImage.TYPE_BYTE_GRAY;
        } else if (channels == 3) {
            imageType = BufferedImage.TYPE_3BYTE_BGR;
        } else if (channels == 4) {
            imageType = BufferedImage.TYPE_4BYTE_ABGR;
        } else {
            throw new IllegalArgumentException("Unsupported Mat channel count: " + channels);
        }

        BufferedImage image = new BufferedImage(width, height, imageType);
        byte[] targetPixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        System.arraycopy(sourcePixels, 0, targetPixels, 0, sourcePixels.length);
        return image;
    }

    /**
     * Converts a BufferedImage to an OpenCV Mat (CV_8UC3 BGR or CV_8UC1 GRAY).
     */
    public static Mat bufferedImageToMat(BufferedImage image) {
        if (image == null) {
            return null;
        }

        OpenCvLoader.init();

        int width = image.getWidth();
        int height = image.getHeight();

        if (image.getType() == BufferedImage.TYPE_3BYTE_BGR) {
            Mat mat = new Mat(height, width, CvType.CV_8UC3);
            byte[] pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
            mat.put(0, 0, pixels);
            return mat;
        } else if (image.getType() == BufferedImage.TYPE_BYTE_GRAY) {
            Mat mat = new Mat(height, width, CvType.CV_8UC1);
            byte[] pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
            mat.put(0, 0, pixels);
            return mat;
        } else {
            // Standardize into 3-byte BGR
            BufferedImage converted = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
            Graphics2D g2d = converted.createGraphics();
            try {
                g2d.drawImage(image, 0, 0, null);
            } finally {
                g2d.dispose();
            }
            Mat mat = new Mat(height, width, CvType.CV_8UC3);
            byte[] pixels = ((DataBufferByte) converted.getRaster().getDataBuffer()).getData();
            mat.put(0, 0, pixels);
            return mat;
        }
    }
}
