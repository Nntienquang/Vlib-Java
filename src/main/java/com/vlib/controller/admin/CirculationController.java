package com.vlib.controller.admin;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.vlib.service.Fmt;
import com.vlib.service.LibraryService;

/** Trang quét QR. Xử lý mượn/trả nằm ở api/CirculationApiController (AJAX). */
@Controller
public class CirculationController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/circulation")
    public String page(Model model) {
        model.addAttribute("dueDatePreview", Fmt.date(lib.dueDateFromToday()));
        return "admin/circulation";
    }
}
