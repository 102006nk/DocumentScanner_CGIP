package com.scanner.frontend.view;

import com.scanner.backend.model.Corners;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.Cursor;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import org.opencv.core.Point;

import java.util.function.Consumer;

/**
 * Interactive draggable 4-corner overlay for fine-tuning document boundary points.
 * Displays 4 glowing corner handles, connecting lines, and a semi-transparent selection fill.
 */
public class CornerEditor {

    private final Pane parentOverlayPane;

    // 4 Corner Handles
    private final CornerHandle tlHandle;
    private final CornerHandle trHandle;
    private final CornerHandle brHandle;
    private final CornerHandle blHandle;

    // 4 Boundary Lines
    private final Line lineTop = new Line();
    private final Line lineRight = new Line();
    private final Line lineBottom = new Line();
    private final Line lineLeft = new Line();

    // Quad polygon fill
    private final Polygon quadPolygon = new Polygon();

    private double imageWidth = 100;
    private double imageHeight = 100;

    private Consumer<Corners> onCornersChanged;

    public CornerEditor(Pane parentOverlayPane) {
        this.parentOverlayPane = parentOverlayPane;

        tlHandle = new CornerHandle("TL", Color.web("#4b9eff"));
        trHandle = new CornerHandle("TR", Color.web("#4b9eff"));
        brHandle = new CornerHandle("BR", Color.web("#4b9eff"));
        blHandle = new CornerHandle("BL", Color.web("#4b9eff"));

        setupLine(lineTop);
        setupLine(lineRight);
        setupLine(lineBottom);
        setupLine(lineLeft);

        quadPolygon.setFill(Color.web("#4b9eff", 0.15));
        quadPolygon.setStroke(Color.TRANSPARENT);

        bindGeometry();

        parentOverlayPane.getChildren().addAll(
                quadPolygon,
                lineTop, lineRight, lineBottom, lineLeft,
                tlHandle, trHandle, brHandle, blHandle
        );

        setVisible(false);
    }

    private void setupLine(Line line) {
        line.setStroke(Color.web("#4b9eff", 0.85));
        line.setStrokeWidth(2.5);
        line.getStrokeDashArray().addAll(8.0, 5.0);
    }

    private void bindGeometry() {
        // Connect lines between handles
        lineTop.startXProperty().bind(tlHandle.centerX);
        lineTop.startYProperty().bind(tlHandle.centerY);
        lineTop.endXProperty().bind(trHandle.centerX);
        lineTop.endYProperty().bind(trHandle.centerY);

        lineRight.startXProperty().bind(trHandle.centerX);
        lineRight.startYProperty().bind(trHandle.centerY);
        lineRight.endXProperty().bind(brHandle.centerX);
        lineRight.endYProperty().bind(brHandle.centerY);

        lineBottom.startXProperty().bind(brHandle.centerX);
        lineBottom.startYProperty().bind(brHandle.centerY);
        lineBottom.endXProperty().bind(blHandle.centerX);
        lineBottom.endYProperty().bind(blHandle.centerY);

        lineLeft.startXProperty().bind(blHandle.centerX);
        lineLeft.startYProperty().bind(blHandle.centerY);
        lineLeft.endXProperty().bind(tlHandle.centerX);
        lineLeft.endYProperty().bind(tlHandle.centerY);

        // Update polygon vertices whenever handles move
        Runnable updatePolygon = () -> {
            quadPolygon.getPoints().setAll(
                    tlHandle.centerX.get(), tlHandle.centerY.get(),
                    trHandle.centerX.get(), trHandle.centerY.get(),
                    brHandle.centerX.get(), brHandle.centerY.get(),
                    blHandle.centerX.get(), blHandle.centerY.get()
            );
            if (onCornersChanged != null) {
                onCornersChanged.accept(getCorners());
            }
        };

        tlHandle.centerX.addListener((obs, o, n) -> updatePolygon.run());
        tlHandle.centerY.addListener((obs, o, n) -> updatePolygon.run());
        trHandle.centerX.addListener((obs, o, n) -> updatePolygon.run());
        trHandle.centerY.addListener((obs, o, n) -> updatePolygon.run());
        brHandle.centerX.addListener((obs, o, n) -> updatePolygon.run());
        brHandle.centerY.addListener((obs, o, n) -> updatePolygon.run());
        blHandle.centerX.addListener((obs, o, n) -> updatePolygon.run());
        blHandle.centerY.addListener((obs, o, n) -> updatePolygon.run());
    }

