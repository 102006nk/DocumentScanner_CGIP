package com.scanner.backend.transform;

import com.scanner.backend.model.Corners;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Performs high-quality perspective transformation (homography) to flatten tilted documents
 * into an upright rectangular image, and handles rotations.
 */
public class PerspectiveTransformer {

    static {
        OpenCvLoader.init();
    }

    /**
     * Warps the quadrilateral region defined by corners into a flat rectangle.
     *
     * @param src     Source image Mat
     * @param corners Ordered 4 corners (TL, TR, BR, BL)
     * @return Transformed rectified Mat
     */
    public Mat transform(Mat src, Corners corners) {
        if (src == null || src.empty()) {
            throw new IllegalArgumentException("Source image cannot be null or empty");
        }
        if (corners == null) {
            throw new IllegalArgumentException("Corners cannot be null");
        }

        Point tl = corners.getTopLeft();
        Point tr = corners.getTopRight();
        Point br = corners.getBottomRight();
        Point bl = corners.getBottomLeft();

        // Compute destination width
        double widthA = Math.hypot(br.x - bl.x, br.y - bl.y);
        double widthB = Math.hypot(tr.x - tl.x, tr.y - tl.y);
        int maxWidth = Math.max(1, (int) Math.round(Math.max(widthA, widthB)));

        // Compute destination height
        double heightA = Math.hypot(tr.x - br.x, tr.y - br.y);
        double heightB = Math.hypot(tl.x - bl.x, tl.y - bl.y);
        int maxHeight = Math.max(1, (int) Math.round(Math.max(heightA, heightB)));

        MatOfPoint2f srcPoints = new MatOfPoint2f(tl, tr, br, bl);
        MatOfPoint2f dstPoints = new MatOfPoint2f(
                new Point(0, 0),
                new Point(maxWidth - 1, 0),
                new Point(maxWidth - 1, maxHeight - 1),
                new Point(0, maxHeight - 1)
        );

        Mat matrix = Imgproc.getPerspectiveTransform(srcPoints, dstPoints);
        Mat dst = new Mat();
        Imgproc.warpPerspective(src, dst, matrix, new Size(maxWidth, maxHeight), Imgproc.INTER_LANCZOS4);

        // Release temporary matrices
        matrix.release();
        srcPoints.release();
        dstPoints.release();

        return dst;
    }

    /**
     * Rotates an image by 90, 180, 270, or negative degrees in increments of 90.
     */
    public Mat rotate(Mat src, int degrees) {
        if (src == null || src.empty()) {
            return src;
        }

        int normalized = ((degrees % 360) + 360) % 360;
        Mat result = new Mat();

        switch (normalized) {
            case 90 -> Core.rotate(src, result, Core.ROTATE_90_CLOCKWISE);
            case 180 -> Core.rotate(src, result, Core.ROTATE_180);
            case 270 -> Core.rotate(src, result, Core.ROTATE_90_COUNTERCLOCKWISE);
            default -> src.copyTo(result);
        }

        return result;
    }
}
