package com.onlineexam.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.onlineexam.model.Attempt;
import com.onlineexam.util.DBConnection;

/**
 * Tầng truy xuất dữ liệu cho bảng Attempts (bài thi của thí sinh).
 */
public class AttemptDAO {

    // --- CÁC DTO PHỤC VỤ CONTROLLER VÀ VIEW ---
    private static final int SUBMISSION_GRACE_SECONDS = 10;
    private static final String ATTEMPT_DEADLINE_SQL =
        "LEAST(es.end_time, TIMESTAMPADD(MINUTE, e.duration_minutes, a.started_at))";

    public static class OptionDTO {
        public int optionId;
        public String optionText;

        public int getOptionId() { return optionId; }
        public String getOptionText() { return optionText; }
    }

    public static class ImageDTO {
        public int imageId;
        public String fileName;
        public String contentType;
        public byte[] imageData;

        public int getImageId() {
            return imageId;
        }

        public String getFileName() {
            return fileName;
        }

        public String getContentType() {
            return contentType;
        }

        public byte[] getImageData() {
            return imageData;
        }
    }

    public static class QuestionDTO {
        public int questionId;
        public String questionText;
        public String questionType;
        public BigDecimal points;
        public List<OptionDTO> options = new ArrayList<>();
        public List<ImageDTO> images = new ArrayList<>();

        public int getQuestionId() { return questionId; }
        public String getQuestionText() { return questionText; }
        public String getQuestionType() { return questionType; }
        public BigDecimal getPoints() { return points; }
        public List<OptionDTO> getOptions() { return options; }
        public List<ImageDTO> getImages() { return images;}
    }

    public static class SessionViewDTO {
        public int sessionId;
        public String sessionName;
        public String examTitle;
        public int durationMinutes;
        public String status;
        public String startTime;
        public String endTime;
        public boolean hasPassword;
        private boolean canStart;

        public int getSessionId() { return sessionId; }
        public String getSessionName() { return sessionName; }
        public String getExamTitle() { return examTitle; }
        public int getDurationMinutes() { return durationMinutes; }
        public String getStatus() { return status; }
        public String getStartTime() { return startTime; }
        public String getEndTime() { return endTime; }
        public boolean isHasPassword() { return hasPassword; }
        public boolean isCanStart() { return canStart; }
    }

    public static class TakeExamDetailDTO {
        private int attemptId;
        private int examId;
        private String examTitle;
        private String sessionName;
        private int durationMinutes;
        private List<QuestionDTO> questions = new ArrayList<>();

        public int getAttemptId() { return attemptId; }
        public void setAttemptId(int attemptId) { this.attemptId = attemptId; }
        public int getExamId() { return examId; }
        public void setExamId(int examId) { this.examId = examId; }
        public String getExamTitle() { return examTitle; }
        public void setExamTitle(String examTitle) { this.examTitle = examTitle; }
        public String getSessionName() { return sessionName; }
        public void setSessionName(String sessionName) { this.sessionName = sessionName; }
        public int getDurationMinutes() { return durationMinutes; }
        public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
        public List<QuestionDTO> getQuestions() { return questions; }
        public void setQuestions(List<QuestionDTO> questions) { this.questions = questions; }
    }

    public static class ExamWaitingDTO {

        private int attemptId;
        private int sessionId;

        private String examTitle;
        private String sessionName;

        private int durationMinutes;

        private Timestamp startedAt;
        private String status;

        private long remainingSeconds;

        public int getAttemptId() {
            return attemptId;
        }

        public void setAttemptId(int attemptId) {
            this.attemptId = attemptId;
        }

        public int getSessionId() {
            return sessionId;
        }

        public void setSessionId(int sessionId) {
            this.sessionId = sessionId;
        }

        public String getExamTitle() {
            return examTitle;
        }

        public void setExamTitle(String examTitle) {
            this.examTitle = examTitle;
        }

        public String getSessionName() {
            return sessionName;
        }

        public void setSessionName(String sessionName) {
            this.sessionName = sessionName;
        }

        public int getDurationMinutes() {
            return durationMinutes;
        }

        public void setDurationMinutes(int durationMinutes) {
            this.durationMinutes = durationMinutes;
        }

        public Timestamp getStartedAt() {
            return startedAt;
        }

        public void setStartedAt(Timestamp startedAt) {
            this.startedAt = startedAt;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public long getRemainingSeconds() {
            return remainingSeconds;
        }

        public void setRemainingSeconds(long remainingSeconds) {
            this.remainingSeconds = remainingSeconds;
        }
    }

