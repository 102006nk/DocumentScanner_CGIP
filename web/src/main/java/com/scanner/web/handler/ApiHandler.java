package com.scanner.web.handler;

import com.scanner.backend.model.Corners;
import com.scanner.backend.model.FilterMode;
import com.scanner.backend.model.ScanResult;
import com.scanner.backend.service.ScannerService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.opencv.core.Point;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * REST API handler connecting the Chrome Web Interface to ScannerService.
 */
public class ApiHandler implements HttpHandler {
    private static final Logger LOGGER = Logger.getLogger(ApiHandler.class.getName());

    private final ScannerService scannerService;
    private final File samplesDir;

    public ApiHandler(ScannerService scannerService, File samplesDir) {
        this.scannerService = scannerService;
        this.samplesDir = samplesDir;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        // Enable CORS
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String path = exchange.getRequestURI().getPath();
        try {
            if ("/api/status".equals(path) && "GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleStatus(exchange);
            } else if ("/api/samples".equals(path) && "GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleListSamples(exchange);
            } else if ("/api/load-sample".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleLoadSample(exchange);
            } else if ("/api/upload".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleUpload(exchange);
            } else if ("/api/auto-detect".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleAutoDetect(exchange);
            } else if ("/api/scan".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleScan(exchange);
            } else if ("/api/filter".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleFilter(exchange);
            } else if ("/api/rotate".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleRotate(exchange);
            } else if ("/api/adjust".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleAdjust(exchange);
            } else if ("/api/export/pdf".equals(path) && "GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleExportPdf(exchange);
            } else if ("/api/export/multi-page-pdf".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleExportMultiPagePdf(exchange);
            } else if ("/api/curved-dewarp".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleCurvedDewarp(exchange);
            } else if ("/api/finger-removal".equals(path) && "POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleFingerRemoval(exchange);
            } else {
                sendJson(exchange, 404, "{\"error\": \"Endpoint not found\"}");
            }
        } catch (Throwable t) {
            LOGGER.log(Level.SEVERE, "API request failed: " + path, t);
            sendJson(exchange, 500, "{\"error\": \"" + escapeJson(t.getMessage()) + "\"}");
        }
    }

    private void handleStatus(HttpExchange exchange) throws IOException {
        boolean gpu = scannerService.isGpuAccelerated();
        String json = String.format("{\"gpuAccelerated\": %b, \"status\": \"Server Ready\"}", gpu);
        sendJson(exchange, 200, json);
    }

    private File findSamplesDir() {
        File[] candidates = {
                new File("samples"),
                new File("../samples"),
                new File("../../samples"),
                new File(System.getProperty("user.dir"), "samples"),
                new File(System.getProperty("user.dir"), "../samples")
        };
        for (File c : candidates) {
            if (c.exists() && c.isDirectory()) {
                File[] list = c.listFiles();
                if (list != null && list.length > 0) {
                    return c;
                }
            }
        }
        return samplesDir != null ? samplesDir : new File("samples");
    }

    private File resolveSampleFile(String name) {
        File dir = findSamplesDir();
        File f1 = new File(dir, name);
        if (f1.exists()) return f1;
        File f2 = new File("../samples", name);
        if (f2.exists()) return f2;
        File f3 = new File("samples", name);
        if (f3.exists()) return f3;
        return f1;
    }

