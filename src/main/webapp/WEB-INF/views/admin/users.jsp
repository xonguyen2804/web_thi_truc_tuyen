<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="java.util.List" %>
<%@ page import="com.onlineexam.model.Role" %>
<%@ page import="com.onlineexam.model.User" %>

<%!
    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }

        return value.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#39;");
    }

    private String statusLabel(String status) {
        if ("ACTIVE".equals(status)) {
            return "Hoạt động";
        }
        if ("INACTIVE".equals(status)) {
            return "Ngừng hoạt động";
        }
        if ("LOCKED".equals(status)) {
            return "Đã khóa";
        }
        return "Chưa xác định";
    }
%>

<%
    List<User> users = (List<User>) request.getAttribute("users");
    List<Role> roles = (List<Role>) request.getAttribute("roles");

    if (users == null) {
        users = List.of();
    }
    if (roles == null) {
        roles = List.of();
    }

    User editing = (User) request.getAttribute("editingUser");
    User currentAdmin = (User) session.getAttribute("user");
    String message = (String) request.getAttribute("message");

    boolean editMode = editing != null;
    int currentAdminId = currentAdmin == null ? -1 : currentAdmin.getUserId();
    boolean editingSelf = editMode && editing.getUserId() == currentAdminId;

    int selectedRoleId = editMode && editing.getRole() != null
            ? editing.getRole().getRoleId()
            : -1;

    String selectedStatus = editMode ? editing.getStatus() : "ACTIVE";
    String usersUrl = request.getContextPath() + "/admin/users";
    String adminUrl = request.getContextPath() + "/admin";
%>

