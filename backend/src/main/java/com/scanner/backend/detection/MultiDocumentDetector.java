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

/**
 * Experimental detector capable of finding multiple independent documents
 * (such as multiple receipts, business cards, or IDs) in a single image.
 */
public class MultiDocumentDetector {

    static {
        OpenCvLoader.init();
    }

    private final EdgeDetector edgeDetector;
    private final CornerOrderer cornerOrderer;

    public MultiDocumentDetector() {
        this.edgeDetector = new EdgeDetector();
        this.cornerOrderer = new CornerOrderer();
    }

    /**
     * Detects all 4-corner document polygons in the image.
     */
    public List<Corners> detectMultiple(Mat src) {
        List<Corners> results = new ArrayList<>();
        if (src == null || src.empty()) {
            return results;
        }

        int origW = src.cols();
        int origH = src.rows();
        double maxDim = Math.max(origW, origH);
        double scale = 1.0;
        Mat processed = src;

        if (maxDim > 1000.0) {
            scale = 1000.0 / maxDim;
            processed = new Mat();
            int newW = (int) Math.round(origW * scale);
            int newH = (int) Math.round(origH * scale);
            Imgproc.resize(src, processed, new Size(newW, newH));
        }

        Mat edges = edgeDetector.detectEdges(processed);
        List<MatOfPoint> contours = new ArrayList<>();
        Mat hierarchy = new Mat();
        Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);

        double totalArea = processed.cols() * processed.rows();

        for (MatOfPoint contour : contours) {
            double area = Imgproc.contourArea(contour);
            // Minimum 2% of total image area
            if (area < 0.02 * totalArea) {
                continue;
            }

            MatOfPoint2f c2f = new MatOfPoint2f(contour.toArray());
            double peri = Imgproc.arcLength(c2f, true);
            MatOfPoint2f approx = new MatOfPoint2f();
            Imgproc.approxPolyDP(c2f, approx, 0.02 * peri, true);

            if (approx.total() == 4) {
                MatOfPoint approxMat = new MatOfPoint(approx.toArray());
                if (Imgproc.isContourConvex(approxMat)) {
                    Point[] pts = approx.toArray();
                    Point[] scaled = new Point[4];
                    for (int i = 0; i < 4; i++) {
                        scaled[i] = new Point(pts[i].x / scale, pts[i].y / scale);
                    }
                    results.add(cornerOrderer.orderCorners(scaled));
                }
                approxMat.release();
            }
            c2f.release();
            approx.release();
        }

        edges.release();
        hierarchy.release();
        for (MatOfPoint c : contours) {
            c.release();
        }
        if (processed != src) {
            processed.release();
        }

        return results;
    }
}
