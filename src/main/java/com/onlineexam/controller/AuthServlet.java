package com.onlineexam.controller;

import java.io.IOException;
import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.onlineexam.model.Role;
import com.onlineexam.model.User;
import com.onlineexam.service.AuthService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/auth/login")
public class AuthServlet {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthServlet.class);
    private static final String LOGIN_VIEW = "auth/login";

    private final AuthService authService;

    public AuthServlet(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    public String showLogin() {
        return LOGIN_VIEW;
    }

    @PostMapping
    public String login(
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) throws IOException {
        request.setCharacterEncoding("UTF-8");

        User user;
        try {
            user = authService.login(
                    request.getParameter("username"),
                    request.getParameter("password")
            );
        } catch (SQLException e) {
            LOGGER.error("Không thể truy cập cơ sở dữ liệu khi đăng nhập.", e);
            response.sendError(
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Không thể đăng nhập lúc này. Vui lòng thử lại sau."
            );
            return null;
        }

        if (user == null) {
            model.addAttribute("error", "Tên đăng nhập hoặc mật khẩu không đúng");
            return LOGIN_VIEW;
        }

        Role role = user.getRole();
        if (role == null || role.getRoleName() == null) {
            response.sendError(
                    HttpServletResponse.SC_FORBIDDEN,
                    "Tài khoản chưa được phân quyền"
            );
            return null;
        }

        String roleName = role.getRoleName();
        String destination = switch (roleName) {
            case "ADMIN" -> "/admin";
            case "TEACHER" -> "/teacher/dashboard";
            case "STUDENT" -> "/student/dashboard";
            default -> null;
        };

        if (destination == null) {
            response.sendError(
                    HttpServletResponse.SC_FORBIDDEN,
                    "Quyền truy cập không hợp lệ"
            );
            return null;
        }

        HttpSession previousSession = request.getSession(false);
        if (previousSession != null) {
            previousSession.invalidate();
        }

        HttpSession session = request.getSession(true);
        session.setAttribute("user", user);
        session.setAttribute("userId", user.getUserId());
        session.setAttribute("userName", user.getUsername());
        session.setAttribute("role", roleName);
        session.setAttribute("fullName", user.getFullName());
        session.setMaxInactiveInterval(30 * 60);

        response.sendRedirect(request.getContextPath() + destination);
        return null;
    }
}