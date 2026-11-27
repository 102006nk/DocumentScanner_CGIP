package com.scanner.web;

import com.scanner.backend.service.ScannerService;
import com.scanner.web.handler.ApiHandler;
import com.scanner.web.handler.StaticFileHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.logging.Logger;

/**
 * Embedded HTTP server hosting the Document Scanner Web Studio.
 */
public class WebServer {
    private static final Logger LOGGER = Logger.getLogger(WebServer.class.getName());

    private final int port;
    private final ScannerService scannerService;
    private final File samplesDir;
    private final ExecutorService scannerExecutor;
    private HttpServer server;

    public WebServer(int port, ScannerService scannerService, File samplesDir, ExecutorService scannerExecutor) {
        this.port = port;
        this.scannerService = scannerService;
        this.samplesDir = samplesDir;
        this.scannerExecutor = scannerExecutor;
    }

    public synchronized void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.setExecutor(scannerExecutor);

        // Contexts
        server.createContext("/api/", new ApiHandler(scannerService, samplesDir));
        server.createContext("/", new StaticFileHandler());

        server.start();
        LOGGER.info("Document Scanner Web Studio started at http://localhost:" + port);
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
            scannerExecutor.shutdown();
        }
    }

    public int getPort() {
        return port;
    }
}
