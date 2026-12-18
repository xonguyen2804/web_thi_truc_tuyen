
package com.onlineexam.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.onlineexam.model.Role;
import com.onlineexam.model.User;
import com.onlineexam.util.DBConnection;

public class UserDAO {

    // 1. Tìm User theo username
    public User findByUsername(String username) throws SQLException {

        String sql = """
                SELECT u.user_id,
                       u.username,
                       u.password_hash,
                       u.full_name,
                       u.email,
                       u.status,
                       u.created_at,
                       r.role_id,
                       r.role_name
                FROM users u
                JOIN user_roles ur ON u.user_id = ur.user_id
                JOIN roles r ON ur.role_id = r.role_id
                WHERE u.username = ?
                ORDER BY r.role_id
                LIMIT 1
                """;

        try (Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    User user = mapUser(rs);

                    Role role = new Role();
                    role.setRoleId(rs.getInt("role_id"));
                    role.setRoleName(rs.getString("role_name"));

                    user.setRole(role);

                    return user;
                }
            }
        }
        
        return null;
    }

    // 2. Tìm User theo ID
    public Optional<User> findById(int userId)
            throws SQLException {

        String sql = """
                SELECT user_id, username, password_hash,
                       full_name, email, status, created_at
                FROM users
                WHERE user_id = ?
                """;

        try (
                Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapUser(rs));
                }
            }
        }

        return Optional.empty();
    }

    // 3. Lấy danh sách tất cả User
    public List<User> findAll() throws SQLException {

        List<User> users = new ArrayList<>();

        String sql = """
                SELECT user_id, username, password_hash,
                       full_name, email, status, created_at
                FROM users
                ORDER BY user_id
                """;

        try (
                Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                users.add(mapUser(rs));
            }
        }

        return users;
    }

    // 4. Kiểm tra username đã tồn tại
    public boolean existsByUsername(String username)
            throws SQLException {

        String sql = """
                SELECT 1
                FROM users
                WHERE username = ?
                """;

        try (
                Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // 5. Thêm User mới
    // Trả về ID vừa được MySQL tạo

    public int insertWithRole(User user, int roleId)
            throws SQLException {

        String insertUserSql = """
                INSERT INTO users
                    (username, password_hash, full_name, email, status)
                VALUES (?, ?, ?, ?, ?)
                """;

        String insertRoleSql = """
                INSERT INTO user_roles (user_id, role_id)
                VALUES (?, ?)
                """;

        try (Connection conn = DBConnection.getConnection()) {

            conn.setAutoCommit(false);

            try {
                int userId;

                // Bước 1: Thêm User
                try (PreparedStatement ps = conn.prepareStatement(
                        insertUserSql,
                        Statement.RETURN_GENERATED_KEYS)) {

                    ps.setString(1, user.getUsername());
                    ps.setString(2, user.getPasswordHash());
                    ps.setString(3, user.getFullName());
                    ps.setString(4, user.getEmail());
                    ps.setString(5, user.getStatus());

                    if (ps.executeUpdate() != 1) {
                        throw new SQLException("Insert User failed");
                    }

                    // Bước 2: Lấy ID của User vừa tạo
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException(
                                    "Cannot retrieve generated User ID");
                        }

                        userId = keys.getInt(1);
                    }
                }

                // Bước 3: Gán Role cho User
                try (PreparedStatement ps = conn.prepareStatement(insertRoleSql)) {

                    ps.setInt(1, userId);
                    ps.setInt(2, roleId);

                    if (ps.executeUpdate() != 1) {
                        throw new SQLException("Assign Role failed");
                    }
                }

                // Bước 4: Lưu cả hai thao tác
                conn.commit();

                return userId;

            } catch (SQLException | RuntimeException e) {

                // Có lỗi thì hủy toàn bộ giao dịch
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }

                throw e;
            }
        }
    }

    // 6. Cập nhật thông tin User
    public boolean update(User user) throws SQLException {

        String sql = """
                UPDATE users
                SET username = ?,
                    full_name = ?,
                    email = ?,
                    status = ?
                WHERE user_id = ?
                """;

        try (
                Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getFullName());
            ps.setString(3, user.getEmail());
            ps.setString(4, user.getStatus());
            ps.setInt(5, user.getUserId());

            return ps.executeUpdate() > 0;
        }
    }

    // 7. Cập nhật Password Hash
    public boolean updatePasswordHash(
            int userId, String passwordHash)
            throws SQLException {

        String sql = """
                UPDATE users
                SET password_hash = ?
                WHERE user_id = ?
                """;

        try (
                Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setInt(2, userId);

            return ps.executeUpdate() > 0;
        }
    }

    // 8. Xóa User theo ID
    public boolean deleteById(int userId)
            throws SQLException {

        String sql = "DELETE FROM users WHERE user_id = ?";

        try (
                Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);

            return ps.executeUpdate() > 0;
        }
    }

    // 9. Chuyển ResultSet thành đối tượng User
    private User mapUser(ResultSet rs) throws SQLException {

        User user = new User();

        user.setUserId(rs.getInt("user_id"));
        user.setUsername(rs.getString("username"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setFullName(rs.getString("full_name"));
        user.setEmail(rs.getString("email"));
        user.setStatus(rs.getString("status"));

        Timestamp createdAt = rs.getTimestamp("created_at");

        if (createdAt != null) {
            user.setCreatedAt(createdAt.toLocalDateTime());
        }

        return user;
    }

    private static final String MANAGED_USERS_SQL = """
        SELECT u.user_id, u.username, u.full_name, u.email, u.status,
            u.created_at, NULL AS password_hash, r.role_id, r.role_name
        FROM users u
        LEFT JOIN roles r ON r.role_id = (
            SELECT MIN(ur.role_id)
            FROM user_roles ur
            WHERE ur.user_id = u.user_id
        )
        """;

    public List<User> findManagedUsers() throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return readManagedUsers(conn, null);
        }
    }

    public Optional<User> findManagedUser(int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return readManagedUsers(conn, userId).stream().findFirst();
        }
    }

    private List<User> readManagedUsers(Connection conn, Integer userId)
            throws SQLException {
        String sql = MANAGED_USERS_SQL
                + (userId == null ? " ORDER BY u.user_id" : " WHERE u.user_id = ?");

        List<User> users = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (userId != null) {
                ps.setInt(1, userId);
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    User user = mapUser(rs);
                    int roleId = rs.getInt("role_id");

                    if (!rs.wasNull()) {
                        Role role = new Role();
                        role.setRoleId(roleId);
                        role.setRoleName(rs.getString("role_name"));
                        user.setRole(role);
                    }

                    users.add(user);
                }
            }
        }

        return users;
    }

    public List<Role> findRoles() throws SQLException {
        String sql = "SELECT role_id, role_name FROM roles ORDER BY role_id";
        List<Role> roles = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql);
            ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Role role = new Role();
                role.setRoleId(rs.getInt("role_id"));
                role.setRoleName(rs.getString("role_name"));
                roles.add(role);
            }
        }

        return roles;
    }

    public boolean updateManagedUser(
            int actorId, User changes, int roleId
    ) throws SQLException {
        return changeManagedUser(actorId, changes.getUserId(), changes, roleId);
    }

    public boolean deleteManagedUser(int actorId, int targetId)
            throws SQLException {
        return changeManagedUser(actorId, targetId, null, 0);
    }

    private boolean changeManagedUser(
            int actorId, int targetId, User changes, int roleId
    ) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                // Tuần tự hóa đổi quyền và xóa để hai Admin không vô hiệu hóa lẫn nhau.
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT role_id FROM roles WHERE role_name = 'ADMIN' FOR UPDATE");
                    ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("Thiếu vai trò ADMIN.");
                    }
                }

                User actor = readManagedUsers(conn, actorId).stream()
                        .findFirst().orElse(null);

                if (actor == null || actor.getRole() == null
                        || !"ACTIVE".equals(actor.getStatus())
                        || !"ADMIN".equals(actor.getRole().getRoleName())) {
                    throw new IllegalArgumentException(
                            "Tài khoản hiện tại không còn quyền quản trị."
                    );
                }

                User target = readManagedUsers(conn, targetId).stream()
                        .findFirst().orElse(null);

                if (target == null) {
                    conn.rollback();
                    return false;
                }

                if (actorId == targetId && (changes == null
                        || roleId != actor.getRole().getRoleId()
                        || !"ACTIVE".equals(changes.getStatus()))) {
                    throw new IllegalArgumentException(
                            "Bạn không thể tự xóa, khóa hoặc đổi vai trò của mình."
                    );
                }

                if (changes == null) {
                    removeUserRoles(conn, targetId);

                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM users WHERE user_id = ?")) {
                        ps.setInt(1, targetId);
                        if (ps.executeUpdate() != 1) {
                            throw new SQLException("Không thể xóa tài khoản.");
                        }
                    }
                } else {
                    String sql = """
                        UPDATE users
                        SET username = ?, full_name = ?, email = ?, status = ?,
                            password_hash = COALESCE(?, password_hash)
                        WHERE user_id = ?
                        """;

                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, changes.getUsername());
                        ps.setString(2, changes.getFullName());
                        ps.setString(3, changes.getEmail());
                        ps.setString(4, changes.getStatus());
                        ps.setString(5, changes.getPasswordHash());
                        ps.setInt(6, targetId);
                        ps.executeUpdate();
                    }

                    if (target.getRole() == null
                            || target.getRole().getRoleId() != roleId) {
                        removeUserRoles(conn, targetId);

                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)")) {
                            ps.setInt(1, targetId);
                            ps.setInt(2, roleId);
                            ps.executeUpdate();
                        }
                    }
                }

                conn.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    private void removeUserRoles(Connection conn, int userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM user_roles WHERE user_id = ?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

}