    private void handleListSamples(HttpExchange exchange) throws IOException {
        List<String> list = new ArrayList<>();
        File dir = findSamplesDir();
        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg") || name.endsWith(".png"));
            if (files != null) {
                for (File f : files) {
                    list.add("\"" + f.getName() + "\"");
                }
            }
        }
        sendJson(exchange, 200, "{\"samples\": [" + String.join(",", list) + "]}");
    }

    private void handleLoadSample(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        String name = extractString(body, "sampleName");
        if (name == null || name.isEmpty()) {
            sendJson(exchange, 400, "{\"error\": \"sampleName is required\"}");
            return;
        }

        File target = resolveSampleFile(name);
        if (!target.exists()) {
            sendJson(exchange, 404, "{\"error\": \"Sample file not found: " + name + "\"}");
            return;
        }

        ScanResult result = scannerService.loadImage(target);
        sendScanResult(exchange, result);
    }

    private void handleUpload(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        String base64Data = extractString(body, "data");
        if (base64Data == null || base64Data.isEmpty()) {
            sendJson(exchange, 400, "{\"error\": \"Image data is required\"}");
            return;
        }

        if (base64Data.contains(",")) {
            base64Data = base64Data.substring(base64Data.indexOf(",") + 1);
        }

        byte[] imageBytes = Base64.getDecoder().decode(base64Data);
        File temp = File.createTempFile("upload_", ".png");
        temp.deleteOnExit();

        try (FileOutputStream fos = new FileOutputStream(temp)) {
            fos.write(imageBytes);
        }

        ScanResult result = scannerService.loadImage(temp);
        sendScanResult(exchange, result);
    }

    private void handleAutoDetect(HttpExchange exchange) throws IOException {
        scannerService.autoDetect();
        ScanResult result = scannerService.scan();
        sendScanResult(exchange, result);
    }

    private void handleScan(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        Corners corners = parseCorners(body);
        if (corners != null) {
            scannerService.setCorners(corners);
        }
        ScanResult result = scannerService.scan();
        sendScanResult(exchange, result);
    }

    private void handleFilter(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        String modeName = extractString(body, "mode");
        FilterMode mode = FilterMode.ORIGINAL;
        if (modeName != null) {
            try {
                mode = FilterMode.valueOf(modeName.toUpperCase());
            } catch (Exception ignored) {}
        }
        ScanResult result = scannerService.applyFilter(mode);
        sendScanResult(exchange, result);
    }

    private void handleRotate(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        int deg = extractInt(body, "degrees", 90);
        ScanResult result = scannerService.rotate(deg);
        sendScanResult(exchange, result);
    }

    private void handleAdjust(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        double sharpen = extractDouble(body, "sharpen", 0.0);
        int denoise = extractInt(body, "denoise", 0);
        ScanResult result = scannerService.applySharpenDenoise(sharpen, denoise);
        sendScanResult(exchange, result);
    }

    private void handleCurvedDewarp(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        double depth = extractDouble(body, "depth", 0.08);
        ScanResult result = scannerService.applyCurvedDewarp(depth);
        sendScanResult(exchange, result);
    }

    private void handleFingerRemoval(HttpExchange exchange) throws IOException {
        ScanResult result = scannerService.applyFingerRemoval();
        sendScanResult(exchange, result);
    }

    private void handleExportPdf(HttpExchange exchange) throws IOException {
        File tempPdf = File.createTempFile("scan_", ".pdf");
        tempPdf.deleteOnExit();
        scannerService.exportCurrentPdf(tempPdf);

        byte[] pdfBytes = java.nio.file.Files.readAllBytes(tempPdf.toPath());
        exchange.getResponseHeaders().set("Content-Type", "application/pdf");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"scanned_document.pdf\"");
        exchange.sendResponseHeaders(200, pdfBytes.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(pdfBytes);
        }
    }

    private void handleExportMultiPagePdf(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        String pageSizeName = extractString(body, "pageSize");
        if (!"A4".equals(pageSizeName) && !"LETTER".equals(pageSizeName) && !"FIT".equals(pageSizeName)) {
            sendJson(exchange, 400, "{\"error\":\"Choose A4, Letter, or Fit to image for PDF export.\"}");
            return;
        }

        List<String> encodedImages = extractStringArray(body, "images");
        if (encodedImages.isEmpty()) {
            sendJson(exchange, 400, "{\"error\":\"At least one page image is required.\"}");
            return;
        }

        List<BufferedImage> images = new ArrayList<>();
        for (int index = 0; index < encodedImages.size(); index++) {
            byte[] imageBytes;
            try {
                imageBytes = Base64.getDecoder().decode(encodedImages.get(index));
            } catch (IllegalArgumentException error) {
                sendJson(exchange, 400, "{\"error\":\"Page " + (index + 1) + " contains invalid image data.\"}");
                return;
            }
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (image == null) {
                sendJson(exchange, 400, "{\"error\":\"Page " + (index + 1) + " is not a supported image.\"}");
                return;
            }
            images.add(image);
        }

        byte[] pdfBytes = createMultiPagePdf(images, pageSizeName);

        exchange.getResponseHeaders().set("Content-Type", "application/pdf");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"scanned_document.pdf\"");
        exchange.sendResponseHeaders(200, pdfBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(pdfBytes);
        }
    }

    static byte[] createMultiPagePdf(List<BufferedImage> images, String pageSizeName) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (BufferedImage image : images) {
                PDRectangle pageBounds = "A4".equals(pageSizeName)
                        ? PDRectangle.A4
                        : "LETTER".equals(pageSizeName)
                                ? PDRectangle.LETTER
                                : new PDRectangle(image.getWidth(), image.getHeight());
                PDPage page = new PDPage(pageBounds);
                document.addPage(page);

                float scale = Math.min(pageBounds.getWidth() / image.getWidth(),
                        pageBounds.getHeight() / image.getHeight());
                float imageWidth = image.getWidth() * scale;
                float imageHeight = image.getHeight() * scale;
                float x = (pageBounds.getWidth() - imageWidth) / 2;
                float y = (pageBounds.getHeight() - imageHeight) / 2;

                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.drawImage(LosslessFactory.createFromImage(document, image),
                            x, y, imageWidth, imageHeight);
                }
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private void sendScanResult(HttpExchange exchange, ScanResult result) throws IOException {
        String origBase64 = toBase64(result.getOriginalImage(), "jpg");
        String procBase64 = toBase64(result.getProcessedImage(), "png");

        Corners c = result.getCorners();
        String cornersJson = "null";
        if (c != null) {
            cornersJson = String.format("{\"tl\":{\"x\":%.1f,\"y\":%.1f},\"tr\":{\"x\":%.1f,\"y\":%.1f},\"br\":{\"x\":%.1f,\"y\":%.1f},\"bl\":{\"x\":%.1f,\"y\":%.1f}}",
                    c.getTopLeft().x, c.getTopLeft().y,
                    c.getTopRight().x, c.getTopRight().y,
                    c.getBottomRight().x, c.getBottomRight().y,
                    c.getBottomLeft().x, c.getBottomLeft().y);
        }

        int origW = result.getOriginalImage() != null ? result.getOriginalImage().getWidth() : 0;
        int origH = result.getOriginalImage() != null ? result.getOriginalImage().getHeight() : 0;
        int procW = result.getProcessedImage() != null ? result.getProcessedImage().getWidth() : 0;
        int procH = result.getProcessedImage() != null ? result.getProcessedImage().getHeight() : 0;

        String json = String.format("{" +
                        "\"success\":true," +
                        "\"originalWidth\":%d," +
                        "\"originalHeight\":%d," +
                        "\"scannedWidth\":%d," +
                        "\"scannedHeight\":%d," +
                        "\"corners\":%s," +
                        "\"filterMode\":\"%s\"," +
                        "\"gpuAccelerated\":%b," +
                        "\"processingTimeMs\":%d," +
                        "\"statusMessage\":\"%s\"," +
                        "\"originalImage\":\"%s\"," +
                        "\"scannedImage\":\"%s\"" +
                        "}",
                origW, origH, procW, procH,
                cornersJson,
                result.getFilterMode().name(),
                result.isGpuAccelerated(),
                result.getProcessingTimeMs(),
                escapeJson(result.getStatusMessage()),
                origBase64,
                procBase64
        );

        sendJson(exchange, 200, json);
    }

    private static String toBase64(BufferedImage img, String format) {
        if (img == null) return "";
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, format, baos);
            return "data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (Exception e) {
            return "";
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String extractString(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static List<String> extractStringArray(String json, String key) {
        Matcher array = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);
        if (!array.find()) return List.of();

        List<String> values = new ArrayList<>();
        Matcher strings = Pattern.compile("\"([A-Za-z0-9+/=]+)\"").matcher(array.group(1));
        while (strings.find()) {
            values.add(strings.group(1));
        }
        return values;
    }

    private static int extractInt(String json, String key, int def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9-]+)").matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : def;
    }

    private static double extractDouble(String json, String key, double def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9.-]+)").matcher(json);
        return m.find() ? Double.parseDouble(m.group(1)) : def;
    }

    private static Corners parseCorners(String json) {
        try {
            double tlx = extractCoord(json, "tl", "x");
            double tly = extractCoord(json, "tl", "y");
            double trx = extractCoord(json, "tr", "x");
            double try_ = extractCoord(json, "tr", "y");
            double brx = extractCoord(json, "br", "x");
            double bry = extractCoord(json, "br", "y");
            double blx = extractCoord(json, "bl", "x");
            double bly = extractCoord(json, "bl", "y");
            return new Corners(new Point(tlx, tly), new Point(trx, try_), new Point(brx, bry), new Point(blx, bly));
        } catch (Exception e) {
            return null;
        }
    }

    private static double extractCoord(String json, String corner, String axis) {
        Pattern p = Pattern.compile("\"" + corner + "\"\\s*:\\s*\\{[^}]*\"" + axis + "\"\\s*:\\s*([0-9.-]+)");
        Matcher m = p.matcher(json);
        if (m.find()) return Double.parseDouble(m.group(1));
        // Alternate order
        Pattern p2 = Pattern.compile("\"" + corner + "\"\\s*:\\s*\\{[^}]*\"" + (axis.equals("x") ? "y" : "x") + "\"\\s*:[^,]+,\\s*\"" + axis + "\"\\s*:\\s*([0-9.-]+)");
        Matcher m2 = p2.matcher(json);
        if (m2.find()) return Double.parseDouble(m2.group(1));
        return 0.0;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "");
    }
}
