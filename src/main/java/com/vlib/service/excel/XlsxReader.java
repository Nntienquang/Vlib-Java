package com.vlib.service.excel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Đọc sheet đầu tiên của file .xlsx thành danh sách dòng, mỗi dòng là danh sách chuỗi.
 * Dùng thư viện chuẩn: java.util.zip để giải nén, StAX (javax.xml.stream) để đọc XML.
 * Hỗ trợ chữ (sharedStrings, inlineStr), số và ô công thức đã có giá trị. Ô số nguyên
 * như ISBN 9780132350884 được trả về đúng dạng chữ số, không thành 9.78E12.
 */
public final class XlsxReader {

    private static final long MAX_PART = 20L * 1024 * 1024;   // chặn file nén "bom"

    private XlsxReader() { }

    public static List<List<String>> readFirstSheet(InputStream input) throws IOException {
        Map<String, byte[]> parts = unzip(input);
        if (!parts.containsKey("xl/workbook.xml")) throw new IOException("File không phải Excel .xlsx hợp lệ.");
        List<String> shared = parts.containsKey("xl/sharedStrings.xml") ? sharedStrings(parts.get("xl/sharedStrings.xml")) : List.of();
        String sheetPath = firstSheetPath(parts);
        byte[] sheet = parts.get(sheetPath);
        if (sheet == null) throw new IOException("Không tìm thấy sheet đầu tiên trong file.");
        return rows(sheet, shared);
    }

    private static Map<String, byte[]> unzip(InputStream input) throws IOException {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName();
                if (!name.endsWith(".xml") && !name.endsWith(".rels")) continue;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                long total = 0;
                int n;
                while ((n = zip.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_PART) throw new IOException("File Excel quá lớn.");
                    bos.write(buf, 0, n);
                }
                parts.put(name.startsWith("/") ? name.substring(1) : name, bos.toByteArray());
            }
        } catch (IllegalArgumentException ex) {
            throw new IOException("File không phải Excel .xlsx hợp lệ.");
        }
        return parts;
    }

    /** workbook.xml -> r:id của sheet đầu -> workbook.xml.rels -> đường dẫn file sheet. */
    private static String firstSheetPath(Map<String, byte[]> parts) throws IOException {
        String rid = null;
        try {
            XMLStreamReader x = xml(parts.get("xl/workbook.xml"));
            while (x.hasNext()) {
                if (x.next() == XMLStreamConstants.START_ELEMENT && "sheet".equals(x.getLocalName())) {
                    for (int i = 0; i < x.getAttributeCount(); i++) {
                        if ("id".equals(x.getAttributeLocalName(i))) rid = x.getAttributeValue(i);
                    }
                    break;
                }
            }
            byte[] rels = parts.get("xl/_rels/workbook.xml.rels");
            if (rid != null && rels != null) {
                x = xml(rels);
                while (x.hasNext()) {
                    if (x.next() == XMLStreamConstants.START_ELEMENT && "Relationship".equals(x.getLocalName())
                            && rid.equals(x.getAttributeValue(null, "Id"))) {
                        String target = x.getAttributeValue(null, "Target");
                        return target.startsWith("/") ? target.substring(1) : "xl/" + target;
                    }
                }
            }
        } catch (XMLStreamException e) {
            throw new IOException("Không đọc được cấu trúc file Excel.", e);
        }
        return "xl/worksheets/sheet1.xml";
    }

    private static List<String> sharedStrings(byte[] data) throws IOException {
        List<String> list = new ArrayList<>();
        try {
            XMLStreamReader x = xml(data);
            StringBuilder cur = null;
            while (x.hasNext()) {
                int ev = x.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    if ("si".equals(x.getLocalName())) cur = new StringBuilder();
                    else if ("t".equals(x.getLocalName()) && cur != null) cur.append(x.getElementText());
                    else if ("rPh".equals(x.getLocalName())) skip(x);   // phiên âm tiếng Nhật, bỏ qua
                } else if (ev == XMLStreamConstants.END_ELEMENT && "si".equals(x.getLocalName())) {
                    list.add(cur == null ? "" : cur.toString());
                    cur = null;
                }
            }
        } catch (XMLStreamException e) {
            throw new IOException("Không đọc được chữ trong file Excel.", e);
        }
        return list;
    }

    private static List<List<String>> rows(byte[] data, List<String> shared) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        try {
            XMLStreamReader x = xml(data);
            List<String> row = null;
            String type = null, ref = null;
            StringBuilder value = null;
            while (x.hasNext()) {
                int ev = x.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    switch (x.getLocalName()) {
                        case "row" -> {
                            row = new ArrayList<>();
                            String r = x.getAttributeValue(null, "r");
                            if (r != null) while (rows.size() < Integer.parseInt(r) - 1) rows.add(new ArrayList<>());
                        }
                        case "c" -> { type = x.getAttributeValue(null, "t"); ref = x.getAttributeValue(null, "r"); value = new StringBuilder(); }
                        case "v" -> { if (value != null) value.append(x.getElementText()); }
                        case "t" -> { if (value != null) value.append(x.getElementText()); }
                        default -> { }
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    if ("c".equals(x.getLocalName()) && row != null) {
                        int col = ref == null ? row.size() : colIndex(ref);
                        while (row.size() < col) row.add("");
                        row.add(convert(type, value == null ? "" : value.toString(), shared));
                        value = null;
                    } else if ("row".equals(x.getLocalName()) && row != null) {
                        rows.add(row);
                        row = null;
                    }
                }
            }
        } catch (XMLStreamException | NumberFormatException e) {
            throw new IOException("Không đọc được dữ liệu trong sheet.", e);
        }
        return rows;
    }

    private static String convert(String type, String raw, List<String> shared) {
        if ("s".equals(type)) {
            int i = Integer.parseInt(raw.trim());
            return i >= 0 && i < shared.size() ? shared.get(i).trim() : "";
        }
        if ("b".equals(type)) return "1".equals(raw) ? "TRUE" : "FALSE";
        if (type == null || "n".equals(type)) {
            String r = raw.trim();
            if (r.isEmpty()) return "";
            try { return new BigDecimal(r).stripTrailingZeros().toPlainString(); } catch (NumberFormatException e) { return r; }
        }
        return raw.trim();    // inlineStr, str (công thức), e (lỗi)
    }

    /** "C12" -> 2 */
    static int colIndex(String ref) {
        int n = 0;
        for (char ch : ref.toCharArray()) {
            if (!Character.isLetter(ch)) break;
            n = n * 26 + (Character.toUpperCase(ch) - 'A' + 1);
        }
        return n - 1;
    }

    private static XMLStreamReader xml(byte[] data) throws XMLStreamException {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);                  // chặn tấn công XXE
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return f.createXMLStreamReader(new ByteArrayInputStream(data));
    }

    private static void skip(XMLStreamReader x) throws XMLStreamException {
        int depth = 1;
        while (depth > 0 && x.hasNext()) {
            int ev = x.next();
            if (ev == XMLStreamConstants.START_ELEMENT) depth++;
            else if (ev == XMLStreamConstants.END_ELEMENT) depth--;
        }
    }
}
