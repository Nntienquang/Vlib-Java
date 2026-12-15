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

/** Sinh ảnh PNG mã QR bằng ZXing: <img src="${ctx}/qr/BK000102"> */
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
}
