package com.onlineexam.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import com.onlineexam.dao.AttemptDAO;
import com.onlineexam.util.DBConnection;

public class GradingService {

    private final AttemptDAO attemptDAO;

    public GradingService() {
        this.attemptDAO = new AttemptDAO();
    }

    public BigDecimal gradeAttempt(int attemptId) {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                BigDecimal score = getExistingGrade(conn, attemptId);

                if (score == null) {
                    score = calculateAndSaveGrade(conn, attemptId);
                }

                conn.commit();
                return score;

            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Không thể hoàn tất chấm điểm cho lượt thi " + attemptId, e
            );
        }
    }

    private BigDecimal calculateAndSaveGrade(Connection conn, int attemptId)
            throws SQLException { 
        BigDecimal totalScore = BigDecimal.ZERO;

        // 1. Lấy danh sách các câu trả lời của thí sinh trong attempt này
        String sqlAnswers = "SELECT aa.answer_id, aa.question_id, aa.answer_text, q.question_type, eq.points " +
                            "FROM attempt_answers aa " +
                            "JOIN attempts a ON aa.attempt_id = a.attempt_id " +
                            "JOIN exam_sessions es ON a.session_id = es.session_id " +
                            "JOIN exam_questions eq ON es.exam_id = eq.exam_id AND aa.question_id = eq.question_id " +
                            "JOIN questions q ON aa.question_id = q.question_id " +
                            "WHERE aa.attempt_id = ?";

        String sqlUpdateAnswer = "UPDATE attempt_answers SET is_correct = ?, points_awarded = ? WHERE answer_id = ?";

        try (PreparedStatement psAns = conn.prepareStatement(sqlAnswers);
            PreparedStatement psUp = conn.prepareStatement(sqlUpdateAnswer)) {
            psAns.setInt(1, attemptId);
            try (ResultSet rs = psAns.executeQuery()) {
                while (rs.next()) {
                    int answerId = rs.getInt("answer_id");
                    int questionId = rs.getInt("question_id");
                    String questionType = rs.getString("question_type");
                    String studentShortText = rs.getString("answer_text");
                    BigDecimal maxPoints = rs.getBigDecimal("points");

                    boolean isCorrect = false;
                    BigDecimal awardedPoints = BigDecimal.ZERO;

                    // ==========================================
                    // 1. CHẤM CÂU HỎI TRẮC NGHIỆM (SINGLE)
                    // ==========================================
                    if ("SINGLE".equalsIgnoreCase(questionType)) {
                        String sqlSingle = """
                            SELECT o.is_correct
                            FROM attempt_answer_options aao
                            JOIN options o ON o.option_id = aao.option_id
                            WHERE aao.answer_id = ?
                            AND o.question_id = ?
                            """;
                        try (PreparedStatement psS = conn.prepareStatement(sqlSingle)) {
                            psS.setInt(1, answerId);
                            psS.setInt(2, questionId);
                            try (ResultSet rsS = psS.executeQuery()) {
                                if (rsS.next()) {
                                    isCorrect = rsS.getBoolean("is_correct");
                                    if (isCorrect) {
                                        awardedPoints = (maxPoints != null && maxPoints.compareTo(BigDecimal.ZERO) > 0) 
                                                        ? maxPoints : new BigDecimal("0.25");
                                    }
                                }
                            }
                        }
                    }
                    

                    // ==========================================
                    // 2. CHẤM CÂU HỎI ĐÚNG / SAI (TRUE_FALSE)
                    // Biểu điểm chuẩn Bộ GD&ĐT:
                    // Đúng 1 ý: 0.1 điểm
                    // Đúng 2 ý: 0.25 điểm
                    // Đúng 3 ý: 0.50 điểm
                    // Đúng 4 ý: 1.00 điểm
                    // ==========================================
                    else if ("TRUE_FALSE".equalsIgnoreCase(questionType)) {
                        String sqlTrueFalse = """
                            SELECT COUNT(*) AS correct_count
                            FROM attempt_answer_options aao
                            JOIN options o ON o.option_id = aao.option_id
                            WHERE aao.answer_id = ?
                            AND o.question_id = ?
                            AND aao.selected_value IS NOT NULL
                            AND aao.selected_value = o.is_correct
                            """;

                        try (PreparedStatement ps = conn.prepareStatement(sqlTrueFalse)) {
                            ps.setInt(1, answerId);
                            ps.setInt(2, questionId);

                            try (ResultSet result = ps.executeQuery()) {
                                result.next();
                                int correctCount = result.getInt("correct_count");

                                switch (correctCount) {
                                    case 0 -> awardedPoints = BigDecimal.ZERO;
                                    case 1 -> awardedPoints = new BigDecimal("0.10");
                                    case 2 -> awardedPoints = new BigDecimal("0.25");
                                    case 3 -> awardedPoints = new BigDecimal("0.50");
                                    case 4 -> {
                                        awardedPoints = new BigDecimal("1.00");
                                        isCorrect = true;
                                    }
                                    default -> throw new IllegalStateException(
                                            "Số ý đúng vượt quá biểu điểm của câu đúng/sai."
                                    );
                                }
                            }
                        }
                    }

                    // ==========================================
                    // 3. CHẤM CÂU HỎI TRẢ LỜI NGẮN (SHORT_ANSWER)
                    // Đúng 1 câu = 0.25 điểm
                    // ==========================================
                    else if ("SHORT_ANSWER".equalsIgnoreCase(questionType)) {
                        if (studentShortText != null && !studentShortText.trim().isEmpty()) {
                            String sqlExp = "SELECT answer_text FROM expected_answers WHERE question_id = ?";
                            try (PreparedStatement psExp = conn.prepareStatement(sqlExp)) {
                                psExp.setInt(1, questionId);
                                try (ResultSet rsExp = psExp.executeQuery()) {
                                    while (rsExp.next()) {
                                        String expected = rsExp.getString("answer_text");
                                        // So sánh không phân biệt hoa thường và loại bỏ khoảng trắng thừa
                                        if (expected != null && expected.trim().equalsIgnoreCase(studentShortText.trim())) {
                                            isCorrect = true;
                                            awardedPoints = (maxPoints != null && maxPoints.compareTo(BigDecimal.ZERO) > 0) 
                                                            ? maxPoints : new BigDecimal("0.25");
                                            break;
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Cộng dồn tổng điểm
                    totalScore = totalScore.add(awardedPoints);

                    // Cập nhật điểm cho từng câu trả lời vào bảng attempt_answers
                    psUp.setBoolean(1, isCorrect);
                    psUp.setBigDecimal(2, awardedPoints);
                    psUp.setInt(3, answerId);
                    psUp.addBatch();
                }
            }
            psUp.executeBatch();
            String sqlUpdateAttempt = """
                UPDATE attempts
                SET score = ?, status = 'GRADED', graded_at = NOW()
                WHERE attempt_id = ?
                  AND status = 'SUBMITTED'
                """;

            try (PreparedStatement psAtt = conn.prepareStatement(sqlUpdateAttempt)) {
                psAtt.setBigDecimal(1, totalScore);
                psAtt.setInt(2, attemptId);

                if (psAtt.executeUpdate() != 1) {
                    throw new SQLException(
                            "Không thể chuyển lượt thi từ SUBMITTED sang GRADED."
                    );
                }
            }

        }  
        return totalScore;
    }

    private BigDecimal getExistingGrade(Connection conn, int attemptId)
            throws SQLException {
        String sql = """
            SELECT status, score
            FROM attempts
            WHERE attempt_id = ?
            FOR UPDATE
            """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, attemptId);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalStateException("Không tìm thấy lượt thi.");
                }

                String status = rs.getString("status");

                if ("GRADED".equalsIgnoreCase(status)) {
                    BigDecimal score = rs.getBigDecimal("score");
                    if (score == null) {
                        throw new IllegalStateException(
                                "Bài đã chấm nhưng thiếu điểm tổng; cần kiểm tra dữ liệu."
                        );
                    }
                    return score;
                }

                if (!"SUBMITTED".equalsIgnoreCase(status)) {
                    throw new IllegalStateException("Chỉ chấm bài đã nộp.");
                }

                return null;
            }
        }
    }
}