package com.onlineexam.filter;

import java.io.IOException;
import java.sql.SQLException;

import com.onlineexam.dao.UserDAO;
import com.onlineexam.model.User;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@WebFilter(urlPatterns = {
        "/admin", "/admin/*",
        "/teacher/*", "/student/*",
        "/exams", "/results"
})
public class AuthenticationFilter implements Filter {

    private final UserDAO userDAO = new UserDAO();

    @Override
    public void doFilter(
            ServletRequest request, ServletResponse response, FilterChain chain
    ) throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        HttpSession session = httpRequest.getSession(false);

        if (session == null || !(session.getAttribute("user") instanceof User signedIn)) {
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/auth/login");
            return;
        }

        User current;
        try {
            current = userDAO.findManagedUser(signedIn.getUserId()).orElse(null);
        } catch (SQLException e) {
            throw new ServletException("Không thể xác minh phiên đăng nhập.", e);
        }

        if (current == null || current.getRole() == null
                || !"ACTIVE".equals(current.getStatus())
                || !current.getRole().getRoleName().equals(session.getAttribute("role"))) {
            session.invalidate();
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/auth/login");
            return;
        }

        chain.doFilter(request, response);
    }
}