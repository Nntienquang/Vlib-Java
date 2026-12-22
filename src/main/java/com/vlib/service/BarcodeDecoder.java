package com.vlib.service;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.GenericMultipleBarcodeReader;

/**
 * Giải mã ảnh chụp từ camera trên máy chủ bằng ZXing (bản Java, đầy đủ hơn bản JavaScript trong trình duyệt).
 * Trình duyệt gửi khung hình ở độ phân giải gốc của webcam; máy chủ thử nhiều cách (2 bộ nhị phân hóa,
 * phóng to vùng giữa, xoay 90 độ) và trả về MỌI mã đọc được trong ảnh, ví dụ cả ISBN 978... lẫn mã 893... in cạnh nhau.
 */
public final class BarcodeDecoder {

    private BarcodeDecoder() { }

    private static final Map<DecodeHintType, Object> HINTS = new EnumMap<>(DecodeHintType.class);
    static {
        HINTS.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        HINTS.put(DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.EAN_13, BarcodeFormat.UPC_A,
                BarcodeFormat.CODE_128, BarcodeFormat.QR_CODE));
        HINTS.put(DecodeHintType.ALSO_INVERTED, Boolean.TRUE);
    }

    /** @return danh sách {format, text} không trùng, theo thứ tự đọc được; rỗng nếu không thấy mã nào. */
    public static List<Map<String, String>> decode(byte[] image) {
        Map<String, String> found = new LinkedHashMap<>();
        BufferedImage img;
        try {
            img = ImageIO.read(new ByteArrayInputStream(image));
        } catch (Exception e) {
            return List.of();
        }
        if (img == null) return List.of();

        img = toRgb(img);
        if (img.getWidth() > 1600) {   // ảnh 4K từ điện thoại: thu về 1600px cho nhanh, vẫn đủ nét
            double f = 1600.0 / img.getWidth();
            BufferedImage d = new BufferedImage(1600, (int) (img.getHeight() * f), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = d.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, 0, 0, d.getWidth(), d.getHeight(), null);
            g.dispose();
            img = d;
        }
        List<BufferedImage> variants = new ArrayList<>();
        variants.add(img);
        // Vùng khung ngắm phóng to 2-3 lần + làm nét: vạch mảnh trên webcam độ nét thấp mới tách được
        int w = img.getWidth(), h = img.getHeight();
        BufferedImage center = img.getSubimage(w / 10, h / 5, w * 4 / 5, h * 3 / 5);
        int k = Math.max(2, Math.min(3, 2400 / Math.max(1, center.getWidth())));
        variants.add(enhance(scale(center, k)));
        variants.add(enhance(scale(img, 2)));
        variants.add(rotate90(img));

        for (BufferedImage v : variants) {
            tryDecode(v, found);
            if (found.size() >= 2) break;   // đủ ISBN + mã 893 thì dừng cho nhanh
        }
        // Cửa sổ trượt: các ô 1/2 x 1/2 chồng nhau trong vùng khung ngắm, mỗi ô phóng ~1000px + tăng tương phản.
        // Mã vạch nhỏ trên webcam chỉ đọc được khi chiếm phần lớn ảnh.
        if (!hasBookCode(found)) {
            int tw = center.getWidth() / 2, th = center.getHeight() / 2;
            outer:
            for (int y = 0; y + th <= center.getHeight(); y += th / 2) {
                for (int x = 0; x + tw <= center.getWidth(); x += tw / 2) {
                    BufferedImage tile = center.getSubimage(x, y, tw, th);
                    int kk = Math.max(2, Math.min(5, 1000 / Math.max(1, tw)));
                    tryDecode(enhance(scale(tile, kk)), found);
                    if (hasBookCode(found) && found.size() >= 2) break outer;
                }
            }
        }
        List<Map<String, String>> out = new ArrayList<>();
        found.forEach((text, fmt) -> out.add(Map.of("text", text, "format", fmt)));
        return out;
    }

    private static void tryDecode(BufferedImage v, Map<String, String> found) {
        LuminanceSource src = new BufferedImageLuminanceSource(v);
        for (BinaryBitmap bmp : List.of(new BinaryBitmap(new HybridBinarizer(src)), new BinaryBitmap(new GlobalHistogramBinarizer(src)))) {
            try {
                for (Result r : new GenericMultipleBarcodeReader(new MultiFormatReader()).decodeMultiple(bmp, HINTS)) {
                    found.putIfAbsent(r.getText(), r.getBarcodeFormat().name());
                }
            } catch (NotFoundException ignored) {
                // thử cách tiếp theo
            }
        }
    }

    private static boolean hasBookCode(Map<String, String> found) {
        return found.keySet().stream().anyMatch(t -> t.matches("\\d{8}|\\d{12,13}"));
    }

    /**
     * Làm rõ mã vạch giống OpenCV: tăng tương phản 1.8 lần quanh độ sáng trung bình, rồi unsharp mask
     * (ảnh + 2 x (ảnh - GaussianBlur sigma 3), bỏ qua chênh lệch nhỏ hơn 2 để không khuếch đại nhiễu).
     */
    static BufferedImage enhance(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight(), n = w * h;
        int[] px = src.getRGB(0, 0, w, h, null, 0, w);
        float[] g = new float[n];
        double sum = 0;
        for (int i = 0; i < n; i++) { g[i] = lum(px[i]); sum += g[i]; }
        float mean = (float) (sum / n);
        for (int i = 0; i < n; i++) g[i] = clamp(mean + 1.8f * (g[i] - mean));
        float[] blur = gaussian(g, w, h, 3f);
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        byte[] out = ((java.awt.image.DataBufferByte) dst.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < n; i++) {
            float d = g[i] - blur[i];
            out[i] = (byte) (int) (Math.abs(d) > 2 ? clamp(g[i] + 2f * d) : g[i]);
        }
        return dst;
    }

    private static float clamp(float v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    /** Gaussian blur tách được (ngang rồi dọc). */
    private static float[] gaussian(float[] in, int w, int h, float sigma) {
        int r = (int) Math.ceil(sigma * 3);
        float[] k = new float[2 * r + 1];
        float ks = 0;
        for (int i = -r; i <= r; i++) { k[i + r] = (float) Math.exp(-(i * i) / (2 * sigma * sigma)); ks += k[i + r]; }
        for (int i = 0; i < k.length; i++) k[i] /= ks;
        float[] tmp = new float[in.length], out = new float[in.length];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                float acc = 0;
                for (int i = -r; i <= r; i++) acc += k[i + r] * in[row + Math.min(w - 1, Math.max(0, x + i))];
                tmp[row + x] = acc;
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float acc = 0;
                for (int i = -r; i <= r; i++) acc += k[i + r] * tmp[Math.min(h - 1, Math.max(0, y + i)) * w + x];
                out[y * w + x] = acc;
            }
        }
        return out;
    }

    private static int lum(int p) {
        return (((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000;
    }

    private static BufferedImage scale(BufferedImage src, int k) {
        BufferedImage dst = new BufferedImage(src.getWidth() * k, src.getHeight() * k, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, dst.getWidth(), dst.getHeight(), null);
        g.dispose();
        return dst;
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    private static BufferedImage rotate90(BufferedImage src) {
        BufferedImage dst = new BufferedImage(src.getHeight(), src.getWidth(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.translate(src.getHeight(), 0);
        g.rotate(Math.PI / 2);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }
}
