package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.util.ArrayList;
import java.util.List;

/**
 * Removes uneven shadows (e.g., from phones, hands, or desk lamps) using morphological background division.
 */
public class ShadowRemovalFilter implements Filter {

    static {
        OpenCvLoader.init();
    }

    @Override
    public Mat apply(Mat input) {
        if (input == null || input.empty()) {
            return input;
        }

        List<Mat> planes = new ArrayList<>(3);
        Core.split(input, planes);

        List<Mat> resultPlanes = new ArrayList<>(3);
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(25, 25));

        for (Mat plane : planes) {
            Mat dilated = new Mat();
            Imgproc.dilate(plane, dilated, kernel);

            Mat bg = new Mat();
            Imgproc.medianBlur(dilated, bg, 25);

            Mat diff = new Mat();
            Core.absdiff(bg, plane, diff);

            Mat invDiff = new Mat();
            Core.subtract(new Mat(plane.size(), plane.type(), new Scalar(255)), diff, invDiff);

            Mat norm = new Mat();
            Core.normalize(invDiff, norm, 0, 255, Core.NORM_MINMAX);

            resultPlanes.add(norm);

            dilated.release();
            bg.release();
            diff.release();
            invDiff.release();
            plane.release();
        }

        Mat output = new Mat();
        Core.merge(resultPlanes, output);

        kernel.release();
        for (Mat p : resultPlanes) {
            p.release();
        }

        return output;
    }

    @Override
    public FilterMode getMode() {
        return FilterMode.SHADOW_REMOVAL;
    }
}
