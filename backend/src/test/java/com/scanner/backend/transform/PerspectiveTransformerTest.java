package com.scanner.backend.transform;

import com.scanner.backend.model.Corners;
import com.scanner.backend.util.OpenCvLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Point;
import org.opencv.core.Scalar;

import static org.junit.jupiter.api.Assertions.*;

class PerspectiveTransformerTest {

    private PerspectiveTransformer transformer;

    @BeforeAll
    static void initOpenCv() {
        OpenCvLoader.init();
    }

    @BeforeEach
    void setUp() {
        transformer = new PerspectiveTransformer();
    }

    @Test
    void testTransformRectangularRegion() {
        // Create 400x600 test image
        Mat src = new Mat(600, 400, CvType.CV_8UC3, new Scalar(100, 150, 200));

        // Sub-region corners: width 200, height 300
        Point tl = new Point(50, 50);
        Point tr = new Point(250, 50);
        Point br = new Point(250, 350);
        Point bl = new Point(50, 350);

        Corners corners = new Corners(tl, tr, br, bl);
        Mat result = transformer.transform(src, corners);

        assertNotNull(result);
        assertFalse(result.empty());
        assertEquals(200, result.cols());
        assertEquals(300, result.rows());

        src.release();
        result.release();
    }

    @Test
    void testRotation90And180Degrees() {
        // Create 200 wide x 100 high image
        Mat src = new Mat(100, 200, CvType.CV_8UC3, new Scalar(50, 50, 50));

        Mat rot90 = transformer.rotate(src, 90);
        assertEquals(100, rot90.cols());
        assertEquals(200, rot90.rows());

        Mat rot180 = transformer.rotate(src, 180);
        assertEquals(200, rot180.cols());
        assertEquals(100, rot180.rows());

        Mat rot270 = transformer.rotate(src, 270);
        assertEquals(100, rot270.cols());
        assertEquals(200, rot270.rows());

        src.release();
        rot90.release();
        rot180.release();
        rot270.release();
    }

    @Test
    void testInvalidInputs() {
        Corners validCorners = new Corners(new Point(0, 0), new Point(10, 0), new Point(10, 10), new Point(0, 10));
        assertThrows(IllegalArgumentException.class, () -> transformer.transform(null, validCorners));
        assertThrows(IllegalArgumentException.class, () -> transformer.transform(new Mat(), validCorners));

        Mat validMat = new Mat(50, 50, CvType.CV_8UC3, new Scalar(0));
        assertThrows(IllegalArgumentException.class, () -> transformer.transform(validMat, null));
        validMat.release();
    }
}
