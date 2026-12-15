package com.vlib.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.vlib.service.LibraryService;

@Controller
public class HomeController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("newBooks", lib.newBooks(6));
        model.addAttribute("popularBooks", lib.popularBooks(6));
        model.addAttribute("stats", lib.stats());
        model.addAttribute("categoryCounts", lib.categoryCounts());
        return "home"; // -> /WEB-INF/views/home.jsp
    }
}
