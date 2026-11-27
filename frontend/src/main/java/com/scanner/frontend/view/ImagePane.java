package com.scanner.frontend.view;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;

/**
 * Interactive preview pane providing smooth mouse-wheel zooming, click-drag panning,
 * and image coordinate transformations.
 */
public class ImagePane extends StackPane {

    private final ImageView imageView = new ImageView();
    private final Group contentGroup = new Group();
    private final Pane overlayPane = new Pane();
    private final Label placeholderLabel = new Label("Drag an image here\nor click Open");

    private double dragStartX;
    private double dragStartY;
    private double initialTranslateX;
    private double initialTranslateY;
    private boolean userAdjustedView;

    private static final double MIN_SCALE = 0.05;
    private static final double MAX_SCALE = 20.0;
    private static final double ZOOM_FACTOR = 1.15;

    public ImagePane() {
        setAlignment(Pos.CENTER);
        getStyleClass().add("image-pane");

        imageView.setPreserveRatio(true);
        imageView.setSmooth(true);

        contentGroup.getChildren().addAll(imageView, overlayPane);
        getChildren().addAll(placeholderLabel, contentGroup);
        placeholderLabel.getStyleClass().add("image-placeholder");
        placeholderLabel.setWrapText(true);
        placeholderLabel.setMaxWidth(260);

        initPanAndZoomHandlers();
        widthProperty().addListener((observable, oldValue, newValue) -> fitWhenViewportResizes());
        heightProperty().addListener((observable, oldValue, newValue) -> fitWhenViewportResizes());

        // Clip to viewport bounds so panning/zooming never spills outside the pane
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
    }

    private void initPanAndZoomHandlers() {
        // Zoom on mouse scroll
        setOnScroll((ScrollEvent event) -> {
            if (imageView.getImage() == null) return;

            double zoom = (event.getDeltaY() > 0) ? ZOOM_FACTOR : (1.0 / ZOOM_FACTOR);
            double currentScale = contentGroup.getScaleX();
            double newScale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, currentScale * zoom));

            if (newScale != currentScale) {
                // Zoom centered around cursor position
                Point2D mouseInGroup = contentGroup.parentToLocal(event.getX(), event.getY());
                contentGroup.setScaleX(newScale);
                contentGroup.setScaleY(newScale);

                Point2D newMouseInParent = contentGroup.localToParent(mouseInGroup);
                contentGroup.setTranslateX(contentGroup.getTranslateX() + (event.getX() - newMouseInParent.getX()));
                contentGroup.setTranslateY(contentGroup.getTranslateY() + (event.getY() - newMouseInParent.getY()));
                userAdjustedView = true;
            }
            event.consume();
        });

        // Mouse drag pan
        setOnMousePressed((MouseEvent event) -> {
            if (event.getButton() == MouseButton.PRIMARY || event.getButton() == MouseButton.MIDDLE) {
                dragStartX = event.getSceneX();
                dragStartY = event.getSceneY();
                initialTranslateX = contentGroup.getTranslateX();
                initialTranslateY = contentGroup.getTranslateY();
            }
        });

        setOnMouseDragged((MouseEvent event) -> {
            if (imageView.getImage() == null) return;
            if (event.getButton() == MouseButton.PRIMARY || event.getButton() == MouseButton.MIDDLE) {
                double deltaX = event.getSceneX() - dragStartX;
                double deltaY = event.getSceneY() - dragStartY;
                contentGroup.setTranslateX(initialTranslateX + deltaX);
                contentGroup.setTranslateY(initialTranslateY + deltaY);
                userAdjustedView = true;
            }
        });

        // Double click to fit to view
        setOnMouseClicked((MouseEvent event) -> {
            if (event.getClickCount() == 2 && event.getButton() == MouseButton.PRIMARY) {
                fitToView();
            }
        });
    }

    /**
     * Sets a new image and resets zoom/pan to fit the viewport.
     */
    public void setImage(Image image) {
        imageView.setImage(image);
        boolean hasImage = (image != null);
        placeholderLabel.setVisible(!hasImage);
        contentGroup.setVisible(hasImage);

        if (hasImage) {
            userAdjustedView = false;
            fitToView();
        }
    }

    public Image getImage() {
        return imageView.getImage();
    }

    public ImageView getImageView() {
        return imageView;
    }

    public Pane getOverlayPane() {
        return overlayPane;
    }

    public Group getContentGroup() {
        return contentGroup;
    }

    /**
     * Resets zoom and pan so the image fits comfortably inside the pane.
     */
    public void fitToView() {
        userAdjustedView = false;
        Image img = imageView.getImage();
        if (img == null || getWidth() <= 0 || getHeight() <= 0) {
            contentGroup.setScaleX(1.0);
            contentGroup.setScaleY(1.0);
            contentGroup.setTranslateX(0);
            contentGroup.setTranslateY(0);
            return;
        }

        double paneW = getWidth();
        double paneH = getHeight();
        double imgW = img.getWidth();
        double imgH = img.getHeight();

        double scaleX = (paneW * 0.92) / imgW;
        double scaleY = (paneH * 0.92) / imgH;
        double fitScale = Math.min(scaleX, scaleY);

        contentGroup.setScaleX(fitScale);
        contentGroup.setScaleY(fitScale);
        contentGroup.setTranslateX(0);
        contentGroup.setTranslateY(0);
    }

    private void fitWhenViewportResizes() {
        if (!userAdjustedView && imageView.getImage() != null) {
            fitToView();
        }
    }

    /**
     * Converts a local point in the image (pixel coordinates) to the contentGroup coordinate space.
     */
    public Point2D imageToGroup(double imgX, double imgY) {
        return new Point2D(imgX, imgY);
    }
}
