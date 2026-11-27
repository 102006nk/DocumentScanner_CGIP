package com.scanner.frontend.controller;

import com.scanner.backend.model.Corners;
import com.scanner.backend.model.FilterMode;
import com.scanner.backend.model.ScanResult;
import com.scanner.backend.service.ScannerService;
import com.scanner.frontend.util.FxImageUtils;
import com.scanner.frontend.view.CornerEditor;
import com.scanner.frontend.view.ImagePane;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.Scene;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Controller connecting the JavaFX Document Scanner UI to the ScannerService.
 * Executes all processing tasks on background threads to ensure responsive UI.
 */
public class MainController implements Initializable {
    private static final Logger LOGGER = Logger.getLogger(MainController.class.getName());

    @FXML private BorderPane rootPane;
    @FXML private SplitPane mainSplitPane;
    @FXML private VBox originalContainer;
    @FXML private VBox scannedContainer;

    @FXML private Label lblOriginalDim;
    @FXML private Label lblScannedDim;
    @FXML private Label lblStatus;
    @FXML private Label lblTiming;
    @FXML private Label lblHardwareBadge;
    @FXML private ProgressBar progressBar;

    @FXML private ToggleGroup filterToggleGroup;
    @FXML private RadioButton radioOriginal;
    @FXML private RadioButton radioGrayscale;
    @FXML private RadioButton radioBlackWhite;
    @FXML private RadioButton radioMagicColor;
    @FXML private RadioButton radioShadowRemoval;
    @FXML private RadioButton radioNoiseRemoval;

    @FXML private Slider sliderSharpen;
    @FXML private Slider sliderDenoise;

    @FXML private Button btnOpenFile;
    @FXML private Button btnBatchOpen;
    @FXML private Button btnSave;
    @FXML private Button btnExportPdf;
    @FXML private Button btnExportBatchPdf;
    @FXML private Button btnAutoDetect;
    @FXML private Button btnRescan;
    @FXML private Button btnRotateLeft;
    @FXML private Button btnRotateRight;
    @FXML private Button btnFitViews;
    @FXML private MenuButton menuExperimental;

    @FXML private ListView<HistoryItem> historyListView;
    @FXML private Button btnScanAllBatch;

    private ImagePane originalPane;
    private ImagePane scannedPane;
    private CornerEditor cornerEditor;

