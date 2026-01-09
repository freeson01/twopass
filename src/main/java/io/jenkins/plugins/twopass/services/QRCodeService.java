package io.jenkins.plugins.twopass.services;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;
import java.util.logging.Level;
import java.util.Base64;

public class QRCodeService {
    
    private static final Logger LOGGER = Logger.getLogger(QRCodeService.class.getName());
    private static final int QR_CODE_SIZE = 200;
    private static final int BORDER_SIZE = 1;
    
    private static QRCodeService instance;
    
    private QRCodeService() {
    }
    
    public static synchronized QRCodeService getInstance() {
        if (instance == null) {
            instance = new QRCodeService();
        }
        return instance;
    }
    
    public String generateQRCodeBase64(String qrCodeData) {
        try {
            BitMatrix bitMatrix = generateQRCodeMatrix(qrCodeData);
            BufferedImage qrImage = createQRCodeImage(bitMatrix);
            
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            ImageIO.write(qrImage, "PNG", outputStream);
            byte[] imageBytes = outputStream.toByteArray();
            
            return Base64.getEncoder().encodeToString(imageBytes);
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to generate QR code", e);
            return null;
        }
    }
    
    public BufferedImage generateQRCodeImage(String qrCodeData) {
        try {
            BitMatrix bitMatrix = generateQRCodeMatrix(qrCodeData);
            return createQRCodeImage(bitMatrix);
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to generate QR code image", e);
            return null;
        }
    }
    
    private BitMatrix generateQRCodeMatrix(String qrCodeData) throws WriterException {
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.MARGIN, BORDER_SIZE);
        
        return qrCodeWriter.encode(qrCodeData, BarcodeFormat.QR_CODE, QR_CODE_SIZE, QR_CODE_SIZE, hints);
    }
    
    private BufferedImage createQRCodeImage(BitMatrix bitMatrix) {
        int width = bitMatrix.getWidth();
        int height = bitMatrix.getHeight();
        
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(Color.BLACK);
        
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (bitMatrix.get(x, y)) {
                    graphics.fillRect(x, y, 1, 1);
                }
            }
        }
        
        graphics.dispose();
        return image;
    }
    
    public String generateTOTPUrl(String username, String secret, String issuer) {
        if (username == null || secret == null) {
            throw new IllegalArgumentException("Username and secret cannot be null");
        }
        
        if (issuer == null || issuer.trim().isEmpty()) {
            issuer = "Jenkins";
        }
        
        String encodedUsername = urlEncode(username);
        String encodedIssuer = urlEncode(issuer);
        
        return String.format(
            "otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=6&period=30",
            encodedIssuer, encodedUsername, secret, encodedIssuer
        );
    }
    
    public String generateQRCodeDataUri(String qrCodeData) {
        String base64Image = generateQRCodeBase64(qrCodeData);
        
        if (base64Image != null) {
            return "data:image/png;base64," + base64Image;
        }
        
        return null;
    }
    
    public String generateTOTPQRCodeDataUri(String username, String secret) {
        try {
            String totpUrl = generateTOTPUrl(username, secret, "Jenkins");
            return generateQRCodeDataUri(totpUrl);
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to generate TOTP QR code for user: " + username, e);
            return null;
        }
    }
    
    private String urlEncode(String str) {
        if (str == null) {
            return "";
        }
        
        return str.replace(" ", "%20")
                    .replace(":", "%3A")
                    .replace("/", "%2F")
                    .replace("?", "%3F")
                    .replace("#", "%23")
                    .replace("[", "%5B")
                    .replace("]", "%5D")
                    .replace("@", "%40");
    }
    
    public boolean isQRCodeGenerationAvailable() {
        try {
            String testData = "test";
            String result = generateQRCodeBase64(testData);
            return result != null && !result.isEmpty();
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "QR code generation not available", e);
            return false;
        }
    }
}
