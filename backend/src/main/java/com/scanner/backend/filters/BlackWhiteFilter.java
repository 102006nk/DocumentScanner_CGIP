package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Mat;
import org.opencv.imgproc.Imgproc;

/**
 * Adaptive thresholding binarization filter producing clean black text on white paper.
 */
public class BlackWhiteFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    private final int blockSize;
    private final double cConstant;

    public BlackWhiteFilter() {
        this(21, 10.0);
    }

    public BlackWhiteFilter(int blockSize, double cConstant) {
        // Block size must be odd and greater than 1
        this.blockSize = (blockSize % 2 == 0) ? blockSize + 1 : Math.max(3, blockSize);
        this.cConstant = cConstant;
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

        Mat bw = new Mat();
        Imgproc.adaptiveThreshold(
                gray,
                bw,
                255,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY,
                blockSize,
                cConstant
        );

        Mat output = new Mat();
        Imgproc.cvtColor(bw, output, Imgproc.COLOR_GRAY2BGR);

        gray.release();
        bw.release();

        return output;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.BLACK_WHITE;
    }
}
