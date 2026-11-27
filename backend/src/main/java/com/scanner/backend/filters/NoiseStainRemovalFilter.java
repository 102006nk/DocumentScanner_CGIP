package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Ink-preserving stain and noise removal using bilateral edge-preserving smoothing
 * and selective high-frequency ink restoration.
 */
public class NoiseStainRemovalFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    @Override
    public Mat apply(Mat input) {
        if (input == null || input.empty()) {
            return input;
        }

        // Bilateral filter preserves sharp edges (text) while smoothing out paper texture & stains
        Mat smoothed = new Mat();
        Imgproc.bilateralFilter(input, smoothed, 9, 75, 75);

        // Detect high-frequency text details from original
        Mat diff = new Mat();
        Core.absdiff(input, smoothed, diff);

        // Light morphological opening to remove small salt-and-pepper dust
        Mat cleaned = new Mat();
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(2, 2));
        Imgproc.morphologyEx(smoothed, cleaned, Imgproc.MORPH_OPEN, kernel);

        // Combine sharp ink edges
        Mat result = new Mat();
        Core.addWeighted(cleaned, 0.85, input, 0.15, 0, result);

        smoothed.release();
        diff.release();
        kernel.release();
        cleaned.release();

        return result;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.NOISE_REMOVAL;
    }
}
