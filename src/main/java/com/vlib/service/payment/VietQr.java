package com.vlib.service.payment;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tạo chuỗi VietQR (chuẩn EMVCo của NAPAS) để app ngân hàng quét là ra sẵn người nhận, số tiền, nội dung.
 * Không gọi dịch vụ bên ngoài: chuỗi được ghép tại chỗ rồi QrController/ZXing vẽ thành ảnh.
 *
 * Cấu trúc (mỗi trường = mã 2 số + độ dài 2 số + giá trị):
 *   00 "01" | 01 "12" (QR động, có số tiền) | 38 thông tin người nhận (GUID A000000727, BIN + số TK, QRIBFTTA)
 *   53 "704" (VND) | 54 số tiền | 58 "VN" | 62.08 nội dung | 63 CRC16-CCITT
 */
public final class VietQr {

    private VietQr() { }

    /** Mã BIN (6 số) → tên ngân hàng. Chỉ các ngân hàng phổ biến; BIN theo danh sách NAPAS. */
    public static final Map<String, String> BANKS = new LinkedHashMap<>();
    static {
        BANKS.put("970422", "MB Bank (Quân đội)");
        BANKS.put("970436", "Vietcombank");
        BANKS.put("970415", "VietinBank");
        BANKS.put("970418", "BIDV");
        BANKS.put("970405", "Agribank");
        BANKS.put("970407", "Techcombank");
        BANKS.put("970416", "ACB");
        BANKS.put("970432", "VPBank");
        BANKS.put("970423", "TPBank");
        BANKS.put("970403", "Sacombank");
        BANKS.put("970441", "VIB");
        BANKS.put("970437", "HDBank");
        BANKS.put("970443", "SHB");
        BANKS.put("970448", "OCB");
        BANKS.put("970426", "MSB");
        BANKS.put("970440", "SeABank");
        BANKS.put("970431", "Eximbank");
        BANKS.put("970449", "LPBank");
        BANKS.put("970452", "KienlongBank");
        BANKS.put("970428", "Nam A Bank");
    }

    public static String bankName(String bin) {
        return bin == null ? "" : BANKS.getOrDefault(bin, bin);
    }

    /**
     * @param bin     mã BIN ngân hàng 6 số
     * @param account số tài khoản (chỉ chữ số / chữ cái)
     * @param amount  số tiền VND (> 0)
     * @param content nội dung chuyển khoản (tối đa 25 ký tự, không dấu)
     */
    public static String payload(String bin, String account, long amount, String content) {
        if (bin == null || !bin.matches("\\d{6}")) throw new IllegalArgumentException("Mã ngân hàng phải gồm 6 chữ số.");
        if (account == null || !account.matches("[A-Za-z0-9]{4,19}")) throw new IllegalArgumentException("Số tài khoản không hợp lệ.");
        if (amount <= 0 || amount > 9_999_999_999L) throw new IllegalArgumentException("Số tiền không hợp lệ.");
        String note = ascii(content);
        if (note.length() > 25) note = note.substring(0, 25);

        String beneficiary = tlv("00", bin) + tlv("01", account);
        String merchant = tlv("00", "A000000727") + tlv("01", beneficiary) + tlv("02", "QRIBFTTA");
        String body = tlv("00", "01")
                + tlv("01", "12")
                + tlv("38", merchant)
                + tlv("53", "704")
                + tlv("54", Long.toString(amount))
                + tlv("58", "VN")
                + (note.isEmpty() ? "" : tlv("62", tlv("08", note)))
                + "6304";
        return body + String.format("%04X", crc16(body));
    }

    private static String tlv(String id, String value) {
        int len = value.getBytes(StandardCharsets.UTF_8).length;
        if (len > 99) throw new IllegalArgumentException("Trường " + id + " quá dài.");
        return id + String.format("%02d", len) + value;
    }

    /** CRC-16/CCITT-FALSE: đa thức 0x1021, giá trị đầu 0xFFFF (chuẩn EMVCo). */
    public static int crc16(String s) {
        int crc = 0xFFFF;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return crc;
    }

    /** Bỏ dấu tiếng Việt, chỉ giữ chữ, số, khoảng trắng (nhiều ngân hàng không nhận ký tự khác). */
    public static String ascii(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D');
        return n.replaceAll("[^A-Za-z0-9 ]", "").replaceAll("\\s+", " ").trim();
    }
}
