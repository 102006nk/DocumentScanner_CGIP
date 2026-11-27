package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Mat;
import org.opencv.imgproc.Imgproc;

/**
 * Converts image to grayscale and formats as 3-channel BGR for unified rendering.
 */
public class GrayscaleFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    @Override
    public Mat apply(Mat input) {
        if (input == null || input.empty()) {
            return input;
        }

        Mat gray = new Mat();
        if (input.channels() > 1) {
            Imgproc.cvtColor(input, gray, Imgproc.COLOR_BGR2GRAY);
        } else {
            input.copyTo(gray);
        }

        Mat output = new Mat();
        Imgproc.cvtColor(gray, output, Imgproc.COLOR_GRAY2BGR);
        gray.release();

        return output;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.GRAYSCALE;
    }
}
