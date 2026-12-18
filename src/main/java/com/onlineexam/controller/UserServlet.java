package com.onlineexam.controller;

import java.io.IOException;
import java.sql.SQLException;
import java.util.UUID;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.onlineexam.dao.UserDAO;
import com.onlineexam.model.User;
import com.onlineexam.service.UserService;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/admin/users")
public class UserServlet{

    private final UserDAO userDAO = new UserDAO();
    private final UserService userService = new UserService();

    @GetMapping
    public void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = requireAdmin(request, response);
        if (session == null) {
            return;
        }

        try {
            String editId = request.getParameter("editId");
            if (editId != null) {
                User editingUser = userDAO.findManagedUser(positiveId(editId))
                        .orElse(null);

                if (editingUser == null) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }

                request.setAttribute("editingUser", editingUser);
            }

            synchronized (session) {
                if (session.getAttribute("adminUsersToken") == null) {
                    session.setAttribute("adminUsersToken", UUID.randomUUID().toString());
                }

                request.setAttribute("message", session.getAttribute("adminUsersMessage"));
                session.removeAttribute("adminUsersMessage");
            }

            request.setAttribute("users", userDAO.findManagedUsers());
            request.setAttribute("roles", userDAO.findRoles());
            request.getRequestDispatcher("/WEB-INF/views/admin/users.jsp")
                    .forward(request, response);
        } catch (IllegalArgumentException e) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            throw new ServletException("Không thể tải trang quản lý tài khoản.", e);
        }
    }

    @PostMapping
    public void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        request.setCharacterEncoding("UTF-8");
        HttpSession session = requireAdmin(request, response);
        if (session == null) {
            return;
        }

        Object token = session.getAttribute("adminUsersToken");
        if (token == null || !token.equals(request.getParameter("token"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Hãy tải lại trang.");
            return;
        }

        int actorId = ((User) session.getAttribute("user")).getUserId();
        String action = request.getParameter("action");
        String message;
        String redirect = request.getContextPath() + "/admin/users";

        try {
            if ("create".equals(action)) {
                userService.createUser(
                        request.getParameter("username"),
                        request.getParameter("email"),
                        request.getParameter("password"),
                        request.getParameter("fullName"),
                        positiveId(request.getParameter("role"))
                );
                message = "Đã tạo tài khoản.";
            } else if ("update".equals(action)) {
                int userId = positiveId(request.getParameter("userId"));
                redirect += "?editId=" + userId;

                boolean updated = userService.updateUser(
                        actorId,
                        userId,
                        request.getParameter("username"),
                        request.getParameter("email"),
                        request.getParameter("password"),
                        request.getParameter("fullName"),
                        request.getParameter("status"),
                        positiveId(request.getParameter("role"))
                );

                message = updated ? "Đã cập nhật tài khoản." : "Không tìm thấy tài khoản.";
                if (!updated) {
                    redirect = request.getContextPath() + "/admin/users";
                }
            } else if ("delete".equals(action)) {
                boolean deleted = userService.deleteUser(
                        actorId, positiveId(request.getParameter("userId"))
                );
                message = deleted ? "Đã xóa tài khoản." : "Không tìm thấy tài khoản.";
            } else {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
                return;
            }
        } catch (IllegalArgumentException e) {
            message = e.getMessage();
        } catch (SQLException e) {
            message = switch (e.getErrorCode()) {
                case 1062 -> "Tên đăng nhập hoặc email đã được sử dụng.";
                case 1451 -> "Tài khoản còn dữ liệu liên quan. Hãy chuyển sang Ngừng hoạt động.";
                case 1452 -> "Dữ liệu tham chiếu đã thay đổi. Hãy tải lại trang.";
                default -> {
                    request.getServletContext().log("Lỗi khi quản lý tài khoản.", e);
                    yield "Thao tác không thành công. Hãy kiểm tra lại danh sách.";
                }
            };
        }

        session.setAttribute("adminUsersMessage", message);
        response.sendRedirect(redirect);
    }

    private HttpSession requireAdmin(
            HttpServletRequest request, HttpServletResponse response
    ) throws IOException {
        HttpSession session = request.getSession(false);

        if (session == null || !(session.getAttribute("user") instanceof User)) {
            response.sendRedirect(request.getContextPath() + "/auth/login");
            return null;
        }

        if (!"ADMIN".equals(session.getAttribute("role"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return null;
        }

        return session;
    }

    private int positiveId(String value) {
        try {
            int id = Integer.parseInt(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Trả cùng thông báo cho ID sai định dạng và ID không dương.
        }

        throw new IllegalArgumentException("Mã tài khoản hoặc vai trò không hợp lệ.");
    }
}