    private ScannerService scannerService;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DocScanner-Worker");
        t.setDaemon(true);
        return t;
    });

    private final List<File> batchQueue = new ArrayList<>();

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        try {
            this.scannerService = executor.submit(ScannerService::new).get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while initializing the scanner service", ex);
        } catch (ExecutionException ex) {
            throw new IllegalStateException("Unable to initialize the scanner service", ex.getCause());
        }

        // Build side-by-side ImagePanes
        originalPane = new ImagePane();
        scannedPane = new ImagePane();

        VBox.setVgrow(originalPane, Priority.ALWAYS);
        VBox.setVgrow(scannedPane, Priority.ALWAYS);

        originalContainer.getChildren().add(originalPane);
        scannedContainer.getChildren().add(scannedPane);

        // Attach interactive 4-corner editor overlay to original pane
        cornerEditor = new CornerEditor(originalPane.getOverlayPane());

        // Update hardware acceleration badge
        boolean gpuActive = scannerService.isGpuAccelerated();
        lblHardwareBadge.setText(gpuActive ? "⚡ GPU: Active (OpenGL 3.3 Shader FBO)" : "⚙ CPU Fallback (OpenCV Active)");
        if (!gpuActive) {
            lblHardwareBadge.getStyleClass().add("cpu");
        }

        // Configure history list view thumbnail cells
        initHistoryList();

        // Drag and drop support on root pane
        initDragAndDrop();

        // Sliders change listeners
        sliderSharpen.valueProperty().addListener((obs, o, n) -> onSlidersAdjusted());
        sliderDenoise.valueProperty().addListener((obs, o, n) -> onSlidersAdjusted());

        rootPane.sceneProperty().addListener((observable, oldScene, scene) -> installKeyboardShortcuts(scene));
        updateActionAvailability();
    }

    private void installKeyboardShortcuts(Scene scene) {
        if (scene == null) {
            return;
        }
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.O, KeyCombination.CONTROL_DOWN),
                btnOpenFile::fire
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.S, KeyCombination.CONTROL_DOWN),
                btnSave::fire
        );
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.R, KeyCombination.CONTROL_DOWN),
                btnRotateRight::fire
        );
    }

    private void updateActionAvailability() {
        boolean hasImage = originalPane != null && originalPane.getImage() != null;
        btnSave.setDisable(!hasImage);
        btnExportPdf.setDisable(!hasImage);
        btnRotateLeft.setDisable(!hasImage);
        btnRotateRight.setDisable(!hasImage);
        btnAutoDetect.setDisable(!hasImage);
        btnRescan.setDisable(!hasImage);
        btnFitViews.setDisable(!hasImage);
        menuExperimental.setDisable(!hasImage);
        radioOriginal.setDisable(!hasImage);
        radioGrayscale.setDisable(!hasImage);
        radioBlackWhite.setDisable(!hasImage);
        radioMagicColor.setDisable(!hasImage);
        radioShadowRemoval.setDisable(!hasImage);
        radioNoiseRemoval.setDisable(!hasImage);
        sliderSharpen.setDisable(!hasImage);
        sliderDenoise.setDisable(!hasImage);

        boolean hasBatch = !batchQueue.isEmpty();
        btnScanAllBatch.setDisable(!hasBatch);
        btnExportBatchPdf.setDisable(!hasBatch);
    }

    private void initHistoryList() {
        historyListView.setCellFactory(param -> new ListCell<>() {
            private final ImageView thumbnail = new ImageView();
            private final Label nameLabel = new Label();
            private final HBox cellBox = new HBox(8, thumbnail, nameLabel);

            {
                thumbnail.setFitWidth(40);
                thumbnail.setFitHeight(40);
                thumbnail.setPreserveRatio(true);
                cellBox.setAlignment(Pos.CENTER_LEFT);
                nameLabel.getStyleClass().add("history-item-label");
            }

            @Override
            protected void updateItem(HistoryItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    thumbnail.setImage(item.thumbnail);
                    nameLabel.setText(item.title);
                    setGraphic(cellBox);
                }
            }
        });

        historyListView.getSelectionModel().selectedItemProperty().addListener((obs, o, item) -> {
            if (item != null && item.file != null) {
                loadFile(item.file);
            }
        });
    }

    private void initDragAndDrop() {
        rootPane.setOnDragOver(event -> {
            if (event.getGestureSource() != rootPane && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        rootPane.setOnDragDropped(event -> {
            Dragboard db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles()) {
                List<File> files = db.getFiles();
                if (!files.isEmpty()) {
                    loadFile(files.get(0));
                    if (files.size() > 1) {
                        for (int i = 1; i < files.size(); i++) {
                            batchQueue.add(files.get(i));
                            addHistoryItem(files.get(i).getName(), null, files.get(i));
                        }
                        updateActionAvailability();
                    }
                    success = true;
                }
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    // === Core File Loading & Processing ===

    @FXML
    public void onOpenFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open Document Image");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Image Files (*.jpg, *.png, *.jpeg, *.bmp, *.webp)",
                        "*.jpg", "*.png", "*.jpeg", "*.bmp", "*.webp", "*.JPG", "*.PNG"),
                new FileChooser.ExtensionFilter("All Files", "*.*")
        );

        Stage stage = (Stage) rootPane.getScene().getWindow();
        File file = chooser.showOpenDialog(stage);
        if (file != null) {
            loadFile(file);
        }
    }

    private void loadFile(File file) {
        runBackgroundTask("Loading " + file.getName() + " and detecting boundaries...", () -> {
            return scannerService.loadImage(file);
        }, this::handleScanResultUpdate);
    }

    private void handleScanResultUpdate(ScanResult result) {
        if (result == null) return;

        Image origFx = FxImageUtils.toFxImage(result.getOriginalImage());
        Image procFx = FxImageUtils.toFxImage(result.getProcessedImage());

        originalPane.setImage(origFx);
        scannedPane.setImage(procFx);

        if (origFx != null && result.getCorners() != null) {
            cornerEditor.setCorners(result.getCorners(), origFx.getWidth(), origFx.getHeight());
            lblOriginalDim.setText(String.format("%.0fx%.0f px", origFx.getWidth(), origFx.getHeight()));
        }

        if (procFx != null) {
            lblScannedDim.setText(String.format("%.0fx%.0f px", procFx.getWidth(), procFx.getHeight()));
        }

        updateActionAvailability();
        lblStatus.setText(result.getStatusMessage());
        lblTiming.setText(result.getProcessingTimeMs() + " ms");

        // Record into history
        File srcFile = new File(scannerService.getCurrentSourcePath());
        addHistoryItem(srcFile.getName(), procFx, srcFile);
    }

    private void addHistoryItem(String title, Image thumb, File file) {
        for (HistoryItem item : historyListView.getItems()) {
            if (item.file != null && item.file.equals(file)) {
                if (thumb != null) item.thumbnail = thumb;
                historyListView.refresh();
                return;
            }
        }
        historyListView.getItems().add(0, new HistoryItem(title, thumb, file));
    }

    // === Transformations & Rescan ===

    @FXML
    public void onAutoDetect() {
        runBackgroundTask("Auto-detecting document boundaries...", () -> {
            Corners corners = scannerService.autoDetect();
            return scannerService.scan();
        }, this::handleScanResultUpdate);
    }

    @FXML
    public void onRescan() {
        Corners corners = cornerEditor.getCorners();
        scannerService.setCorners(corners);

        runBackgroundTask("Re-scanning document with updated corners...", () -> {
            return scannerService.scan();
        }, this::handleScanResultUpdate);
    }

    @FXML
    public void onRotateLeft() {
        runBackgroundTask("Rotating 90° counter-clockwise...", () -> {
            return scannerService.rotate(-90);
        }, this::handleScanResultUpdate);
    }

    @FXML
    public void onRotateRight() {
        runBackgroundTask("Rotating 90° clockwise...", () -> {
            return scannerService.rotate(90);
        }, this::handleScanResultUpdate);
    }

    @FXML
    public void onFitViews() {
        originalPane.fitToView();
        scannedPane.fitToView();
    }

    // === Filter Selection ===

    @FXML
    public void onFilterSelected() {
        FilterMode mode = FilterMode.ORIGINAL;
        if (radioGrayscale.isSelected()) mode = FilterMode.GRAYSCALE;
        else if (radioBlackWhite.isSelected()) mode = FilterMode.BLACK_WHITE;
        else if (radioMagicColor.isSelected()) mode = FilterMode.MAGIC_COLOR;
        else if (radioShadowRemoval.isSelected()) mode = FilterMode.SHADOW_REMOVAL;
        else if (radioNoiseRemoval.isSelected()) mode = FilterMode.NOISE_REMOVAL;

        final FilterMode selectedMode = mode;
        runBackgroundTask("Applying filter: " + selectedMode.getDisplayName() + "...", () -> {
            return scannerService.applyFilter(selectedMode);
        }, this::handleScanResultUpdate);
    }

    private void onSlidersAdjusted() {
        double sharpen = sliderSharpen.getValue();
        int denoise = (int) Math.round(sliderDenoise.getValue());

        if (sharpen == 0.0 && denoise == 0) {
            onFilterSelected();
            return;
        }

        runBackgroundTask("Applying sharpen/denoise enhancement...", () -> {
            return scannerService.applySharpenDenoise(sharpen, denoise);
        }, this::handleScanResultUpdate);
    }

    // === Save & Export ===

    @FXML
    public void onSave() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Processed Document Scan");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PNG Image (*.png)", "*.png"),
                new FileChooser.ExtensionFilter("JPEG Image (*.jpg)", "*.jpg")
        );
        chooser.setInitialFileName("scan_" + System.currentTimeMillis() + ".png");

        Stage stage = (Stage) rootPane.getScene().getWindow();
        File target = chooser.showSaveDialog(stage);
        if (target != null) {
            String ext = target.getName().toLowerCase().endsWith(".jpg") ? "jpg" : "png";
            try {
                boolean saved = scannerService.save(target, ext);
                if (saved) {
                    lblStatus.setText("Successfully saved scan to: " + target.getName());
                } else {
                    showError("Save Failed", "OpenCV imwrite returned false for: " + target.getAbsolutePath());
                }
            } catch (Exception ex) {
                showError("Error Saving Image", ex.getMessage());
            }
        }
    }

    @FXML
    public void onExportPdf() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export to High-Resolution PDF");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Document (*.pdf)", "*.pdf"));
        chooser.setInitialFileName("scan_" + System.currentTimeMillis() + ".pdf");

        Stage stage = (Stage) rootPane.getScene().getWindow();
        File target = chooser.showSaveDialog(stage);
        if (target != null) {
            runBackgroundTask("Exporting PDF using PDFBox...", () -> {
                scannerService.exportCurrentPdf(target);
                return null;
            }, v -> lblStatus.setText("Successfully exported PDF: " + target.getName()));
        }
    }

    // === Batch Processing (Phase 2) ===

    @FXML
    public void onBatchOpen() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Images for Batch Scanning");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Image Files", "*.jpg", "*.png", "*.jpeg", "*.bmp")
        );

        Stage stage = (Stage) rootPane.getScene().getWindow();
        List<File> files = chooser.showOpenMultipleDialog(stage);
        if (files != null && !files.isEmpty()) {
            batchQueue.clear();
            batchQueue.addAll(files);
            for (File f : files) {
                addHistoryItem(f.getName(), null, f);
            }
            updateActionAvailability();
            loadFile(files.get(0));
            lblStatus.setText("Loaded " + files.size() + " images into batch queue.");
        }
    }

    @FXML
    public void onScanAllBatch() {
        if (batchQueue.isEmpty()) {
            lblStatus.setText("Batch queue is empty. Click 'Batch Open' to add images.");
            return;
        }

        runBackgroundTask("Processing batch scan (" + batchQueue.size() + " items)...", () -> {
            List<BufferedImage> scannedImages = new ArrayList<>();
            for (int i = 0; i < batchQueue.size(); i++) {
                File file = batchQueue.get(i);
                ScanResult res = scannerService.loadImage(file);
                scannedImages.add(res.getProcessedImage());
            }
            return scannedImages;
        }, images -> {
            lblStatus.setText("Batch scan completed for " + images.size() + " images.");
        });
    }

    @FXML
    public void onExportBatchPdf() {
        if (batchQueue.isEmpty()) {
            showError("Batch Export", "Batch queue is empty. Open multiple images first.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Batch Scans to Single PDF");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Document (*.pdf)", "*.pdf"));
        chooser.setInitialFileName("document_batch_" + System.currentTimeMillis() + ".pdf");

        Stage stage = (Stage) rootPane.getScene().getWindow();
        File target = chooser.showSaveDialog(stage);
        if (target != null) {
            runBackgroundTask("Exporting multi-page PDF with PDFBox...", () -> {
                List<BufferedImage> scannedList = new ArrayList<>();
                for (File file : batchQueue) {
                    ScanResult res = scannerService.loadImage(file);
                    scannedList.add(res.getProcessedImage());
                }
                scannerService.exportPdf(scannedList, target);
                return scannedList.size();
            }, count -> lblStatus.setText("Exported " + count + " pages to: " + target.getName()));
        }
    }

    @FXML
    public void onClearHistory() {
        historyListView.getItems().clear();
        batchQueue.clear();
        updateActionAvailability();
    }

    // === Phase 3 Experimental Features ===

    @FXML
    public void onCurvedDewarpDialog() {
        TextInputDialog dialog = new TextInputDialog("0.08");
        dialog.setTitle("Experimental: Curved-Page Dewarping");
        dialog.setHeaderText("Cylindrical Surface Boundary Dewarping");
        dialog.setContentText("Enter normalized curvature depth (0.01 - 0.25):");

        Optional<String> res = dialog.showAndWait();
        res.ifPresent(val -> {
            try {
                double depth = Double.parseDouble(val.trim());
                runBackgroundTask("Dewarping curved page...", () -> {
                    return scannerService.applyCurvedDewarp(depth);
                }, this::handleScanResultUpdate);
            } catch (NumberFormatException e) {
                showError("Invalid Input", "Please enter a valid decimal number, e.g. 0.08");
            }
        });
    }

    @FXML
    public void onMultiDocumentDetect() {
        runBackgroundTask("Detecting multiple documents in scene...", () -> {
            return scannerService.detectMultiple();
        }, (List<Corners> multiCorners) -> {
            if (multiCorners.isEmpty()) {
                lblStatus.setText("No multi-document contours identified.");
            } else {
                lblStatus.setText("Found " + multiCorners.size() + " separate documents!");
                cornerEditor.setCorners(multiCorners.get(0), originalPane.getImage().getWidth(), originalPane.getImage().getHeight());
            }
        });
    }

    @FXML
    public void onFingerRemoval() {
        runBackgroundTask("Removing finger / hand occlusion using inpainting...", () -> {
            return scannerService.applyFingerRemoval();
        }, this::handleScanResultUpdate);
    }

    // === Async Helper with Progress Bar ===

    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    private <T> void runBackgroundTask(String message, ThrowingSupplier<T> supplier, java.util.function.Consumer<T> onSuccess) {
        lblStatus.setText(message);
        progressBar.setVisible(true);
        progressBar.setProgress(-1.0); // Indeterminate

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return supplier.get();
            }
        };

        task.setOnSucceeded(event -> {
            progressBar.setVisible(false);
            T val = task.getValue();
            if (onSuccess != null) {
                onSuccess.accept(val);
            }
        });

        task.setOnFailed(event -> {
            progressBar.setVisible(false);
            Throwable ex = task.getException();
            LOGGER.log(Level.SEVERE, "Task failed: " + message, ex);
            lblStatus.setText("Error: " + ex.getMessage());
            showError("Processing Error", ex.getMessage() != null ? ex.getMessage() : ex.toString());
        });

        executor.submit(task);
    }

    private void showError(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    /**
     * History list view item holder.
     */
    public static class HistoryItem {
        final String title;
        Image thumbnail;
        final File file;

        public HistoryItem(String title, Image thumbnail, File file) {
            this.title = title;
            this.thumbnail = thumbnail;
            this.file = file;
        }

        @Override
        public String toString() {
            return title;
        }
    }
}
