package com.scanner.web;

import com.scanner.backend.service.ScannerService;

import java.awt.Desktop;
import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/**
 * Main entry point for running Document Scanner directly inside Google Chrome / web browser.
 */
public class WebLauncher {
    private static final Logger LOGGER = Logger.getLogger(WebLauncher.class.getName());

    public static void main(String[] args) {
        int port = 8080;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {}
        }

        File samplesDir = new File("samples").getAbsoluteFile();
        if (!samplesDir.exists() || !samplesDir.isDirectory() || samplesDir.list() == null || samplesDir.list().length == 0) {
            samplesDir = new File("../samples").getAbsoluteFile();
        }
        if (!samplesDir.exists() || !samplesDir.isDirectory() || samplesDir.list() == null || samplesDir.list().length == 0) {
            samplesDir = new File("C:/Users/namra/.gemini/antigravity/scratch/DocumentScanner/samples");
        }
        System.out.println("Samples directory resolved to: " + samplesDir.getAbsolutePath() + " (exists=" + samplesDir.exists() + ")");

        ExecutorService scannerExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "DocScanner-Web-Worker");
            thread.setDaemon(true);
            return thread;
        });
        ScannerService scannerService;
        try {
            scannerService = scannerExecutor.submit(ScannerService::new).get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            scannerExecutor.shutdownNow();
            LOGGER.severe("Interrupted while initializing the scanner service: " + ex.getMessage());
            return;
        } catch (ExecutionException ex) {
            scannerExecutor.shutdownNow();
            LOGGER.severe("Unable to initialize the scanner service: " + ex.getCause());
            return;
        }

        WebServer webServer = new WebServer(port, scannerService, samplesDir, scannerExecutor);

        try {
            webServer.start();

            String url = "http://localhost:" + port;
            System.out.println("===============================================================================");
            System.out.println(" 📄 Document Scanner Web Studio (Chrome Interface)");
            System.out.println(" Running at: " + url);
            for (String lanUrl : getLanUrls(port)) {
                System.out.println(" LAN access: " + lanUrl);
            }
            System.out.println(" Hardware:  " + (scannerService.isGpuAccelerated() ? "⚡ GPU Active (OpenGL 3.3 Shader FBO)" : "⚙ CPU Fallback (OpenCV)"));
            System.out.println(" Opening in Google Chrome...");
            System.out.println("===============================================================================");

            // Automatically open Google Chrome
            openInChrome(url);

            // Keep main thread alive
            Thread.currentThread().join();
        } catch (Exception e) {
            LOGGER.severe("Web server error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static List<String> getLanUrls(int port) throws SocketException {
        List<String> urls = new ArrayList<>();
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        while (interfaces != null && interfaces.hasMoreElements()) {
            NetworkInterface networkInterface = interfaces.nextElement();
            if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                continue;
            }
            Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
            while (addresses.hasMoreElements()) {
                InetAddress address = addresses.nextElement();
                if (address instanceof Inet4Address && !address.isLoopbackAddress() && !address.isLinkLocalAddress()) {
                    urls.add("http://" + address.getHostAddress() + ":" + port);
                }
            }
        }
        if (urls.isEmpty()) {
            urls.add("LAN address not detected; find this computer's IPv4 address and use http://<address>:" + port);
        }
        return urls;
    }

    private static void openInChrome(String url) {
        try {
            // First try launching chrome specifically on Windows
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                try {
                    new ProcessBuilder("cmd", "/c", "start", "chrome", url).start();
                    return;
                } catch (Exception ignored) {}
            } else if (os.contains("mac")) {
                try {
                    new ProcessBuilder("open", "-a", "Google Chrome", url).start();
                    return;
                } catch (Exception ignored) {}
            } else if (os.contains("nix") || os.contains("nux")) {
                try {
                    new ProcessBuilder("google-chrome", url).start();
                    return;
                } catch (Exception ignored) {}
            }

            // Fallback to system default browser
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
            }
        } catch (Exception e) {
            System.out.println("Could not auto-launch browser. Please open Chrome manually and navigate to: " + url);
        }
    }
}
