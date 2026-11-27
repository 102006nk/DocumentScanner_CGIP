package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Enhanced document color filter: cleans white backgrounds, sharpens text,
 * and maintains rich vibrant colored inks and stamps.
 */
public class MagicColorFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    @Override
    public Mat apply(Mat input) {
        if (input == null || input.empty()) {
            return input;
        }

        Mat bgr = new Mat();
        if (input.channels() == 1) {
            Imgproc.cvtColor(input, bgr, Imgproc.COLOR_GRAY2BGR);
        } else {
            input.copyTo(bgr);
        }

        // Step 1: Illumination estimation using large morphological opening
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(19, 19));
        Mat background = new Mat();
        Imgproc.morphologyEx(bgr, background, Imgproc.MORPH_DILATE, kernel);

        Mat smoothBg = new Mat();
        Imgproc.medianBlur(background, smoothBg, 21);

        // Step 2: Illumination normalization: normalize = 255 - (smoothBg - bgr)
        Mat diff = new Mat();
        Core.absdiff(smoothBg, bgr, diff);

        Mat normalized = new Mat();
        Core.subtract(new Mat(bgr.size(), bgr.type(), new Scalar(255, 255, 255)), diff, normalized);

        // Step 3: Unsharp mask to enhance text sharpness
        Mat blurred = new Mat();
        Imgproc.GaussianBlur(normalized, blurred, new Size(0, 0), 2.5);

        Mat sharpened = new Mat();
        Core.addWeighted(normalized, 1.5, blurred, -0.5, 0, sharpened);

        // Step 4: Saturation boost in HSV color space for colored ink and stamps
        Mat hsv = new Mat();
        Imgproc.cvtColor(sharpened, hsv, Imgproc.COLOR_BGR2HSV);
        java.util.List<Mat> hsvChannels = new java.util.ArrayList<>(3);
        Core.split(hsv, hsvChannels);

        // Boost saturation by 25%
        hsvChannels.get(1).convertTo(hsvChannels.get(1), -1, 1.25, 0);

        Core.merge(hsvChannels, hsv);
        Mat result = new Mat();
        Imgproc.cvtColor(hsv, result, Imgproc.COLOR_HSV2BGR);

        // Clean up
        kernel.release();
        background.release();
        smoothBg.release();
        diff.release();
        normalized.release();
        blurred.release();
        sharpened.release();
        hsv.release();
        for (Mat ch : hsvChannels) {
            ch.release();
        }
        bgr.release();

        return result;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.MAGIC_COLOR;
    }
}
