package com.scanner.backend.detection;

import com.scanner.backend.model.Corners;
import com.scanner.backend.transform.CornerOrderer;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Detects document boundaries within an image using Canny edge detection,
 * contour analysis, and polygon approximation.
 */
public class DocumentDetector {
    private static final Logger LOGGER = Logger.getLogger(DocumentDetector.class.getName());

    static {
        OpenCvLoader.init();
    }

    private final EdgeDetector edgeDetector;
    private final CornerOrderer cornerOrderer;
    private final double maxProcessingDimension;

    public DocumentDetector() {
        this(new EdgeDetector(), new CornerOrderer(), 1000.0);
    }

    public DocumentDetector(EdgeDetector edgeDetector, CornerOrderer cornerOrderer, double maxProcessingDimension) {
        this.edgeDetector = edgeDetector;
        this.cornerOrderer = cornerOrderer;
        this.maxProcessingDimension = maxProcessingDimension;
    }

    /**
     * Detects document corners in the provided image.
     * If no valid 4-corner document polygon is found, returns a safe fallback quad.
     *
     * @param src Source image Mat
     * @return Ordered 4 corners (TL, TR, BR, BL)
     */
    public DetectionResult detect(Mat src) {
        if (src == null || src.empty()) {
            throw new IllegalArgumentException("Input image cannot be null or empty");
        }

        int origWidth = src.cols();
        int origHeight = src.rows();

        // Calculate resize scale for fast and noise-resistant detection
        double scale = 1.0;
        double maxDim = Math.max(origWidth, origHeight);
        Mat processedSrc;
        if (maxDim > maxProcessingDimension) {
            scale = maxProcessingDimension / maxDim;
            processedSrc = new Mat();
            int newW = (int) Math.round(origWidth * scale);
            int newH = (int) Math.round(origHeight * scale);
            Imgproc.resize(src, processedSrc, new Size(newW, newH), 0, 0, Imgproc.INTER_AREA);
        } else {
            processedSrc = src;
        }

        Mat edges = edgeDetector.detectEdges(processedSrc);
        List<MatOfPoint> contours = new ArrayList<>();
        Mat hierarchy = new Mat();
        Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE);

        // Sort contours by area in descending order
        contours.sort((c1, c2) -> Double.compare(Imgproc.contourArea(c2), Imgproc.contourArea(c1)));

        double imageArea = processedSrc.cols() * processedSrc.rows();
        Point[] bestCorners = null;

        for (MatOfPoint contour : contours) {
            double area = Imgproc.contourArea(contour);
            // Ignore small contours (must be at least 5% of image area)
            if (area < 0.05 * imageArea) {
                break;
            }

            MatOfPoint2f contour2f = new MatOfPoint2f(contour.toArray());
            double perimeter = Imgproc.arcLength(contour2f, true);
            MatOfPoint2f approx2f = new MatOfPoint2f();
            Imgproc.approxPolyDP(contour2f, approx2f, 0.02 * perimeter, true);

            if (approx2f.total() == 4) {
                MatOfPoint approxMat = new MatOfPoint(approx2f.toArray());
                if (Imgproc.isContourConvex(approxMat)) {
                    bestCorners = approx2f.toArray();
                    approxMat.release();
                    contour2f.release();
                    approx2f.release();
                    break;
                }
                approxMat.release();
            }
            contour2f.release();
            approx2f.release();
        }

        // Clean up temporary mats
        edges.release();
        hierarchy.release();
        for (MatOfPoint c : contours) {
            c.release();
        }
        if (processedSrc != src) {
            processedSrc.release();
        }

        boolean autoDetected = (bestCorners != null);

        if (autoDetected) {
            // Scale points back to original image dimensions
            Point[] scaledPoints = new Point[4];
            for (int i = 0; i < 4; i++) {
                scaledPoints[i] = new Point(bestCorners[i].x / scale, bestCorners[i].y / scale);
            }
            Corners ordered = cornerOrderer.orderCorners(scaledPoints);
            LOGGER.info("Document successfully detected: " + ordered);
            return new DetectionResult(ordered, true);
        } else {
            // Fallback: 5% inset rectangle of entire image
            LOGGER.warning("Document auto-detection found no 4-point contour. Falling back to default rectangle.");
            double marginX = origWidth * 0.05;
            double marginY = origHeight * 0.05;
            Point[] fallbackPoints = new Point[]{
                    new Point(marginX, marginY),
                    new Point(origWidth - marginX, marginY),
                    new Point(origWidth - marginX, origHeight - marginY),
                    new Point(marginX, origHeight - marginY)
            };
            Corners fallbackCorners = cornerOrderer.orderCorners(fallbackPoints);
            return new DetectionResult(fallbackCorners, false);
        }
    }

    /**
     * Detection result holder containing corners and auto-detected flag.
     */
    public static class DetectionResult {
        private final Corners corners;
        private final boolean autoDetected;

        public DetectionResult(Corners corners, boolean autoDetected) {
            this.corners = corners;
            this.autoDetected = autoDetected;
        }

        public Corners getCorners() {
            return corners;
        }

        public boolean isAutoDetected() {
            return autoDetected;
        }
    }
}
