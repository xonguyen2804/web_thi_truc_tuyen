package com.onlineexam.service;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Set;

import org.mindrot.jbcrypt.BCrypt;

import com.onlineexam.dao.UserDAO;
import com.onlineexam.model.User;

public class UserService {

    private static final Set<String> STATUSES =
            Set.of("ACTIVE", "INACTIVE", "LOCKED");

    private final UserDAO userDAO = new UserDAO();

    public void createUser(
            String username, String email, String password,
            String fullName, int roleId
    ) throws SQLException {
        validateRole(roleId);

        User user = buildUser(username, email, fullName, "ACTIVE");
        user.setPasswordHash(hashPassword(password));
        userDAO.insertWithRole(user, roleId);
    }

    public boolean updateUser(
            int actorId, int userId, String username, String email,
            String password, String fullName, String status, int roleId
    ) throws SQLException {
        validateRole(roleId);

        User user = buildUser(username, email, fullName, status);
        user.setUserId(userId);

        if (password != null && !password.isEmpty()) {
            user.setPasswordHash(hashPassword(password));
        }

        return userDAO.updateManagedUser(actorId, user, roleId);
    }

    public boolean deleteUser(int actorId, int userId) throws SQLException {
        return userDAO.deleteManagedUser(actorId, userId);
    }

    private User buildUser(
            String username, String email, String fullName, String status
    ) {
        String trimmedEmail = email == null ? "" : email.trim();

        if (trimmedEmail.length() > 100 || (!trimmedEmail.isEmpty()
                && !trimmedEmail.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))) {
            throw new IllegalArgumentException("Email không hợp lệ.");
        }

        if (status == null || !STATUSES.contains(status)) {
            throw new IllegalArgumentException("Trạng thái không hợp lệ.");
        }

        User user = new User();
        user.setUsername(requiredText(username, 50, "Tên đăng nhập"));
        user.setFullName(requiredText(fullName, 100, "Họ và tên"));
        user.setEmail(trimmedEmail.isEmpty() ? null : trimmedEmail);
        user.setStatus(status);
        return user;
    }

    private String requiredText(String value, int maxLength, String label) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(
                    label + " phải có từ 1 đến " + maxLength + " ký tự."
            );
        }

        return value.trim();
    }

    private void validateRole(int roleId) throws SQLException {
        if (userDAO.findRoles().stream().noneMatch(role -> role.getRoleId() == roleId)) {
            throw new IllegalArgumentException("Vai trò không hợp lệ.");
        }
    }

    private String hashPassword(String password) {
        if (password == null || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Mật khẩu phải có nội dung và tối đa 72 byte UTF-8."
            );
        }

        return BCrypt.hashpw(password, BCrypt.gensalt());
    }
}