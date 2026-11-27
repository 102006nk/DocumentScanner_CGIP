package com.scanner.backend.util;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleGeneratorTest {

    @Test
    void generateSampleImages() throws IOException {
        File samplesDir = new File("../samples");
        if (!samplesDir.exists()) {
            samplesDir = new File("samples");
        }
        if (!samplesDir.exists()) {
            samplesDir.mkdirs();
        }

        // 1. Generate tilted receipt on dark desk background
        BufferedImage receipt = createTiltedDocument("STORE RECEIPT #4829", true, false);
        File receiptFile = new File(samplesDir, "sample_receipt.jpg");
        ImageIO.write(receipt, "jpg", receiptFile);
        assertTrue(receiptFile.exists());

        // 2. Generate contract with signature and stamp
        BufferedImage contract = createTiltedDocument("SOFTWARE SERVICE AGREEMENT", false, true);
        File contractFile = new File(samplesDir, "sample_contract.png");
        ImageIO.write(contract, "png", contractFile);
        assertTrue(contractFile.exists());

        // 3. Generate document with cast shadow across it
        BufferedImage shadowDoc = createDocumentWithShadow("CONFIDENTIAL MEMORANDUM");
        File shadowFile = new File(samplesDir, "sample_shadow.jpg");
        ImageIO.write(shadowDoc, "jpg", shadowFile);
        assertTrue(shadowFile.exists());

        // 4. Generate multi-document scene (two business cards side-by-side)
        BufferedImage multiDoc = createMultiDocumentScene();
        File multiFile = new File(samplesDir, "sample_multi_doc.jpg");
        ImageIO.write(multiDoc, "jpg", multiFile);
        assertTrue(multiFile.exists());
    }

    private BufferedImage createTiltedDocument(String title, boolean isReceipt, boolean hasSignature) {
        int w = 1200;
        int h = 900;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Dark textured desk background
        g.setColor(new Color(38, 35, 34));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(48, 44, 42));
        for (int i = 0; i < w; i += 40) {
            g.drawLine(i, 0, i, h);
        }

        // Document quad (tilted in perspective)
        int docW = isReceipt ? 380 : 540;
        int docH = isReceipt ? 680 : 720;
        BufferedImage docImg = new BufferedImage(docW, docH, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D dg = docImg.createGraphics();
        dg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        dg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // White paper background with slight warm tint
        dg.setColor(new Color(250, 249, 246));
        dg.fillRect(0, 0, docW, docH);

        // Document header
        dg.setColor(Color.BLACK);
        dg.setFont(new Font("SansSerif", Font.BOLD, 18));
        dg.drawString(title, 25, 45);

        dg.setFont(new Font("Monospaced", Font.PLAIN, 12));
        dg.setColor(new Color(50, 50, 50));
        dg.drawString("Date: 2026-11-22  Time: 14:30:15", 25, 75);
        dg.drawString("Terminal ID: #882194  Cashier: Alice", 25, 95);
        dg.drawLine(25, 110, docW - 25, 110);

        // Line items / text
        int y = 135;
        if (isReceipt) {
            String[] items = {
                    "1x Espresso Roast              $4.50",
                    "2x Blueberry Scones           $8.00",
                    "1x Organic Whole Milk         $3.25",
                    "1x Dark Roast Beans (250g)   $14.00",
                    "3x Cinnamon Rolls             $9.75",
                    "Subtotal                     $39.50",
                    "Tax (8.25%)                   $3.26",
                    "TOTAL                        $42.76"
            };
            for (String item : items) {
                if (item.startsWith("TOTAL")) {
                    dg.setFont(new Font("Monospaced", Font.BOLD, 14));
                    dg.drawLine(25, y - 10, docW - 25, y - 10);
                }
                dg.drawString(item, 25, y);
                y += 28;
            }

            // Red PAID Stamp
            dg.setColor(new Color(220, 38, 38, 200));
            dg.setFont(new Font("SansSerif", Font.BOLD, 28));
            AffineTransform old = dg.getTransform();
            dg.rotate(Math.toRadians(-18), docW / 2.0, y + 50);
            dg.drawRoundRect(docW / 2 - 80, y + 25, 160, 50, 10, 10);
            dg.drawString("PAID", docW / 2 - 40, y + 60);
            dg.setTransform(old);
        } else {
            // Legal contract paragraphs
            dg.setFont(new Font("Serif", Font.PLAIN, 13));
            String[] paragraphs = {
                    "1. PURPOSE & SCOPE OF SERVICES",
                    "The Provider agrees to deliver advanced Computer Graphics and Image",
                    "Processing software modules including real-time document boundary",
                    "detection, homography rectification, and offscreen GLSL GPU shaders.",
                    "",
                    "2. TECHNICAL SPECIFICATIONS",
                    "The system operates with native Java 25 release standards, OpenJFX UI,",
                    "cross-platform OpenCV bundled native binaries, and offscreen GLFW OpenGL 3.3.",
                    "",
                    "3. ACCEPTANCE AND SIGN-OFF",
                    "All deliverables must pass strict automated unit testing for corner ordering",
                    "and perspective transformations without throwing unhandled exceptions."
            };
            for (String p : paragraphs) {
                if (p.startsWith("1.") || p.startsWith("2.") || p.startsWith("3.")) {
                    dg.setFont(new Font("Serif", Font.BOLD, 13));
                } else {
                    dg.setFont(new Font("Serif", Font.PLAIN, 12));
                }
                dg.drawString(p, 30, y);
                y += 22;
            }

            if (hasSignature) {
                // Blue ink signature
                dg.setColor(new Color(30, 58, 138));
                dg.setFont(new Font("SansSerif", Font.ITALIC, 22));
                dg.drawString("Johnathan S. Doe", 60, docH - 80);
                dg.setColor(Color.DARK_GRAY);
                dg.drawLine(50, docH - 65, 250, docH - 65);
                dg.drawString("Authorized Signature", 50, docH - 45);

                // Blue corporate stamp
                dg.setColor(new Color(2, 132, 199, 180));
                dg.drawOval(docW - 160, docH - 120, 100, 100);
                dg.drawOval(docW - 150, docH - 110, 80, 80);
                dg.setFont(new Font("SansSerif", Font.BOLD, 10));
                dg.drawString("VERIFIED SEAL", docW - 146, docH - 65);
            }
        }
        dg.dispose();

        // Render document tilted onto the scene
        AffineTransform tx = new AffineTransform();
        tx.translate(w * 0.28, h * 0.12);
        tx.rotate(Math.toRadians(8.5), docW / 2.0, docH / 2.0);

        // Document drop shadow
        AffineTransform shadowTx = new AffineTransform(tx);
        shadowTx.translate(14, 18);
        g.setColor(new Color(0, 0, 0, 90));
        Path2D shadowQuad = new Path2D.Double();
        shadowQuad.moveTo(0, 0);
        shadowQuad.lineTo(docW, 0);
        shadowQuad.lineTo(docW, docH);
        shadowQuad.lineTo(0, docH);
        shadowQuad.closePath();
        shadowQuad.transform(shadowTx);
        g.fill(shadowQuad);

        // Draw tilted document
        g.drawImage(docImg, tx, null);
        g.dispose();

        return img;
    }

    private BufferedImage createDocumentWithShadow(String title) {
        BufferedImage base = createTiltedDocument(title, false, true);
        Graphics2D g = base.createGraphics();

        // Diagonal shadow gradient across the page (simulating phone shadow)
        GradientPaint gp = new GradientPaint(
                200, 100, new Color(0, 0, 0, 160),
                650, 600, new Color(0, 0, 0, 0)
        );
        g.setPaint(gp);
        g.fillRect(0, 0, base.getWidth(), base.getHeight());
        g.dispose();

        return base;
    }

    private BufferedImage createMultiDocumentScene() {
        int w = 1200;
        int h = 800;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(30, 30, 35));
        g.fillRect(0, 0, w, h);

        // Card 1
        BufferedImage card1 = createCard("TECH CORP INC.", "Senior Software Architect", "Alice Vance");
        AffineTransform tx1 = new AffineTransform();
        tx1.translate(120, 200);
        tx1.rotate(Math.toRadians(-6));
        g.drawImage(card1, tx1, null);

        // Card 2
        BufferedImage card2 = createCard("GLOBAL LOGISTICS", "Director of Engineering", "Bob Martinez");
        AffineTransform tx2 = new AffineTransform();
        tx2.translate(650, 220);
        tx2.rotate(Math.toRadians(7));
        g.drawImage(card2, tx2, null);

        g.dispose();
        return img;
    }

    private BufferedImage createCard(String company, String title, String name) {
        int cw = 400;
        int ch = 250;
        BufferedImage card = new BufferedImage(cw, ch, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = card.createGraphics();
        g.setColor(new Color(252, 252, 252));
        g.fillRect(0, 0, cw, ch);

        g.setColor(new Color(37, 99, 235));
        g.fillRect(0, 0, 12, ch);

        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString(company, 30, 50);

        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString(name, 30, 110);

        g.setColor(Color.GRAY);
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.drawString(title, 30, 135);
        g.drawString("contact@example.com | +1 (555) 019-2834", 30, 200);

        g.dispose();
        return card;
    }
}
