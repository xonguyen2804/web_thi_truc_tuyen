
package com.onlineexam.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;

import com.onlineexam.model.Exam;
import com.onlineexam.service.ExtractedDocument;
import com.onlineexam.service.ParsedQuestion;
import com.onlineexam.util.DBConnection;

public class ExamDAO {

    private Connection connection;

    public ExamDAO() {
    }

    public ExamDAO(Connection connection) {
        this.connection = connection;
    }

    public Connection getConnection() {
        return connection;
    }

    public void setConnection(Connection connection) {
        this.connection = connection;
    }

    private Connection getActiveConnection() throws SQLException {
        if (this.connection != null && !this.connection.isClosed()) {
            return this.connection;
        }

        return DBConnection.getConnection();
    }

    // CRUD EXAMS

    public boolean insert(Exam exam) throws SQLException {

        String sql = "INSERT INTO Exams " +
                "(created_by, exam_title, description, duration_minutes, pass_score, status) " +
                "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, exam.getCreatedBy());
            ps.setString(2, exam.getExamTitle());
            ps.setString(3, exam.getDescription());
            ps.setInt(4, exam.getDurationMinutes());
            ps.setBigDecimal(5, exam.getPassScore());
            ps.setString(6, exam.getStatus());

            if (ps.executeUpdate() > 0) {
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        exam.setExamId(rs.getInt(1));
                    }
                }

