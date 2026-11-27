package com.scanner.backend.transform;

import com.scanner.backend.model.Corners;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opencv.core.Point;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CornerOrdererTest {

    private CornerOrderer orderer;

    @BeforeEach
    void setUp() {
        orderer = new CornerOrderer();
    }

    @Test
    void testOrderCornersStandardRectanglePermutations() {
        Point tl = new Point(100, 100);
        Point tr = new Point(500, 100);
        Point br = new Point(500, 800);
        Point bl = new Point(100, 800);

        // Test with different permutations of input points
        Point[][] permutations = {
                {tl, tr, br, bl},
                {bl, br, tr, tl},
                {tr, tl, bl, br},
                {br, bl, tl, tr},
                {tr, br, bl, tl}
        };

        for (Point[] p : permutations) {
            Corners ordered = orderer.orderCorners(p);
            assertEquals(tl.x, ordered.getTopLeft().x, 0.001);
            assertEquals(tl.y, ordered.getTopLeft().y, 0.001);

            assertEquals(tr.x, ordered.getTopRight().x, 0.001);
            assertEquals(tr.y, ordered.getTopRight().y, 0.001);

            assertEquals(br.x, ordered.getBottomRight().x, 0.001);
            assertEquals(br.y, ordered.getBottomRight().y, 0.001);

            assertEquals(bl.x, ordered.getBottomLeft().x, 0.001);
            assertEquals(bl.y, ordered.getBottomLeft().y, 0.001);
        }
    }

    @Test
    void testOrderCornersSkewedTrapezoid() {
        // Perspective quad tilted backwards
        Point tl = new Point(150, 80);
        Point tr = new Point(450, 120);
        Point br = new Point(550, 750);
        Point bl = new Point(80, 700);

        Point[] shuffled = new Point[]{br, tl, bl, tr};
        Corners ordered = orderer.orderCorners(shuffled);

        assertEquals(tl.x, ordered.getTopLeft().x, 0.001);
        assertEquals(tl.y, ordered.getTopLeft().y, 0.001);

        assertEquals(tr.x, ordered.getTopRight().x, 0.001);
        assertEquals(tr.y, ordered.getTopRight().y, 0.001);

        assertEquals(br.x, ordered.getBottomRight().x, 0.001);
        assertEquals(br.y, ordered.getBottomRight().y, 0.001);

        assertEquals(bl.x, ordered.getBottomLeft().x, 0.001);
        assertEquals(bl.y, ordered.getBottomLeft().y, 0.001);
    }

    @Test
    void testCornerScaling() {
        Point tl = new Point(10, 20);
        Point tr = new Point(100, 25);
        Point br = new Point(95, 150);
        Point bl = new Point(15, 145);

        Corners corners = new Corners(tl, tr, br, bl);
        Corners scaled = corners.scale(2.0, 3.0);

        assertEquals(20.0, scaled.getTopLeft().x, 0.001);
        assertEquals(60.0, scaled.getTopLeft().y, 0.001);

        assertEquals(200.0, scaled.getTopRight().x, 0.001);
        assertEquals(75.0, scaled.getTopRight().y, 0.001);

        assertEquals(190.0, scaled.getBottomRight().x, 0.001);
        assertEquals(450.0, scaled.getBottomRight().y, 0.001);

        assertEquals(30.0, scaled.getBottomLeft().x, 0.001);
        assertEquals(435.0, scaled.getBottomLeft().y, 0.001);
    }

    @Test
    void testInvalidPointCountThrows() {
        assertThrows(IllegalArgumentException.class, () -> orderer.orderCorners((Point[]) null));
        assertThrows(IllegalArgumentException.class, () -> orderer.orderCorners(new Point[3]));
        assertThrows(IllegalArgumentException.class, () -> orderer.orderCorners(new Point[5]));
        assertThrows(IllegalArgumentException.class, () -> orderer.orderCorners(new Point[]{
                new Point(0, 0), null, new Point(1, 1), new Point(0, 1)
        }));
    }
}