    /**
     * Updates corner handle positions to match the detected or configured Corners.
     */
    public void setCorners(Corners corners, double width, double height) {
        if (corners == null) {
            setVisible(false);
            return;
        }

        this.imageWidth = width;
        this.imageHeight = height;

        tlHandle.setPosition(corners.getTopLeft().x, corners.getTopLeft().y);
        trHandle.setPosition(corners.getTopRight().x, corners.getTopRight().y);
        brHandle.setPosition(corners.getBottomRight().x, corners.getBottomRight().y);
        blHandle.setPosition(corners.getBottomLeft().x, corners.getBottomLeft().y);

        quadPolygon.getPoints().setAll(
                tlHandle.centerX.get(), tlHandle.centerY.get(),
                trHandle.centerX.get(), trHandle.centerY.get(),
                brHandle.centerX.get(), brHandle.centerY.get(),
                blHandle.centerX.get(), blHandle.centerY.get()
        );

        setVisible(true);
    }

    /**
     * Extracts the current coordinates as a Corners model.
     */
    public Corners getCorners() {
        return new Corners(
                new Point(tlHandle.centerX.get(), tlHandle.centerY.get()),
                new Point(trHandle.centerX.get(), trHandle.centerY.get()),
                new Point(brHandle.centerX.get(), brHandle.centerY.get()),
                new Point(blHandle.centerX.get(), blHandle.centerY.get())
        );
    }

    public void setVisible(boolean visible) {
        parentOverlayPane.setVisible(visible);
    }

    public void setOnCornersChanged(Consumer<Corners> listener) {
        this.onCornersChanged = listener;
    }

    /**
     * Inner class representing a draggable handle with glowing styling.
     */
    private class CornerHandle extends Pane {
        private final DoubleProperty centerX = new SimpleDoubleProperty(0);
        private final DoubleProperty centerY = new SimpleDoubleProperty(0);

        private double mouseAnchorX;
        private double mouseAnchorY;

        public CornerHandle(String labelText, Color color) {
            setCursor(Cursor.CROSSHAIR);

            Circle outerRing = new Circle(14);
            outerRing.setFill(Color.web("#141419", 0.7));
            outerRing.setStroke(color);
            outerRing.setStrokeWidth(2.5);

            Circle innerDot = new Circle(4);
            innerDot.setFill(color);

            DropShadow shadow = new DropShadow();
            shadow.setColor(color);
            shadow.setRadius(10);
            shadow.setSpread(0.2);
            outerRing.setEffect(shadow);

            getChildren().addAll(outerRing, innerDot);

            // Center geometry inside handle Pane
            outerRing.setCenterX(0);
            outerRing.setCenterY(0);
            innerDot.setCenterX(0);
            innerDot.setCenterY(0);

            // Bind layout position to center properties
            layoutXProperty().bind(centerX);
            layoutYProperty().bind(centerY);

            initDragHandlers();
        }

        public void setPosition(double x, double y) {
            centerX.set(Math.max(0, Math.min(imageWidth, x)));
            centerY.set(Math.max(0, Math.min(imageHeight, y)));
        }

        private void initDragHandlers() {
            setOnMousePressed(e -> {
                mouseAnchorX = e.getSceneX();
                mouseAnchorY = e.getSceneY();
                e.consume();
            });

            setOnMouseDragged(e -> {
                // The parent contentGroup scale must be accounted for during dragging
                double scale = getParent().getParent().getScaleX();
                double deltaX = (e.getSceneX() - mouseAnchorX) / scale;
                double deltaY = (e.getSceneY() - mouseAnchorY) / scale;

                double newX = Math.max(0, Math.min(imageWidth, centerX.get() + deltaX));
                double newY = Math.max(0, Math.min(imageHeight, centerY.get() + deltaY));

                centerX.set(newX);
                centerY.set(newY);

                mouseAnchorX = e.getSceneX();
                mouseAnchorY = e.getSceneY();

                e.consume();
            });
        }
    }
}
