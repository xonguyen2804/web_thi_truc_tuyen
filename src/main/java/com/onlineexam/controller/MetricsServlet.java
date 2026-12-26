package com.onlineexam.controller;

import java.io.IOException;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.onlineexam.service.SystemMonitor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Controller
@RequestMapping("/api/metrics")
public class MetricsServlet{

    private final SystemMonitor systemMonitor = new SystemMonitor();

    @GetMapping
    public void doGet(
            HttpServletRequest request,
            HttpServletResponse response)
            throws IOException {

        String cmd = request.getParameter("cmd");

        if (!"METRICS".equals(cmd)) {
            response.sendError(400, "Invalid command");
            return;
        }

        SystemMonitor.Metrics metrics = systemMonitor.getCurrentMetrics();

        response.setContentType("text/plain;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");

        response.getWriter().printf(
                java.util.Locale.US,
                "%.2f %.2f%n",
                metrics.cpuPercent(),
                metrics.ramPercent());
    }
}