<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Quản lý tài khoản - OnlineExam</title>

    <style>
        * { box-sizing: border-box; }

        body {
            margin: 0;
            color: #243047;
            background: #f4f7fc;
            font-family: Arial, sans-serif;
            line-height: 1.5;
        }

        header {
            padding: 18px 24px;
            color: #fff;
            background: #192b47;
            font-weight: bold;
        }

        main {
            max-width: 1200px;
            margin: 28px auto;
            padding: 0 16px;
        }

        .page-heading,
        .list-heading,
        .actions {
            display: flex;
            align-items: center;
            gap: 12px;
            flex-wrap: wrap;
        }

        .page-heading,
        .list-heading {
            justify-content: space-between;
        }

        h1, h2 { margin: 0; }
        h1 { font-size: 26px; }
        h2 { font-size: 19px; }

        a { color: #1d4ed8; }

        .panel,
        .message {
            margin-top: 18px;
            padding: 20px;
            background: #fff;
            border: 1px solid #dbe4ef;
            border-radius: 12px;
        }

        .message {
            color: #193766;
            background: #eff6ff;
        }

        summary {
            cursor: pointer;
            color: #1d4ed8;
            font-weight: bold;
        }

        details[open] summary { margin-bottom: 16px; }

        .form-grid {
            display: grid;
            grid-template-columns: repeat(2, minmax(0, 1fr));
            gap: 14px 18px;
            margin: 16px 0;
        }

        label {
            display: grid;
            gap: 5px;
            font-weight: bold;
        }

        input, select, button { font: inherit; }

        input:not([type="hidden"]), select {
            width: 100%;
            min-height: 42px;
            padding: 8px 10px;
            color: inherit;
            background: #fff;
            border: 1px solid #aebed1;
            border-radius: 7px;
        }

        .field-value {
            font-weight: normal;
        }

        .hint {
            margin: 0;
            color: #475569;
            font-size: 14px;
        }

        .button {
            padding: 8px 14px;
            border: 1px solid transparent;
            border-radius: 7px;
            cursor: pointer;
            font-weight: bold;
        }

        .button-primary {
            color: #fff;
            background: #1d4ed8;
        }

        .button-delete {
            color: #991b1b;
            background: #fff;
            border-color: #f0a9a9;
        }

        .table-wrapper {
            margin-top: 12px;
            overflow-x: auto;
        }

        table {
            width: 100%;
            border-collapse: collapse;
        }

        th, td {
            padding: 12px;
            border-bottom: 1px solid #e5eaf2;
            text-align: left;
            vertical-align: top;
        }

        th {
            background: #eef4fb;
            white-space: nowrap;
        }

        .table-actions { min-width: 125px; }
        .table-actions form { margin: 0; }

        .status {
            display: inline-block;
            padding: 3px 9px;
            color: #475569;
            background: #eef2f6;
            border-radius: 20px;
            font-size: 13px;
            white-space: nowrap;
        }

        .status-active {
            color: #166534;
            background: #dcfce7;
        }

        .status-locked {
            color: #991b1b;
            background: #fee2e2;
        }

        @media (max-width: 640px) {
            .form-grid { grid-template-columns: 1fr; }
            .panel { padding: 14px; }
        }
    </style>
</head>

<body>
<header>OnlineExam · Quản trị viên</header>

<main>
    <div class="page-heading">
        <h1>Quản lý tài khoản</h1>
        <a href="<%= escapeHtml(adminUrl) %>">Về trang quản trị</a>
    </div>

    <% if (message != null) { %>
        <p class="message" role="status"><%= escapeHtml(message) %></p>
    <% } %>

    <details id="user-form" class="panel" <%= editMode ? "open" : "" %>>
        <summary><%= editMode ? "Sửa tài khoản #" + editing.getUserId()
                              : "Thêm tài khoản" %></summary>

        <form action="<%= escapeHtml(usersUrl) %>" method="post">
            <input type="hidden" name="token" value="${sessionScope.adminUsersToken}">
            <input type="hidden" name="action" value="<%= editMode ? "update" : "create" %>">

            <% if (editMode) { %>
                <input type="hidden" name="userId" value="<%= editing.getUserId() %>">
            <% } %>

            <div class="form-grid">
                <label>
                    Tên đăng nhập
                    <input type="text" name="username" maxlength="50" required
                           value="<%= escapeHtml(editMode ? editing.getUsername() : "") %>">
                </label>

                <label>
                    Họ và tên
                    <input type="text" name="fullName" maxlength="100" required
                           value="<%= escapeHtml(editMode ? editing.getFullName() : "") %>">
                </label>

                <label>
                    Email
                    <input type="email" name="email" maxlength="100"
                           value="<%= escapeHtml(editMode ? editing.getEmail() : "") %>">
                </label>

                <label>
                    <%= editMode ? "Mật khẩu mới" : "Mật khẩu" %>
                    <input type="password" name="password" autocomplete="new-password"
                           <%= editMode ? "" : "required" %>>
                    <% if (editMode) { %>
                        <span class="hint">Để trống để giữ mật khẩu hiện tại.</span>
                    <% } %>
                </label>

                <% if (editingSelf) { %>
                    <div>
                        <strong>Vai trò</strong>
                        <div class="field-value">
                            <%= escapeHtml(editing.getRole().getRoleName()) %>
                        </div>
                        <input type="hidden" name="role" value="<%= selectedRoleId %>">
                    </div>

                    <div>
                        <strong>Trạng thái</strong>
                        <div class="field-value">
                            <%= statusLabel(selectedStatus) %>
                        </div>
                        <input type="hidden" name="status" value="ACTIVE">
                    </div>
                <% } else { %>
                    <label>
                        Vai trò
                        <select name="role" required>
                            <option value="">Chọn vai trò</option>
                            <% for (Role role : roles) { %>
                                <option value="<%= role.getRoleId() %>"
                                    <%= role.getRoleId() == selectedRoleId ? "selected" : "" %>>
                                    <%= escapeHtml(role.getRoleName()) %>
                                </option>
                            <% } %>
                        </select>
                    </label>

                    <% if (editMode) { %>
                        <label>
                            Trạng thái
                            <select name="status" required>
                                <% for (String status : List.of("ACTIVE", "INACTIVE", "LOCKED")) { %>
                                    <option value="<%= status %>"
                                        <%= status.equals(selectedStatus) ? "selected" : "" %>>
                                        <%= statusLabel(status) %>
                                    </option>
                                <% } %>
                            </select>
                        </label>
                    <% } %>
                <% } %>
            </div>

            <div class="actions">
                <button type="submit" class="button button-primary">
                    <%= editMode ? "Lưu thay đổi" : "Tạo tài khoản" %>
                </button>
                <% if (editMode) { %>
                    <a href="<%= escapeHtml(usersUrl) %>">Hủy sửa</a>
                <% } %>
            </div>
        </form>
    </details>

    <section class="panel" aria-labelledby="user-list-heading">
        <div class="list-heading">
            <h2 id="user-list-heading">Danh sách tài khoản</h2>
            <span><%= users.size() %> tài khoản</span>
        </div>

        <div class="table-wrapper">
            <table>
                <thead>
                    <tr>
                        <th scope="col">ID</th>
                        <th scope="col">Tên đăng nhập</th>
                        <th scope="col">Họ và tên</th>
                        <th scope="col">Email</th>
                        <th scope="col">Vai trò</th>
                        <th scope="col">Trạng thái</th>
                        <th scope="col">Ngày tạo</th>
                        <th scope="col">Thao tác</th>
                    </tr>
                </thead>

                <tbody>
                    <% if (users.isEmpty()) { %>
                        <tr>
                            <td colspan="8">Chưa có tài khoản nào.</td>
                        </tr>
                    <% } %>

                    <% for (User user : users) {
                        String status = user.getStatus();
                        String statusClass = "ACTIVE".equals(status) ? "status-active"
                                : "LOCKED".equals(status) ? "status-locked" : "";
                        boolean ownAccount = user.getUserId() == currentAdminId;
                    %>
                        <tr>
                            <td><%= user.getUserId() %></td>
                            <td><%= escapeHtml(user.getUsername()) %></td>
                            <td><%= escapeHtml(user.getFullName()) %></td>
                            <td><%= escapeHtml(user.getEmail()) %></td>
                            <td>
                                <%= user.getRole() == null
                                        ? "Chưa gán vai trò"
                                        : escapeHtml(user.getRole().getRoleName()) %>
                            </td>
                            <td>
                                <span class="status <%= statusClass %>">
                                    <%= statusLabel(status) %>
                                </span>
                            </td>
                            <td>
                                <%= user.getCreatedAt() == null
                                        ? ""
                                        : user.getCreatedAt().format(
                                            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                                        ) %>
                            </td>
                            <td class="table-actions">
                                <div class="actions">
                                    <a href="<%= escapeHtml(usersUrl) %>?editId=<%= user.getUserId() %>#user-form">
                                        Sửa
                                    </a>

                                    <% if (!ownAccount) { %>
                                        <form action="<%= escapeHtml(usersUrl) %>" method="post"
                                              onsubmit="return confirm('Bạn có chắc muốn xóa tài khoản này?');">
                                            <input type="hidden" name="token"
                                                   value="${sessionScope.adminUsersToken}">
                                            <input type="hidden" name="action" value="delete">
                                            <input type="hidden" name="userId" value="<%= user.getUserId() %>">
                                            <button type="submit" class="button button-delete">Xóa</button>
                                        </form>
                                    <% } %>
                                </div>
                            </td>
                        </tr>
                    <% } %>
                </tbody>
            </table>
        </div>
    </section>
</main>
</body>
</html>