    public static final class SubmissionExpiredException extends SQLException {
        public SubmissionExpiredException() {
            super("Bài thi đã quá hạn nộp.");
        }
    }

    private Connection connection;

    public AttemptDAO() {}

    public AttemptDAO(Connection connection) {
        this.connection = connection;
    }

    private Connection getActiveConnection() throws SQLException {
        if (this.connection != null && !this.connection.isClosed()) {
            return this.connection;
        }
        return DBConnection.getConnection();
    }

    // --- CÁC PHƯƠNG THỨC TRUY XUẤT CƠ BẢN ---

    public boolean insert(Attempt attempt) throws SQLException {
        String sql = "INSERT INTO Attempts (session_id, user_id, attempt_number, started_at, status) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, attempt.getSessionId());
            ps.setInt(2, attempt.getUserId());
            ps.setInt(3, attempt.getAttemptNumber());
            ps.setTimestamp(4, Timestamp.valueOf(attempt.getStartedAt()));
            ps.setString(5, attempt.getStatus());
            int affected = ps.executeUpdate();
            if (affected > 0) {
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) attempt.setAttemptId(rs.getInt(1));
                }
                return true;
            }
            return false;
        }
    }

    public Attempt findById(int attemptId) throws SQLException {
        String sql = "SELECT * FROM Attempts WHERE attempt_id = ?";
        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, attemptId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Attempt a = new Attempt();
                    a.setAttemptId(rs.getInt("attempt_id"));
                    a.setSessionId(rs.getInt("session_id"));
                    a.setUserId(rs.getInt("user_id"));
                    a.setAttemptNumber(rs.getInt("attempt_number"));
                    Timestamp st = rs.getTimestamp("started_at");
                    if (st != null) a.setStartedAt(st.toLocalDateTime());
                    Timestamp sub = rs.getTimestamp("submitted_at");
                    if (sub != null) a.setSubmittedAt(sub.toLocalDateTime());
                    a.setScore(rs.getBigDecimal("score"));
                    a.setStatus(rs.getString("status"));
                    return a;
                }
            }
        }
        return null;
    }

    // --- CÁC PHƯƠNG THỨC XỬ LÝ CA THI & BÀI THI CỦA HỌC SINH ---

    // 1. Danh sách ca thi mở cho học sinh
    public List<SessionViewDTO> findAvailableSessions() throws SQLException {
        List<SessionViewDTO> list = new ArrayList<>();
        String sql = """
            SELECT es.*, e.exam_title AS exam_title, e.duration_minutes,
                (
                    es.status IN ('OPEN', 'SCHEDULED')
                    AND CURRENT_TIMESTAMP(6) >= es.start_time
                    AND CURRENT_TIMESTAMP(6) < es.end_time
                ) AS can_start
            FROM exam_sessions es
            JOIN exams e ON es.exam_id = e.exam_id
            WHERE es.status IN ('OPEN', 'SCHEDULED')
            ORDER BY (es.status = 'OPEN') DESC, es.start_time ASC
        """;
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("HH:mm - dd/MM/yyyy");

        try (Connection conn = getActiveConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                SessionViewDTO s = new SessionViewDTO();
                s.canStart = rs.getBoolean("can_start");
                s.sessionId = rs.getInt("session_id");
                s.sessionName = rs.getString("session_name");
                s.examTitle = rs.getString("exam_title");
                s.durationMinutes = rs.getInt("duration_minutes");
                s.status = rs.getString("status");
                String pass = rs.getString("session_password");
                s.hasPassword = (pass != null && !pass.trim().isEmpty());

                if (rs.getTimestamp("start_time") != null) {
                    s.startTime = rs.getTimestamp("start_time").toLocalDateTime().format(dtf);
                }
                if (rs.getTimestamp("end_time") != null) {
                    s.endTime = rs.getTimestamp("end_time").toLocalDateTime().format(dtf);
                }
                list.add(s);
            }
        }
        return list;
    }

    // 2. Lấy hoặc tạo mới lượt làm bài (IN_PROGRESS)
    public enum StartStatus {
        STARTED,
        SESSION_UNAVAILABLE,
        WRONG_PASSWORD
    }

    public record StartResult(StartStatus status, int attemptId) {}

    public StartResult beginAttempt(
            int sessionId,
            int userId,
            String inputPassword
    ) throws SQLException {
        String lockSessionSql = """
            SELECT session_id
            FROM exam_sessions
            WHERE session_id = ?
            FOR UPDATE
            """;

        String sessionSql = """
            SELECT session_password,
                (
                    status IN ('OPEN', 'SCHEDULED')
                    AND CURRENT_TIMESTAMP(6) >= start_time
                    AND CURRENT_TIMESTAMP(6) < end_time
                ) AS can_start
            FROM exam_sessions
            WHERE session_id = ?
            """;

        String existingSql = """
            SELECT attempt_id, started_at
            FROM attempts
            WHERE session_id = ?
            AND user_id = ?
            AND status = 'IN_PROGRESS'
            ORDER BY attempt_id DESC
            LIMIT 1
            """;

        String resumePendingSql = """
            UPDATE attempts
            SET started_at = CURRENT_TIMESTAMP(6)
            WHERE attempt_id = ?
            AND status = 'IN_PROGRESS'
            AND started_at IS NULL
            """;

        String insertSql = """
            INSERT INTO attempts
                (session_id, user_id, attempt_number, started_at, status)
            SELECT ?, ?, COALESCE(MAX(attempt_number), 0) + 1,
                CURRENT_TIMESTAMP(6), 'IN_PROGRESS'
            FROM attempts
            WHERE session_id = ? AND user_id = ?
            """;

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                try (PreparedStatement ps = conn.prepareStatement(lockSessionSql)) {
                    ps.setInt(1, sessionId);

                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return new StartResult(StartStatus.SESSION_UNAVAILABLE, 0);
                        }
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(sessionSql)) {
                    ps.setInt(1, sessionId);

                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || !rs.getBoolean("can_start")) {
                            conn.rollback();
                            return new StartResult(StartStatus.SESSION_UNAVAILABLE, 0);
                        }

                        String password = rs.getString("session_password");

                        if (password != null && !password.isBlank()
                                && (inputPassword == null
                                    || !password.trim().equals(inputPassword.trim()))) {
                            conn.rollback();
                            return new StartResult(StartStatus.WRONG_PASSWORD, 0);
                        }
                    }
                }

                int attemptId = 0;
                boolean alreadyStarted = false;

                try (PreparedStatement ps = conn.prepareStatement(existingSql)) {
                    ps.setInt(1, sessionId);
                    ps.setInt(2, userId);

                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            attemptId = rs.getInt("attempt_id");
                            alreadyStarted = rs.getTimestamp("started_at") != null;
                        }
                    }
                }

                if (attemptId == 0) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            insertSql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setInt(1, sessionId);
                        ps.setInt(2, userId);
                        ps.setInt(3, sessionId);
                        ps.setInt(4, userId);
                        ps.executeUpdate();

                        try (ResultSet rs = ps.getGeneratedKeys()) {
                            if (!rs.next()) {
                                throw new SQLException("Không lấy được ID lượt thi.");
                            }

                            attemptId = rs.getInt(1);
                        }
                    }
                } else if (!alreadyStarted) {
                    try (PreparedStatement ps = conn.prepareStatement(resumePendingSql)) {
                        ps.setInt(1, attemptId);

                        if (ps.executeUpdate() != 1) {
                            throw new SQLException("Không thể bắt đầu lượt thi.");
                        }
                    }
                }

                conn.commit();
                return new StartResult(StartStatus.STARTED, attemptId);
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    // 3. Tải câu hỏi và các lựa chọn
    public List<QuestionDTO> loadExamQuestions(int examId) throws SQLException {
        try (Connection conn = getActiveConnection()) {
            return loadExamQuestions(examId, conn);
        }
    }

    public List<QuestionDTO> loadExamQuestions(int examId, Connection conn) throws SQLException {
        List<QuestionDTO> list = new ArrayList<>();
        String sql = """
            SELECT q.question_id, q.question_text, q.question_type, eq.points
            FROM exam_questions eq
            JOIN questions q ON eq.question_id = q.question_id
            WHERE eq.exam_id = ? 
            ORDER BY eq.display_order ASC
        """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, examId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    QuestionDTO q = new QuestionDTO();
                    q.questionId = rs.getInt("question_id");
                    q.questionText = rs.getString("question_text");
                    q.questionType = rs.getString("question_type");
                    q.points = rs.getBigDecimal("points");
                    q.options = loadOptions(q.questionId, conn);
                    q.images = loadQuestionImages(q.questionId, conn);

                    list.add(q);
                }
            }
        }
        return list;
    }

    public List<OptionDTO> loadOptions(int questionId, Connection conn) throws SQLException {
        List<OptionDTO> list = new ArrayList<>();
        String sql = "SELECT option_id, option_text FROM options WHERE question_id = ? ORDER BY display_order ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, questionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    OptionDTO o = new OptionDTO();
                    o.optionId = rs.getInt("option_id");
                    o.optionText = rs.getString("option_text");
                    list.add(o);
                }
            }
        }
        return list;
    }

    // Lấy chi tiết bài thi, đồng thời xác minh lượt thi thuộc học sinh đang đăng nhập
    public TakeExamDetailDTO getTakeExamDetail(int attemptId, int userId)
            throws SQLException {

        String sql = """
            SELECT a.attempt_id,
                es.session_name,
                e.exam_id,
                e.exam_title AS exam_title,
                e.duration_minutes
            FROM attempts a
            JOIN exam_sessions es ON a.session_id = es.session_id
            JOIN exams e ON es.exam_id = e.exam_id
            WHERE a.attempt_id = ?
            AND a.user_id = ?
            AND a.status = 'IN_PROGRESS'
        """;

        try (Connection conn = getActiveConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, attemptId);
            ps.setInt(2, userId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    TakeExamDetailDTO dto = new TakeExamDetailDTO();

                    dto.setAttemptId(rs.getInt("attempt_id"));
                    dto.setExamId(rs.getInt("exam_id"));
                    dto.setExamTitle(rs.getString("exam_title"));
                    dto.setSessionName(rs.getString("session_name"));
                    dto.setDurationMinutes(rs.getInt("duration_minutes"));

                    dto.setQuestions(
                        loadExamQuestions(dto.getExamId(), conn)
                    );

                    return dto;
                }
            }
        }

        return null;
    }

    // 5. Lưu toàn bộ bài nộp của học sinh (Sử dụng Transaction an toàn)
    public void submitAttemptAnswers(
            int attemptId,
            int userId,
            Map<String, String[]> parameterMap
    ) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // Xác minh lượt thi thuộc học sinh hiện tại
                // và vẫn đang trong trạng thái làm bài.
                String ownershipSql = """
                    SELECT a.started_at,
                        %s AS deadline_at
                    FROM attempts a
                    JOIN exam_sessions es ON es.session_id = a.session_id
                    JOIN exams e ON e.exam_id = es.exam_id
                    WHERE a.attempt_id = ?
                    AND a.user_id = ?
                    AND a.status = 'IN_PROGRESS'
                    FOR UPDATE
                    """.formatted(ATTEMPT_DEADLINE_SQL);

                try (PreparedStatement psOwner = conn.prepareStatement(ownershipSql)) {
                    psOwner.setInt(1, attemptId);
                    psOwner.setInt(2, userId);

                    try (ResultSet rsOwner = psOwner.executeQuery()) {
                        if (!rsOwner.next()) {
                            throw new SQLException(
                                    "Lượt thi không hợp lệ hoặc đã được nộp."
                            );
                        }

                        if (rsOwner.getTimestamp("started_at") == null
                                || rsOwner.getTimestamp("deadline_at") == null) {
                            throw new SQLException(
                                    "Lượt thi chưa bắt đầu hoặc chưa xác định được hạn nộp."
                            );
                        }
                    }
                }
                // Lấy danh sách câu hỏi theo attempt
                String qListSql = """
                    SELECT q.question_id, q.question_type 
                    FROM exam_questions eq
                    JOIN questions q ON eq.question_id = q.question_id
                    JOIN exam_sessions es ON eq.exam_id = es.exam_id
                    JOIN attempts a ON es.session_id = a.session_id
                    WHERE a.attempt_id = ?
                """;

                String deadlineSql = """
                    SELECT CURRENT_TIMESTAMP(6) >= es.start_time
                        AND CURRENT_TIMESTAMP(6) <= TIMESTAMPADD(SECOND, ?, %s)
                        AS can_submit
                    FROM attempts a
                    JOIN exam_sessions es ON es.session_id = a.session_id
                    JOIN exams e ON e.exam_id = es.exam_id
                    WHERE a.attempt_id = ?
                    """.formatted(ATTEMPT_DEADLINE_SQL);

                try (PreparedStatement psDeadline = conn.prepareStatement(deadlineSql)) {
                    psDeadline.setInt(1, SUBMISSION_GRACE_SECONDS);
                    psDeadline.setInt(2, attemptId);

                    try (ResultSet rsDeadline = psDeadline.executeQuery()) {
                        if (!rsDeadline.next() || !rsDeadline.getBoolean("can_submit")) {
                            throw new SubmissionExpiredException();
                        }
                    }
                }

                List<Integer> singleQIds = new ArrayList<>();
                List<Integer> tfQIds = new ArrayList<>();
                List<Integer> shortAnsQIds = new ArrayList<>();

                try (PreparedStatement psQ = conn.prepareStatement(qListSql)) {
                    psQ.setInt(1, attemptId);
                    try (ResultSet rsQ = psQ.executeQuery()) {
                        while (rsQ.next()) {
                            int qId = rsQ.getInt("question_id");
                            String type = rsQ.getString("question_type");
                            if ("SHORT_ANSWER".equalsIgnoreCase(type)) {
                                shortAnsQIds.add(qId);
                            } else if ("TRUE_FALSE".equalsIgnoreCase(type)) {
                                tfQIds.add(qId);
                            } else {
                                singleQIds.add(qId);
                            }
                        }
                    }
                }

                String insAnsSql = "INSERT INTO attempt_answers (attempt_id, question_id, points_awarded) VALUES (?, ?, 0)";
                String insOptSql = "INSERT INTO attempt_answer_options (answer_id, option_id) VALUES (?, ?)";

                // 5.1 Lưu trắc nghiệm một đáp án (SINGLE)
                String insertSingleOptionSql = """
                    INSERT INTO attempt_answer_options (answer_id, option_id)
                    SELECT ?, o.option_id
                    FROM options o
                    WHERE o.option_id = ?
                    AND o.question_id = ?
                    """;

                try (PreparedStatement psAnswer = conn.prepareStatement(
                            insAnsSql, Statement.RETURN_GENERATED_KEYS);
                    PreparedStatement psOption = conn.prepareStatement(insertSingleOptionSql)) {

                    for (int questionId : singleQIds) {
                        String[] values = parameterMap.get("q_" + questionId);

                        // Nút radio chưa được chọn: giữ hành vi bỏ trống câu.
                        if (values == null || values.length == 0) {
                            continue;
                        }

                        if (values.length != 1) {
                            throw new SQLException(
                                    "Câu một đáp án chỉ được có một lựa chọn."
                            );
                        }

                        String value = values[0];
                        if (value == null || value.isBlank()) {
                            continue;
                        }

                        int optionId;
                        try {
                            optionId = Integer.parseInt(value.trim());
                        } catch (NumberFormatException e) {
                            throw new SQLException("Mã lựa chọn không hợp lệ.", e);
                        }

                        psAnswer.setInt(1, attemptId);
                        psAnswer.setInt(2, questionId);
                        psAnswer.executeUpdate();

                        int answerId;
                        try (ResultSet keys = psAnswer.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException("Không lấy được mã câu trả lời vừa lưu.");
                            }
                            answerId = keys.getInt(1);
                        }

                        psOption.setInt(1, answerId);
                        psOption.setInt(2, optionId);
                        psOption.setInt(3, questionId);

                        if (psOption.executeUpdate() != 1) {
                            throw new SQLException("Lựa chọn không thuộc câu hỏi đang trả lời.");
                        }
                    }
                }

                // 5.2 Lưu từng ý của câu đúng/sai
                String insertTrueFalseOptionSql = """
                    INSERT INTO attempt_answer_options (
                        answer_id, option_id, selected_value
                    )
                    VALUES (?, ?, ?)
                    """;

                try (PreparedStatement psAnswer = conn.prepareStatement(
                            insAnsSql, Statement.RETURN_GENERATED_KEYS);
                    PreparedStatement psOption = conn.prepareStatement(insertTrueFalseOptionSql)) {

                    for (int questionId : tfQIds) {
                        List<OptionDTO> options = loadOptions(questionId, conn);

                        psAnswer.setInt(1, attemptId);
                        psAnswer.setInt(2, questionId);
                        psAnswer.executeUpdate();

                        int answerId;
                        try (ResultSet keys = psAnswer.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException(
                                        "Không lấy được mã câu trả lời đúng/sai vừa lưu."
                                );
                            }
                            answerId = keys.getInt(1);
                        }

                        for (OptionDTO option : options) {
                            String[] values = parameterMap.get("tf_opt_" + option.optionId);

                            if (values == null) {
                                // Học sinh chưa chọn Đúng hoặc Sai cho ý này.
                                continue;
                            }

                            if (values.length != 1) {
                                throw new SQLException("Mỗi ý chỉ được chọn Đúng hoặc Sai một lần.");
                            }

                            boolean selectedValue;
                            if ("true".equalsIgnoreCase(values[0])) {
                                selectedValue = true;
                            } else if ("false".equalsIgnoreCase(values[0])) {
                                selectedValue = false;
                            } else {
                                throw new SQLException("Giá trị trả lời đúng/sai không hợp lệ.");
                            }

                            psOption.setInt(1, answerId);
                            psOption.setInt(2, option.optionId);
                            psOption.setBoolean(3, selectedValue);
                            psOption.addBatch();
                        }

                        psOption.executeBatch();
                        psOption.clearBatch();
                    }
                }

                // 5.3 Lưu câu trả lời ngắn (SHORT_ANSWER)
                String insShortSql = "INSERT INTO attempt_answers (attempt_id, question_id, answer_text, points_awarded) VALUES (?, ?, ?, 0)";
                for (int qId : shortAnsQIds) {
                    String[] vals = parameterMap.get("short_q_" + qId);
                    String shortText = (vals != null && vals.length > 0) ? vals[0] : null;
                    if (shortText != null && !shortText.trim().isEmpty()) {
                        try (PreparedStatement psS = conn.prepareStatement(insShortSql)) {
                            psS.setInt(1, attemptId);
                            psS.setInt(2, qId);
                            psS.setString(3, shortText.trim());
                            psS.executeUpdate();
                        }
                    }
                }

                // 5.4 Cập nhật trạng thái bài thi sang SUBMITTED
                String updateAttSql = """
                    UPDATE attempts
                    SET submitted_at = NOW(),
                        status = 'SUBMITTED'
                    WHERE attempt_id = ?
                    AND user_id = ?
                    AND status = 'IN_PROGRESS'
                """;

                try (PreparedStatement psUp = conn.prepareStatement(updateAttSql)) {
                    psUp.setInt(1, attemptId);
                    psUp.setInt(2, userId);

                    if (psUp.executeUpdate() != 1) {
                        throw new SQLException("Không thể cập nhật trạng thái lượt thi.");
                    }
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    public ExamWaitingDTO getExamWaitingInfo(
        int attemptId,
        int userId
    ) throws SQLException {

        String sql = """
            SELECT
                a.attempt_id,
                a.session_id,
                a.started_at,
                a.status,
                es.session_name,
                e.exam_title,
                e.duration_minutes,

                CASE
                    WHEN a.started_at IS NULL OR CURRENT_TIMESTAMP(6) < es.start_time THEN 0
                    ELSE GREATEST(
                        0,
                        CEILING(TIMESTAMPDIFF(
                            MICROSECOND,
                            CURRENT_TIMESTAMP(6),
                            %s
                        ) / 1000000.0)
                    )
                END AS remaining_seconds

            FROM attempts a
            JOIN exam_sessions es
                ON a.session_id = es.session_id
            JOIN exams e
                ON es.exam_id = e.exam_id

            WHERE a.attempt_id = ?
            AND a.user_id = ?
            AND a.status = 'IN_PROGRESS'
        """.formatted(ATTEMPT_DEADLINE_SQL);

        try (Connection conn = getActiveConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, attemptId);
            ps.setInt(2, userId);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {

                    ExamWaitingDTO dto = new ExamWaitingDTO();

                    dto.setAttemptId(rs.getInt("attempt_id"));
                    dto.setSessionId(rs.getInt("session_id"));

                    dto.setSessionName(rs.getString("session_name"));
                    dto.setExamTitle(rs.getString("exam_title"));

                    dto.setDurationMinutes(
                        rs.getInt("duration_minutes")
                    );

                    dto.setStartedAt(
                        rs.getTimestamp("started_at")
                    );

                    dto.setStatus(rs.getString("status"));

                    dto.setRemainingSeconds(
                        rs.getLong("remaining_seconds")
                    );

                    return dto;
                }
            }
        }

        return null;
    }

    public List<ImageDTO> loadQuestionImages(
        int questionId, Connection conn) throws SQLException {

        List<ImageDTO> list = new ArrayList<>();

        String sql = "SELECT image_id, file_name, content_type, image_data "
                + "FROM Question_Images "
                + "WHERE question_id = ? "
                + "ORDER BY display_order ASC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, questionId);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {
                    ImageDTO image = new ImageDTO();

                    image.imageId = rs.getInt("image_id");
                    image.fileName = rs.getString("file_name");
                    image.contentType = rs.getString("content_type");
                    image.imageData = rs.getBytes("image_data");

                    list.add(image);
                }
            }
        }

        return list;
    }
}