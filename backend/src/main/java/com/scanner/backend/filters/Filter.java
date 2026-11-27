package com.scanner.backend.filters;

import com.scanner.backend.model.FilterMode;
import org.opencv.core.Mat;

/**
 * Common interface for all CPU image processing filters.
 */
public interface Filter {

    /**
     * Applies the filter to the input BGR image.
     *
     * @param input Source BGR image
     * @return Processed BGR image
     */
    Mat apply(Mat input);

    /**
     * Returns the FilterMode associated with this filter.
     */
    FilterMode getMode();
}
