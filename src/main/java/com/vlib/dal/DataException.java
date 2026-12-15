package com.vlib.dal;

/** Lỗi khi thao tác CSDL. Bọc SQLException để Controller không phải try-catch. */
public class DataException extends IllegalStateException {
    private static final long serialVersionUID = 1L;

    public DataException(Throwable cause) {
        super("Lỗi CSDL: " + cause.getMessage(), cause);
    }

    public DataException(String message) {
        super(message);
    }
}
