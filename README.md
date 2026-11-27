# 📄 Document Scanner (CGIP Studio)

An advanced Computer Graphics and Image Processing (CGIP) desktop application built with **Java 25**, **JavaFX 25**, **OpenCV (openpnp)**, **LWJGL 3 (OpenGL + GLFW offscreen FBO rendering)**, and **Apache PDFBox**.

---

## 🏗️ Architecture & Strict Modular Separation

The project is structured as a Maven multi-module architecture enforcing clean separation of concerns:

```
DocumentScanner/
├── pom.xml                      # Parent POM (Java 25, dependency management, native profiles)
├── README.md                    # Documentation
├── run.bat / run.ps1 / run.sh   # One-click execution launchers
├── samples/                     # Synthetic high-res document test images
│   ├── sample_receipt.jpg
│   ├── sample_contract.png
│   ├── sample_shadow.jpg
│   └── sample_multi_doc.jpg
├── backend/                     # ALL image-processing logic. NO JavaFX imports!
│   ├── pom.xml
│   └── src/main/java/com/scanner/backend/
│       ├── detection/           # EdgeDetector, DocumentDetector, MultiDocumentDetector
│       ├── transform/           # CornerOrderer, PerspectiveTransformer, CurvedDewarper
│       ├── filters/             # Filter (interface), GrayscaleFilter, BlackWhiteFilter,
│       │                        # MagicColorFilter, ShadowRemovalFilter, NoiseStainRemovalFilter,
│       │                        # SharpenDenoiseFilter, FingerRemovalFilter
│       ├── gpu/                 # GLContext (hidden GLFW/OpenGL), ShaderLoader, GLFilterEngine (FBO)
│       ├── service/             # ScannerService (the ONLY entry class called by frontend)
│       ├── model/               # Corners, FilterMode, ScanResult
│       └── util/                # ImageConverter (Mat <-> BufferedImage), OpenCvLoader, PdfExporter
│   └── src/main/resources/shaders/  # passthrough.vert, grayscale.frag, threshold.frag, magic.frag, shadow.frag
│   └── src/test/java/           # CornerOrdererTest, PerspectiveTransformerTest,
│                                # ScannerServiceTest, SampleGeneratorTest
└── frontend/                    # JavaFX UI only; depends on backend module
    ├── pom.xml
    └── src/main/java/com/scanner/frontend/
        ├── MainApp.java         # Extends Application
        ├── controller/          # MainController (runs tasks asynchronously via Task/Executor)
        ├── view/                # ImagePane (smooth zoom/pan), CornerEditor (draggable 4 points)
        └── util/                # FxImageUtils (BufferedImage <-> JavaFX Image)
    └── src/main/resources/      # main.fxml, style.css
```

---

## ⚡ Tech Stack

| Technology | Version | Purpose |
| :--- | :--- | :--- |
| **Java** | `25` (`maven.compiler.release=25`) | Modern language runtime with foreign function & memory access |
| **JavaFX (OpenJFX)** | `25-ea+21` | Modern hardware-accelerated desktop UI |
| **OpenCV** | `4.9.0-0` (`org.openpnp:opencv`) | Multi-platform native OpenCV bindings bundled without manual install |
| **LWJGL 3** | `3.3.6` (OpenGL + GLFW) | Headless offscreen GPU shader acceleration with FBO readback |
| **Apache PDFBox** | `3.0.7` | High-resolution multi-page PDF generation and document export |
| **JUnit 5** | `5.11.4` | Automated testing for corner ordering, transforms, and pipeline |

---

## 🎨 GPU Shader Acceleration & Robust CPU Fallback

- **Offscreen OpenGL FBO Pipeline**:
  - Initializes a hidden, headless GLFW window context (`GLFW_VISIBLE=GLFW_FALSE`).
  - Creates a Framebuffer Object (FBO) with RGBA texture attachments.
  - Compiles GLSL shaders (`passthrough.vert`, `grayscale.frag`, `threshold.frag`, `magic.frag`, `shadow.frag`).
  - Uploads document image to texture -> renders a screen-aligned quad in OpenGL 3.3 -> reads back processed pixels using `glReadPixels`.
