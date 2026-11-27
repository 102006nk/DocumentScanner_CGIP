package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;
import org.opencv.photo.Photo;

/**
 * Experimental finger/thumb remover for page margins using HSV skin tone detection
 * and Navier-Stokes based inpainting.
 * Note: Never reconstructs hidden textual content; seamlessly fills boundary occlusions with page color.
 */
public class FingerRemovalFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    @Override
    public Mat apply(Mat input) {
        if (input == null || input.empty()) {
            return input;
        }

        Mat hsv = new Mat();
        Imgproc.cvtColor(input, hsv, Imgproc.COLOR_BGR2HSV);

        // Typical human skin color ranges in HSV
        Mat skinMask = new Mat();
        Scalar lowerSkin = new Scalar(0, 30, 60);
        Scalar upperSkin = new Scalar(25, 200, 255);
        Core.inRange(hsv, lowerSkin, upperSkin, skinMask);

        // Restrict mask to the outer 15% margins of the image (where fingers hold documents)
        int w = input.cols();
        int h = input.rows();
        int marginX = (int) (w * 0.15);
        int marginY = (int) (h * 0.15);

        Mat borderMask = new Mat(h, w, org.opencv.core.CvType.CV_8U, new Scalar(255));
        Mat innerRoi = borderMask.submat(marginY, h - marginY, marginX, w - marginX);
        innerRoi.setTo(new Scalar(0));

        Mat finalMask = new Mat();
        Core.bitwise_and(skinMask, borderMask, finalMask);

        // Dilate to cover skin boundary edges
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(5, 5));
        Imgproc.dilate(finalMask, finalMask, kernel);

        Mat inpainted = new Mat();
        // Inpaint with Telea fast marching algorithm
        Photo.inpaint(input, finalMask, inpainted, 5, Photo.INPAINT_TELEA);

        hsv.release();
        skinMask.release();
        borderMask.release();
        innerRoi.release();
        finalMask.release();
        kernel.release();

        return inpainted;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.ORIGINAL;
    }
}
