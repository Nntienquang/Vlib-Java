package com.vlib.controller.admin;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.vlib.service.LibraryService;

@Controller
public class DashboardController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin")
    public String dashboard(Model model) {
        model.addAttribute("stats", lib.stats());
        model.addAttribute("monthlyLabelsJson", lib.monthlyLabelsJson());
        model.addAttribute("monthlyValuesJson", lib.monthlyValuesJson());
        model.addAttribute("topBooks", lib.topBooks(5));
        model.addAttribute("overdueLoans", lib.overdueLoans().stream().limit(5).toList());
        model.addAttribute("activities", lib.recentActivities());
        model.addAttribute("categoryStats", lib.categoryStats());
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", new Locale("vi", "VN")));
        model.addAttribute("today", Character.toUpperCase(today.charAt(0)) + today.substring(1));
        return "admin/dashboard";
    }
}
