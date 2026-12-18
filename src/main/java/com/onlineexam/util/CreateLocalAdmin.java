package com.onlineexam.util;

import com.onlineexam.dao.UserDAO;
import com.onlineexam.model.Role;
import com.onlineexam.service.UserService;

import java.io.Console;
import java.sql.SQLException;
import java.util.Arrays;

public final class CreateLocalAdmin {

    private CreateLocalAdmin() {
    }

    public static void main(String[] args) throws SQLException {
        Console console = System.console();
        if (console == null) {
            throw new IllegalStateException(
                    "Hãy chạy lệnh trong terminal tương tác, không dùng docker compose exec -T."
            );
        }

        String username = console.readLine("Tên đăng nhập quản trị: ");
        char[] password = console.readPassword("Mật khẩu: ");

        if (password == null) {
            throw new IllegalArgumentException("Chưa nhập mật khẩu.");
        }

        try {
            int adminRoleId = new UserDAO().findRoles().stream()
                    .filter(role -> "ADMIN".equals(role.getRoleName()))
                    .mapToInt(Role::getRoleId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Chưa có vai trò ADMIN."));

            new UserService().createUser(
                    username, null, new String(password), "Quản trị local", adminRoleId
            );

            console.printf("Đã tạo tài khoản quản trị %s.%n", username.trim());
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}