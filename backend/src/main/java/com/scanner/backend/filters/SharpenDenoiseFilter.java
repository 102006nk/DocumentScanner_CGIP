package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Filter providing parameterized interactive sharpening and denoising controls.
 */
public class SharpenDenoiseFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    private final double sharpenFactor;
    private final int denoiseRadius;

    public SharpenDenoiseFilter(double sharpenFactor, int denoiseRadius) {
        this.sharpenFactor = Math.max(0.0, Math.min(3.0, sharpenFactor));
        this.denoiseRadius = Math.max(0, Math.min(10, denoiseRadius));
    }

    @Override
    public Mat apply(Mat input) {
        if (input == null || input.empty()) {
            return input;
        }

        Mat current = new Mat();
        input.copyTo(current);

        // Apply Denoising if requested
        if (denoiseRadius > 0) {
            Mat denoised = new Mat();
            int d = denoiseRadius * 2 + 1;
            Imgproc.bilateralFilter(current, denoised, d, 50, 50);
            current.release();
            current = denoised;
        }

        // Apply Unsharp Masking if requested
        if (sharpenFactor > 0.05) {
            Mat blurred = new Mat();
            Imgproc.GaussianBlur(current, blurred, new Size(0, 0), 2.0);

            Mat sharpened = new Mat();
            // weight1 = 1 + factor, weight2 = -factor
            Core.addWeighted(current, 1.0 + sharpenFactor, blurred, -sharpenFactor, 0, sharpened);

            blurred.release();
            current.release();
            current = sharpened;
        }

        return current;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.ORIGINAL;
    }
}
