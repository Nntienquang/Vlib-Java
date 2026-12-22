package com.vlib.controller;

import java.io.ByteArrayOutputStream;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

/**
 * Sinh ảnh PNG bằng ZXing:
 *  - Mã QR:      <img src="${ctx}/qr/BK000102">       (camera điện thoại, máy quét 2D)
 *  - Mã vạch 1D: <img src="${ctx}/qr/bar/BK000102">   (Code 128, máy quét laser/USB giá rẻ chỉ đọc loại này)
 *  - Mã vạch bìa: <img src="${ctx}/qr/ean/9780132350884"> (EAN-13/EAN-8/UPC-A như in trên bìa sách thật)
 */
@Controller
public class QrController {

    @GetMapping("/qr/{code}")
    public ResponseEntity<byte[]> qr(@PathVariable String code) throws Exception {
        if (!code.matches("[A-Za-z0-9-]{1,40}")) return ResponseEntity.badRequest().build();
        BitMatrix matrix = new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 240, 240, Map.of(EncodeHintType.MARGIN, 1));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(30)))
                .body(out.toByteArray());
    }

    @GetMapping("/qr/bar/{code}")
    public ResponseEntity<byte[]> barcode(@PathVariable String code) throws Exception {
        if (!code.matches("[A-Za-z0-9-]{1,40}")) return ResponseEntity.badRequest().build();
        BitMatrix matrix = new com.google.zxing.oned.Code128Writer().encode(code, BarcodeFormat.CODE_128, 360, 90, Map.of(EncodeHintType.MARGIN, 10));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(30)))
                .body(out.toByteArray());
    }

    /** Vẽ lại mã vạch in trên bìa (ISBN-13 hoặc mã 893...) để in thử / quét trên màn hình khi không có sách thật. */
    @GetMapping("/qr/ean/{code}")
    public ResponseEntity<byte[]> ean(@PathVariable String code) throws Exception {
        String d = code.replace("-", "");
        BitMatrix matrix;
        Map<EncodeHintType, Object> hints = Map.of(EncodeHintType.MARGIN, 12);
        if (d.matches("\\d{13}") && eanValid(d)) matrix = new com.google.zxing.oned.EAN13Writer().encode(d, BarcodeFormat.EAN_13, 380, 120, hints);
        else if (d.matches("\\d{8}") && eanValid(d)) matrix = new com.google.zxing.oned.EAN8Writer().encode(d, BarcodeFormat.EAN_8, 260, 120, hints);
        else if (d.matches("\\d{12}") && eanValid("0" + d)) matrix = new com.google.zxing.oned.UPCAWriter().encode(d, BarcodeFormat.UPC_A, 380, 120, hints);
        else if (d.matches("[0-9X]{1,20}")) matrix = new com.google.zxing.oned.Code128Writer().encode(d, BarcodeFormat.CODE_128, 380, 120, hints);
        else return ResponseEntity.badRequest().build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(30))).body(out.toByteArray());
    }

    /** Kiểm tra số kiểm tra EAN (chữ số cuối). */
    static boolean eanValid(String d) {
        int sum = 0, n = d.length();
        for (int i = 0; i < n - 1; i++) sum += (d.charAt(i) - '0') * (((n - 1 - i) % 2 == 1) ? 3 : 1);
        return (10 - sum % 10) % 10 == d.charAt(n - 1) - '0';
    }
}
