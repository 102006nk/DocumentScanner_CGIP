package com.scanner.backend.util;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Loads OpenCV native libraries bundled via openpnp.
 */
public final class OpenCvLoader {
    private static final Logger LOGGER = Logger.getLogger(OpenCvLoader.class.getName());
    private static volatile boolean initialized = false;

    private OpenCvLoader() {}

    /**
     * Initializes OpenCV natives. Safe to call multiple times.
     */
    public static synchronized void init() {
        if (!initialized) {
            try {
                nu.pattern.OpenCV.loadLocally();
                initialized = true;
                LOGGER.info("OpenCV native libraries loaded successfully.");
            } catch (Throwable t) {
                LOGGER.log(Level.SEVERE, "Failed to load OpenCV native libraries", t);
                throw new RuntimeException("OpenCV initialization failed: " + t.getMessage(), t);
            }
        }
    }

    public static boolean isInitialized() {
        return initialized;
    }
}
