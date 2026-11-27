package com.scanner.backend.transform;

import com.scanner.backend.model.Corners;
import org.opencv.core.Point;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Orders 4 arbitrary quadrilateral points into consistent:
 * Top-Left (TL), Top-Right (TR), Bottom-Right (BR), Bottom-Left (BL).
 */
public class CornerOrderer {

    /**
     * Orders 4 points into a Corners model.
     *
     * @param points array of 4 points in any order
     * @return ordered Corners (TL, TR, BR, BL)
     * @throws IllegalArgumentException if points is null or does not contain exactly 4 points
     */
    public Corners orderCorners(Point[] points) {
        if (points == null || points.length != 4) {
            throw new IllegalArgumentException("Expected exactly 4 points to order, received: " +
                    (points == null ? "null" : points.length));
        }

        List<Point> list = new ArrayList<>(4);
        for (Point p : points) {
            if (p == null) {
                throw new IllegalArgumentException("Corner point cannot be null");
            }
            list.add(new Point(p.x, p.y));
        }

        // Sort by sum (x + y)
        list.sort(Comparator.comparingDouble((Point p) -> p.x + p.y)
                .thenComparingDouble(p -> p.x));

        Point tl = list.get(0); // Smallest sum is Top-Left
        Point br = list.get(3); // Largest sum is Bottom-Right

        // The remaining two points are TR and BL
        Point p1 = list.get(1);
        Point p2 = list.get(2);

        // TR has smaller (y - x) [i.e., larger (x - y)]
        Point tr;
        Point bl;
        double diff1 = p1.y - p1.x;
        double diff2 = p2.y - p2.x;

        if (diff1 < diff2) {
            tr = p1;
            bl = p2;
        } else {
            tr = p2;
            bl = p1;
        }

        return new Corners(tl, tr, br, bl);
    }

    /**
     * Helper to order a List of points.
     */
    public Corners orderCorners(List<Point> points) {
        if (points == null) {
            throw new IllegalArgumentException("Points list cannot be null");
        }
        return orderCorners(points.toArray(new Point[0]));
    }
}
