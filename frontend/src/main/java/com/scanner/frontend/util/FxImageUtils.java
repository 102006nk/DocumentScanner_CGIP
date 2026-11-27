package com.scanner.frontend.util;

import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

import java.awt.image.BufferedImage;

/**
 * High-performance JavaFX Image conversion utilities.
 */
public final class FxImageUtils {

    private FxImageUtils() {}

    /**
     * Converts a BufferedImage to a JavaFX Image.
     */
    public static Image toFxImage(BufferedImage bimg) {
        if (bimg == null) {
            return null;
        }

        try {
            return SwingFXUtils.toFXImage(bimg, null);
        } catch (Throwable t) {
            // Direct PixelWriter fallback
            int w = bimg.getWidth();
            int h = bimg.getHeight();
            WritableImage wimg = new WritableImage(w, h);
            PixelWriter pw = wimg.getPixelWriter();
            int[] buffer = new int[w];
            for (int y = 0; y < h; y++) {
                bimg.getRGB(0, y, w, 1, buffer, 0, w);
                for (int x = 0; x < w; x++) {
                    pw.setArgb(x, y, buffer[x]);
                }
            }
            return wimg;
        }
    }
}
