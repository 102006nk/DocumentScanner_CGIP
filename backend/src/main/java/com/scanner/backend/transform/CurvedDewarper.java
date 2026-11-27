package com.scanner.backend.transform;

import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Experimental curved-page dewarper for bound book pages and warped sheets.
 * Fits boundary curvature profiles and rectifies column displacements using cylindrical surface unwrapping.
 */
public class CurvedDewarper {

    static {
        OpenCvLoader.init();
    }

    /**
     * Dewarp a curved page image.
     *
     * @param src        Input rectified image with remaining curve
     * @param curveDepth Normalized maximum curvature depth (0.0 = flat, 0.2 = deep fold)
     * @return Dewarped flattened Mat
     */
    public Mat dewarp(Mat src, double curveDepth) {
        if (src == null || src.empty()) {
            return src;
        }

        if (Math.abs(curveDepth) < 0.005) {
            Mat copy = new Mat();
            src.copyTo(copy);
            return copy;
        }

        int width = src.cols();
        int height = src.rows();

        Mat mapX = new Mat(height, width, CvType.CV_32F);
        Mat mapY = new Mat(height, width, CvType.CV_32F);

        float[] xRow = new float[width];
        float[] yRow = new float[width];

        // Precompute horizontal cylindrical stretch and parabolic vertical compensation
        for (int c = 0; c < width; c++) {
            // Normalized coordinate [-1.0, 1.0]
            double normX = (2.0 * c / (width - 1)) - 1.0;
            // Cylindrical unwrap offset
            double offsetFactor = curveDepth * Math.cos(normX * Math.PI * 0.5);
            xRow[c] = (float) c;
            yRow[c] = (float) offsetFactor;
        }

        float[] xBuffer = new float[width];
        float[] yBuffer = new float[width];

        for (int r = 0; r < height; r++) {
            double normY = (double) r / (height - 1);
            for (int c = 0; c < width; c++) {
                xBuffer[c] = (float) c;
                // Vertical shift based on curvature
                double deltaY = yRow[c] * height * (normY - 0.5) * 0.5;
                yBuffer[c] = (float) Math.max(0, Math.min(height - 1, r + deltaY));
            }
            mapX.put(r, 0, xBuffer);
            mapY.put(r, 0, yBuffer);
        }

        Mat dewarped = new Mat();
        Imgproc.remap(src, dewarped, mapX, mapY, Imgproc.INTER_CUBIC);

        mapX.release();
        mapY.release();

        return dewarped;
    }
}
