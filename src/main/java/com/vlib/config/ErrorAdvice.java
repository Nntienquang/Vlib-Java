package com.vlib.config;

import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Bắt lỗi chung cho mọi Controller (US-54): ghi log kèm mã lỗi, hiện trang lỗi thân thiện
 * thay vì trang trắng có stack trace. API (/api/...) thì trả JSON.
 */
@ControllerAdvice
public class ErrorAdvice {

    private static final Logger LOG = Logger.getLogger(ErrorAdvice.class.getName());

    /** Sai kiểu tham số trên URL (/admin/books/abc/edit) hoặc thiếu tham số bắt buộc: coi như không tìm thấy trang. */
    @ExceptionHandler({ MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            org.springframework.web.servlet.NoHandlerFoundException.class, org.springframework.web.servlet.resource.NoResourceFoundException.class })
    public Object badRequest(Exception e, HttpServletRequest request, HttpServletResponse response) {
        if (isApi(request)) return json(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ.");
        response.setStatus(404);
        return new ModelAndView("error/404");
    }

    /** JSON gửi lên bị hỏng hoặc sai kiểu (API quét QR, chatbot). */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public Object unreadable(Exception e, HttpServletRequest request, HttpServletResponse response) {
        if (isApi(request)) return json(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ.");
        response.setStatus(400);
        return new ModelAndView("error/404");
    }

    /** Gửi sai kiểu dữ liệu, ví dụ form thường vào API chỉ nhận JSON: 415 thay vì 500. */
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public Object mediaType(Exception e, HttpServletRequest request, HttpServletResponse response) {
        if (isApi(request)) return json(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Dữ liệu gửi lên không hợp lệ.");
        response.setStatus(415);
        return new ModelAndView("error/404");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Object method(Exception e, HttpServletRequest request, HttpServletResponse response) {
        if (isApi(request)) return json(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức không được hỗ trợ.");
        response.setStatus(404);
        return new ModelAndView("error/404");
    }

    /** File tải lên quá 10 MB. */
    @ExceptionHandler({ MaxUploadSizeExceededException.class, MultipartException.class })
    public String upload(Exception e, RedirectAttributes ra) {
        ra.addFlashAttribute("toast", "File quá lớn hoặc bị lỗi. Mỗi file tối đa 10 MB.");
        ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/books";
    }

    @ExceptionHandler(Exception.class)
    public Object any(Exception e, HttpServletRequest request, HttpServletResponse response) {
        String id = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LOG.log(Level.SEVERE, "[" + id + "] Lỗi khi xử lý " + request.getMethod() + " " + request.getRequestURI(), e);
        String hint = rootMessage(e).contains("Không kết nối được MySQL")
                ? "Không kết nối được cơ sở dữ liệu. Kiểm tra MySQL đã chạy và mật khẩu trong db.properties." : null;
        if (isApi(request)) return json(HttpStatus.INTERNAL_SERVER_ERROR, hint != null ? hint : "Có lỗi xảy ra (mã " + id + ").");
        response.setStatus(500);
        ModelAndView mav = new ModelAndView("error/500");
        mav.addObject("errorId", id);
        mav.addObject("hint", hint);
        return mav;
    }

    private static boolean isApi(HttpServletRequest r) {
        return r.getRequestURI().substring(r.getContextPath().length()).startsWith("/api/");
    }

    private static ResponseEntity<Map<String, Object>> json(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("ok", false, "message", message));
    }

    private static String rootMessage(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable x = t; x != null; x = x.getCause()) sb.append(x.getMessage()).append(' ');
        return sb.toString();
    }
}
