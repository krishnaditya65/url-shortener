package com.example.url_shortener.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.Map;

/**
 * Renders QR codes as PNG bytes using ZXing. Error-correction level Q keeps
 * codes scannable even when ~25% of the symbol is obscured.
 */
@Service
public class QrCodeService {

    public byte[] generateQrCodePng(String contentToEncode, int requestedSizePixels) {
        try {
            BitMatrix qrBitMatrix = new QRCodeWriter().encode(
                    contentToEncode,
                    BarcodeFormat.QR_CODE,
                    requestedSizePixels,
                    requestedSizePixels,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.Q));
            ByteArrayOutputStream pngOutputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(qrBitMatrix, "PNG", pngOutputStream);
            return pngOutputStream.toByteArray();
        } catch (Exception qrEncodingException) {
            throw new IllegalStateException("Failed to render QR code", qrEncodingException);
        }
    }
}
