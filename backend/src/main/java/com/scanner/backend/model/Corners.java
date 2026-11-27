package com.scanner.backend.model;

import org.opencv.core.Point;

import java.util.Objects;

/**
 * Represents the 4 ordered corners of a detected or manually selected document page:
 * Top-Left (TL), Top-Right (TR), Bottom-Right (BR), Bottom-Left (BL).
 */
public class Corners {
    private final Point topLeft;
    private final Point topRight;
    private final Point bottomRight;
    private final Point bottomLeft;

    public Corners(Point topLeft, Point topRight, Point bottomRight, Point bottomLeft) {
        this.topLeft = Objects.requireNonNull(topLeft, "topLeft cannot be null");
        this.topRight = Objects.requireNonNull(topRight, "topRight cannot be null");
        this.bottomRight = Objects.requireNonNull(bottomRight, "bottomRight cannot be null");
        this.bottomLeft = Objects.requireNonNull(bottomLeft, "bottomLeft cannot be null");
    }

    public Point getTopLeft() {
        return topLeft;
    }

    public Point getTopRight() {
        return topRight;
    }

    public Point getBottomRight() {
        return bottomRight;
    }

    public Point getBottomLeft() {
        return bottomLeft;
    }

    public Point[] toArray() {
        return new Point[]{topLeft, topRight, bottomRight, bottomLeft};
    }

    /**
     * Scales corners by the specified scale factors (useful when mapping between resized preview and original image).
     */
    public Corners scale(double scaleX, double scaleY) {
        return new Corners(
                new Point(topLeft.x * scaleX, topLeft.y * scaleY),
                new Point(topRight.x * scaleX, topRight.y * scaleY),
                new Point(bottomRight.x * scaleX, bottomRight.y * scaleY),
                new Point(bottomLeft.x * scaleX, bottomLeft.y * scaleY)
        );
    }

    @Override
    public String toString() {
        return String.format("Corners[TL=(%.1f, %.1f), TR=(%.1f, %.1f), BR=(%.1f, %.1f), BL=(%.1f, %.1f)]",
                topLeft.x, topLeft.y, topRight.x, topRight.y, bottomRight.x, bottomRight.y, bottomLeft.x, bottomLeft.y);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Corners corners = (Corners) o;
        return Objects.equals(topLeft, corners.topLeft) &&
                Objects.equals(topRight, corners.topRight) &&
                Objects.equals(bottomRight, corners.bottomRight) &&
                Objects.equals(bottomLeft, corners.bottomLeft);
    }

    @Override
    public int hashCode() {
        return Objects.hash(topLeft, topRight, bottomRight, bottomLeft);
    }
}
