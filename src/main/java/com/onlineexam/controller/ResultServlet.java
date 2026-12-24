package com.onlineexam.controller;

import java.io.IOException;
import java.sql.SQLException;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.onlineexam.dao.ResultDAO;
import com.onlineexam.dao.ResultDAO.AttemptResultDetailDTO;
import com.onlineexam.model.User;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping({"/student/results", "/results"})
public class ResultServlet{

    private final ResultDAO resultDAO = new ResultDAO();

    @GetMapping
    public void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setHeader("Cache-Control", "no-store");

        HttpSession session = request.getSession(false);
        Object sessionUser = session == null ? null : session.getAttribute("user");

        if (!(sessionUser instanceof User user)) {
            response.sendRedirect(request.getContextPath() + "/auth/login");
            return;
        }

        if (user.getRole() == null
                || !"STUDENT".equalsIgnoreCase(user.getRole().getRoleName())) {
            response.sendError(
                    HttpServletResponse.SC_FORBIDDEN,
                    "Trang kết quả này dành cho học sinh."
            );
            return;
        }

        String attemptIdParam = request.getParameter("attemptId");
        if (attemptIdParam == null || attemptIdParam.isBlank()) {
            response.sendRedirect(request.getContextPath() + "/student/dashboard");
            return;
        }

        int attemptId;
        try {
            attemptId = Integer.parseInt(attemptIdParam);
        } catch (NumberFormatException e) {
            response.sendError(
                    HttpServletResponse.SC_BAD_REQUEST,
                    "Mã lượt thi không hợp lệ."
            );
            return;
        }

        if (attemptId <= 0) {
            response.sendError(
                    HttpServletResponse.SC_BAD_REQUEST,
                    "Mã lượt thi phải là số nguyên dương."
            );
            return;
        }

        try {
            AttemptResultDetailDTO detail =
                    resultDAO.getStudentAttemptResult(attemptId, user.getUserId());

            if (detail == null) {
                response.sendError(
                        HttpServletResponse.SC_NOT_FOUND,
                        "Không tìm thấy kết quả đã công bố cho tài khoản này."
                );
                return;
            }

            request.setAttribute("attemptId", detail.getAttemptId());
            request.setAttribute("examTitle", detail.getExamTitle());
            request.setAttribute("sessionName", detail.getSessionName());
            request.setAttribute("studentName", detail.getStudentName());
            request.setAttribute("score", detail.getScore());
            request.setAttribute("passScore", detail.getPassScore());
            request.setAttribute("status", detail.getStatus());
            request.setAttribute("startedAt", detail.getStartedAt());
            request.setAttribute("submittedAt", detail.getSubmittedAt());
            request.setAttribute("answers", detail.getAnswers());
            request.setAttribute("correctCount", detail.getCorrectCount());
            request.setAttribute("totalQuestions", detail.getTotalQuestions());

            request.getRequestDispatcher("/WEB-INF/views/student/results.jsp")
                    .forward(request, response);

        } catch (SQLException e) {
            request.getServletContext().log("Lỗi đọc kết quả của lượt thi " + attemptId, e);
            response.sendError(
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Không thể tải kết quả lúc này. Vui lòng thử lại sau."
            );
        }
    }
}