                return true;
            }
        }

        return false;
    }

    public Exam findById(int examId) throws SQLException {

        String sql = "SELECT * FROM Exams WHERE exam_id = ?";

        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, examId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapResultSetToExam(rs);
                }
            }
        }

        return null;
    }

    public List<Exam> findAll() throws SQLException {

        List<Exam> list = new java.util.ArrayList<>();

        String sql = "SELECT * FROM Exams ORDER BY created_at DESC";

        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(mapResultSetToExam(rs));
            }
        }

        return list;
    }

    public boolean update(Exam exam) throws SQLException {

        String sql = "UPDATE Exams SET exam_title = ?, description = ?, " +
                "duration_minutes = ?, pass_score = ?, status = ? " +
                "WHERE exam_id = ?";

        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, exam.getExamTitle());
            ps.setString(2, exam.getDescription());
            ps.setInt(3, exam.getDurationMinutes());
            ps.setBigDecimal(4, exam.getPassScore());
            ps.setString(5, exam.getStatus());
            ps.setInt(6, exam.getExamId());

            return ps.executeUpdate() > 0;
        }
    }

    public boolean delete(int examId) throws SQLException {

        String sql = "DELETE FROM Exams WHERE exam_id = ?";

        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, examId);
            return ps.executeUpdate() > 0;
        }
    }

    private Exam mapResultSetToExam(ResultSet rs) throws SQLException {

        Exam exam = new Exam();

        exam.setExamId(rs.getInt("exam_id"));
        exam.setCreatedBy(rs.getInt("created_by"));
        exam.setExamTitle(rs.getString("exam_title"));
        exam.setDescription(rs.getString("description"));
        exam.setDurationMinutes(rs.getInt("duration_minutes"));
        exam.setPassScore(rs.getBigDecimal("pass_score"));
        exam.setStatus(rs.getString("status"));

        Timestamp ts = rs.getTimestamp("created_at");

        if (ts != null) {
            exam.setCreatedAt(ts.toLocalDateTime());
        }

        return exam;
    }

    // CREATE EXAM + IMPORT QUESTIONS IN ONE TRANSACTION

    public void createExamWithQuestions(
            Exam exam,
            List<ParsedQuestion> questions) throws SQLException {

        try (Connection conn = DBConnection.getConnection()) {

            conn.setAutoCommit(false);

            try {
                insertExam(conn, exam);

                int displayOrder = 1;

                for (ParsedQuestion question : questions) {
                    saveParsedQuestion(
                            conn,
                            exam.getExamId(),
                            exam.getCreatedBy(),
                            question,
                            displayOrder++
                    );
                }

                conn.commit();

            } catch (SQLException | RuntimeException ex) {

                try {
                    conn.rollback();
                } catch (SQLException rollbackException) {
                    ex.addSuppressed(rollbackException);
                }

                throw ex;
            }
        }
    }

    private void insertExam(Connection conn, Exam exam) throws SQLException {

        String sql = "INSERT INTO Exams " +
                "(created_by, exam_title, description, duration_minutes, pass_score, status) " +
                "VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement ps = conn.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, exam.getCreatedBy());
            ps.setString(2, exam.getExamTitle());
            ps.setString(3, exam.getDescription());
            ps.setInt(4, exam.getDurationMinutes());
            ps.setBigDecimal(5, exam.getPassScore());
            ps.setString(6, exam.getStatus());

            if (ps.executeUpdate() == 0) {
                throw new SQLException("Không thể tạo đề thi.");
            }

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    exam.setExamId(rs.getInt(1));
                } else {
                    throw new SQLException("Không lấy được exam_id.");
                }
            }
        }
    }

    private void saveParsedQuestion(
            Connection conn,
            int examId,
            int createdBy,
            ParsedQuestion question,
            int order) throws SQLException {

        String type = question.getQuestionType();

        if (type == null) {
            type = "SINGLE";
        }

        // 1. Questions
        String qSql = "INSERT INTO Questions " +
                "(created_by, question_text, question_type, default_points) " +
                "VALUES (?, ?, ?, 0.25)";

        int questionId;

        try (PreparedStatement ps = conn.prepareStatement(
                qSql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, createdBy);
            ps.setString(2, question.getQuestionText());
            ps.setString(3, type);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) {
                    throw new SQLException("Không thể tạo câu hỏi.");
                }

                questionId = rs.getInt(1);
            }
        }

        // 2. Options / Expected_Answers
        if ("SINGLE".equals(type) || "TRUE_FALSE".equals(type)) {

            String oSql = "INSERT INTO Options " +
                    "(question_id, option_text, is_correct, display_order) " +
                    "VALUES (?, ?, ?, ?)";

            try (PreparedStatement ps = conn.prepareStatement(oSql)) {

                int optionOrder = 1;

                for (ParsedQuestion.Option option : question.getOptions()) {

                    ps.setInt(1, questionId);
                    ps.setString(2, option.getText());
                    ps.setBoolean(3, option.isCorrect());
                    ps.setInt(4, optionOrder++);
                    ps.addBatch();
                }

                ps.executeBatch();
            }

        } else if ("SHORT_ANSWER".equals(type)) {

            String aSql = "INSERT INTO Expected_Answers " +
                    "(question_id, answer_text) VALUES (?, ?)";

            try (PreparedStatement ps = conn.prepareStatement(aSql)) {

                ps.setInt(1, questionId);
                ps.setString(2, question.getShortAnswer());
                ps.executeUpdate();
            }
        }

        // 3. Exam_Questions
        String eqSql = "INSERT INTO Exam_Questions " +
                "(exam_id, question_id, points, display_order) " +
                "VALUES (?, ?, 0.25, ?)";

        try (PreparedStatement ps = conn.prepareStatement(eqSql)) {

            ps.setInt(1, examId);
            ps.setInt(2, questionId);
            ps.setInt(3, order);

            ps.executeUpdate();
        }
        // 4. Question_Images
        String imageSql = "INSERT INTO Question_Images "
                + "(question_id, file_name, content_type, image_data, display_order) "
                + "VALUES (?, ?, ?, ?, ?)";

        try (PreparedStatement ps = conn.prepareStatement(imageSql)) {

            int imageOrder = 1;

            for (ExtractedDocument.ImageData image : question.getImages()) {

                String contentType = image.getContentType();

                if (contentType == null
                        || !contentType.matches("image/(png|jpeg|gif|webp)")) {
                    throw new SQLException("Định dạng hình ảnh không được hỗ trợ.");
                }

                byte[] imageBytes = image.getData();

                if (imageBytes.length == 0 || imageBytes.length > 5 * 1024 * 1024) {
                    throw new SQLException("Kích thước hình ảnh không hợp lệ.");
                }

                ps.setInt(1, questionId);
                ps.setString(2, image.getFileName());
                ps.setString(3, contentType);
                ps.setBytes(4, imageBytes);
                ps.setInt(5, imageOrder++);
                ps.addBatch();
            }

            ps.executeBatch();
        }
    }
}
