package com.scanner.backend.model;

/**
 * Filter modes available for post-processing the scanned document.
 */
public enum FilterMode {
    ORIGINAL("Original"),
    GRAYSCALE("Grayscale"),
    BLACK_WHITE("Black & White"),
    MAGIC_COLOR("Magic Color"),
    SHADOW_REMOVAL("Shadow Removal"),
    NOISE_REMOVAL("Stain & Noise Removal");

    private final String displayName;

    FilterMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