- **Zero-Crash Resilience**:
  - If OpenGL / GLFW fails to initialize on any operating system, driver, or headless virtual machine, `GLFilterEngine` automatically logs a warning and falls back to CPU OpenCV filters. The app never crashes.

---

## 🚀 Key Features

### Phase 1: Core Scanning Pipeline
1. **Image Ingestion**: Open JPG/PNG/BMP/WEBP via FileChooser or direct Drag-and-Drop.
2. **Preprocessing & Boundary Detection**:
   - Aspect-preserving resize for fast edge processing.
   - Gaussian blur noise suppression + Canny edge detection.
   - Contour analysis finding the largest 4-point convex polygon (`approxPolyDP`).
3. **Corner Ordering**:
   - `CornerOrderer` orders points mathematically into `[Top-Left, Top-Right, Bottom-Right, Bottom-Left]`.
4. **Homography Rectification**:
   - `PerspectiveTransformer` applies perspective warp to flatten skewed documents to true dimensions.
5. **Interactive Manual Fallback**:
   - Draggable 4-corner overlay (`CornerEditor`) with glowing handles and dynamic quad polygon on top of the original image.
   - Live "Re-Scan" button to rectify using adjusted corners.
6. **Filters**:
   - **Original**: True color.
   - **Grayscale**: Balanced luminance conversion.
   - **Black & White**: High-contrast adaptive binarization for crisp text.
   - **Magic Color**: CamScanner-style background illumination normalization, unsharp masking, and vibrant color boost.
7. **Side-by-Side Zoom & Pan**:
   - Split preview pane for Original vs. Scanned with mouse-wheel zoom and drag pan.
8. **Orientation & Saving**:
   - Rotate 90° clockwise / counter-clockwise.
   - Save to PNG / JPG.
9. **Non-Blocking UI**:
   - All compute runs off the JavaFX thread in background `Task`s with animated progress indicator.

### Phase 2: Enhanced Capabilities
- **Shadow Removal**: Background morphological dilation and division to eliminate harsh shadows from hands or overhead lighting.
- **Ink-Preserving Stain Removal**: Bilateral filtering to smooth paper stains while preserving fine text strokes.
- **Interactive Fine-Tuning**: Real-time Sharpen and Denoise sliders.
- **PDF Export**: Export current scan or multiple pages to high-resolution PDF via Apache PDFBox.
- **Batch Processing & Scan History**: Batch import queue and thumbnail history list.

### Phase 3: Experimental Features
- **Curved-Page Dewarping**: Cylindrical boundary projection to flatten book spine curls.
- **Multi-Document Detection**: Detects multiple receipts, business cards, or pages on a flatbed scan.
- **Finger Occlusion Removal**: HSV skin tone segmentation and boundary inpainting.

---

## 🛠️ How to Build and Run

### Prerequisites
- JDK 25 installed (`java -version` returns Java 25)
- Apache Maven 3.9+ (`mvn -version`)

### 1. Run Automated Unit & Integration Tests
```bash
mvn clean test
```
All 10 tests across `CornerOrdererTest`, `PerspectiveTransformerTest`, `ScannerServiceTest`, and `SampleGeneratorTest` will run and pass.

### 2. Launch the Application
In a multi-module Maven project, run the frontend project directly from the root repository:
```bash
mvn javafx:run -pl frontend
```

Or run the convenient launcher script:
- **Windows**: Double-click `run.bat` or run `.\run.ps1` in PowerShell
- **macOS / Linux**: `./run.sh`

### Open the web scanner from a phone
1. Start the web app on the computer connected to your Wi-Fi. At startup, copy the printed **LAN access** URL (for example, `http://192.168.1.25:8080`).
2. Connect the phone to the same Wi-Fi and open that URL in its browser. Allow the computer's firewall to accept connections on port 8080 if prompted.
3. Use **Open phone camera** to take or select a photo. Camera capture through the browser's live preview requires HTTPS or localhost; ordinary HTTP LAN addresses use the phone camera file-input fallback.

