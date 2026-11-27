package com.scanner.backend.detection;

import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Handles preprocessing and multi-stage edge detection for document boundaries.
 */
public class EdgeDetector {

    static {
        OpenCvLoader.init();
    }

    private final double lowThreshold;
    private final double highThreshold;
    private final int blurKernelSize;

    public EdgeDetector() {
        this(50.0, 150.0, 5);
    }

    public EdgeDetector(double lowThreshold, double highThreshold, int blurKernelSize) {
        this.lowThreshold = lowThreshold;
        this.highThreshold = highThreshold;
        this.blurKernelSize = blurKernelSize;
    }

    /**
     * Converts to grayscale, applies Gaussian blur, runs Canny edge detection, and dilates edges.
     *
     * @param src Input BGR or Gray Mat
     * @return Binary edge map Mat
     */
    public Mat detectEdges(Mat src) {
        if (src == null || src.empty()) {
            throw new IllegalArgumentException("Input image cannot be null or empty");
        }

        Mat gray = new Mat();
        if (src.channels() > 1) {
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
        } else {
            src.copyTo(gray);
        }

        // Noise reduction via Gaussian Blur
        Mat blurred = new Mat();
        Imgproc.GaussianBlur(gray, blurred, new Size(blurKernelSize, blurKernelSize), 0);

        // Canny edge detection
        Mat edges = new Mat();
        Imgproc.Canny(blurred, edges, lowThreshold, highThreshold);

        // Morphological dilation to connect broken boundary lines
        Mat dilated = new Mat();
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(3, 3));
        Imgproc.dilate(edges, dilated, kernel);

        gray.release();
        blurred.release();
        edges.release();
        kernel.release();

        return dilated;
    }
}
