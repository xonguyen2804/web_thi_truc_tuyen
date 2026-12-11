
package com.onlineexam.controller;

import com.onlineexam.dao.ExamDAO;
import com.onlineexam.model.Exam;
import com.onlineexam.model.User;
import com.onlineexam.service.ExamFileExtractor;
import com.onlineexam.service.ExtractedDocument;
import com.onlineexam.service.ParsedQuestion;
import com.onlineexam.service.QuestionParser;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.Part;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@WebServlet({"/teacher/exams", "/exams"})
@MultipartConfig(
        maxFileSize = 5 * 1024 * 1024,
        maxRequestSize = 6 * 1024 * 1024
)
public class ExamServlet extends HttpServlet {

    private final ExamDAO examDAO = new ExamDAO();

    @Override
    protected void doGet(
            HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        HttpSession session = request.getSession(false);
        User user = getSessionUser(session);

        if (user == null) {
            response.sendRedirect(
                    request.getContextPath() + "/auth/login"
            );
            return;
        }

        if (!hasTeacherPermission(user)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        // Mở lại Preview nếu xác nhận import gặp lỗi
        if ("true".equals(request.getParameter("preview"))
                && session.getAttribute("pendingImportQuestions") != null) {

            request.setAttribute(
                    "errorMessage",
                    session.getAttribute("importError")
            );

            session.removeAttribute("importError");

            request.getRequestDispatcher(
                    "/WEB-INF/views/teacher/preview-import.jsp"
            ).forward(request, response);

            return;
        }

        try {
            List<Exam> exams = examDAO.findAll();

            request.setAttribute("exams", exams);

            request.setAttribute(
                    "errorMessage",
                    session.getAttribute("examError")
            );

            session.removeAttribute("examError");

            request.getRequestDispatcher(
                    "/WEB-INF/views/teacher/exams.jsp"
            ).forward(request, response);

        } catch (SQLException e) {
            throw new ServletException("Không thể tải danh sách đề thi.", e);
        }
    }

    @Override
    protected void doPost(
            HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        HttpSession session = request.getSession(false);
        User user = getSessionUser(session);

        if (user == null) {
            response.sendRedirect(
                    request.getContextPath() + "/auth/login"
            );
            return;
        }

        if (!hasTeacherPermission(user)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String action = request.getParameter("action");

        try {
            if ("cancelImport".equals(action)) {
                clearPendingImport(session);

                response.sendRedirect(
                        request.getContextPath() + "/teacher/exams"
                );

                return;
            }

            if ("confirmImport".equals(action)) {
                confirmImport(request, response, session, user);
                return;
            }

            previewImport(request, response, session);

        } catch (Exception e) {
            e.printStackTrace();

            if ("confirmImport".equals(action)) {
                session.setAttribute(
                        "importError",
                        "Không thể lưu đề thi. Dữ liệu chưa được ghi nhận. "
                                + "Bạn có thể thử xác nhận lại."
                );

                response.sendRedirect(
                        request.getContextPath()
                                + "/teacher/exams?preview=true"
                );

            } else {
                session.setAttribute(
                        "examError",
                        "Không thể xử lý file. Vui lòng kiểm tra lại file "
                                + "và thông tin đề thi."
                );

                response.sendRedirect(
                        request.getContextPath() + "/teacher/exams"
                );
            }
        }
    }

    private void previewImport(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpSession session) throws Exception {

        String title = request.getParameter("examTitle");
        String duration = request.getParameter("durationMinutes");
        String passScore = request.getParameter("passScore");
        String status = request.getParameter("status");

        validateExamInformation(title, duration, passScore, status);

        List<ParsedQuestion> questions = new ArrayList<>();

        Part filePart = request.getPart("examFile");

        if (filePart != null && filePart.getSize() > 0) {

                String fileName = filePart.getSubmittedFileName();

                if (fileName == null || fileName.isBlank()) {
                        throw new IllegalArgumentException("Tên file không hợp lệ.");
                }

                String extractedText;

                ExtractedDocument extractedDocument;

        try (InputStream input = filePart.getInputStream()) {
                extractedDocument = ExamFileExtractor.extractDocument(input, fileName);
        }

        questions = new QuestionParser().parse(extractedDocument);

        if (questions.isEmpty()) {
                throw new IllegalArgumentException(
                        "Không tìm thấy câu hỏi trong file."
                );
        }
        }

        // Lưu thông tin tạm trong Session, chưa ghi database
        session.setAttribute("pendingExamTitle", title.trim());
        session.setAttribute("pendingExamDuration", duration);
        session.setAttribute("pendingExamPassScore", passScore);
        session.setAttribute("pendingExamStatus", status);
        session.setAttribute("pendingImportQuestions", questions);
        session.setAttribute("pendingImportToken", UUID.randomUUID().toString());

        request.setAttribute("errorMessage", null);

        request.getRequestDispatcher(
                "/WEB-INF/views/teacher/preview-import.jsp"
        ).forward(request, response);
    }

    private void confirmImport(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpSession session,
            User user) throws Exception {

        List<ParsedQuestion> originalQuestions =
                (List<ParsedQuestion>) session.getAttribute(
                        "pendingImportQuestions"
                );

        if (originalQuestions == null) {
            throw new IllegalArgumentException(
                    "Phiên import đã hết hạn. Vui lòng upload lại."
            );
        }

        String expectedToken = (String) session.getAttribute(
                "pendingImportToken"
        );

        String submittedToken = request.getParameter("importToken");

        if (expectedToken == null || !expectedToken.equals(submittedToken)) {
            throw new IllegalArgumentException(
                    "Yêu cầu xác nhận không hợp lệ."
            );
        }

        int questionCount = Integer.parseInt(
                request.getParameter("questionCount")
        );

        if (questionCount != originalQuestions.size()) {
            throw new IllegalArgumentException(
                    "Số lượng câu hỏi không hợp lệ."
            );
        }

        List<ParsedQuestion> editedQuestions = new ArrayList<>();

        for (int i = 0; i < originalQuestions.size(); i++) {

            ParsedQuestion original = originalQuestions.get(i);
            ParsedQuestion edited = new ParsedQuestion();

            String questionText = request.getParameter(
                    "questionText_" + i
            );

            if (questionText == null || questionText.isBlank()) {
                throw new IllegalArgumentException(
                        "Câu " + (i + 1) + " chưa có nội dung."
                );
            }

        edited.setQuestionText(questionText.trim());
        edited.setQuestionType(original.getQuestionType());

        for (ExtractedDocument.ImageData image : original.getImages()) {
                edited.addImage(image);
        }
            if ("SHORT_ANSWER".equals(original.getQuestionType())) {

                String answer = request.getParameter("shortAnswer_" + i);

                if (answer == null || answer.isBlank()
                        || answer.trim().length() > 4) {

                    throw new IllegalArgumentException(
                            "Đáp án câu " + (i + 1)
                                    + " phải có từ 1 đến 4 ký tự."
                    );
                }

                edited.setShortAnswer(answer.trim());

            } else {

                int optionCount = original.getOptions().size();

                for (int j = 0; j < optionCount; j++) {

                    String optionText = request.getParameter(
                            "optionText_" + i + "_" + j
                    );

                    if (optionText == null || optionText.isBlank()) {
                        throw new IllegalArgumentException(
                                "Lựa chọn " + (j + 1)
                                        + " của câu " + (i + 1)
                                        + " chưa có nội dung."
                        );
                    }

                    boolean correct = "true".equals(
                            request.getParameter(
                                    "optionCorrect_" + i + "_" + j
                            )
                    );

                    edited.addOption(optionText.trim(), correct);
                }
            }

            editedQuestions.add(edited);
        }

        // Giữ lại nội dung đã chỉnh sửa nếu transaction thất bại
        session.setAttribute("pendingImportQuestions", editedQuestions);

        Exam exam = new Exam();

        exam.setCreatedBy(user.getUserId());
        exam.setExamTitle(
                (String) session.getAttribute("pendingExamTitle")
        );
        exam.setDescription(null);
        exam.setDurationMinutes(
                Integer.parseInt(
                        (String) session.getAttribute("pendingExamDuration")
                )
        );
        exam.setPassScore(
                new BigDecimal(
                        (String) session.getAttribute("pendingExamPassScore")
                )
        );
        exam.setStatus(
                (String) session.getAttribute("pendingExamStatus")
        );

        // Tạo đề và lưu câu hỏi trong cùng transaction
        examDAO.createExamWithQuestions(exam, editedQuestions);

        clearPendingImport(session);

        response.sendRedirect(
                request.getContextPath()
                        + "/teacher/exams?success=true"
        );
    }

    private void validateExamInformation(
            String title,
            String duration,
            String passScore,
            String status) {

        if (title == null || title.isBlank() || title.trim().length() > 200) {
            throw new IllegalArgumentException(
                    "Tên đề thi phải có từ 1 đến 200 ký tự."
            );
        }

        int durationValue = Integer.parseInt(duration);

        if (durationValue <= 0) {
            throw new IllegalArgumentException(
                    "Thời gian làm bài phải lớn hơn 0."
            );
        }

        BigDecimal score = new BigDecimal(passScore);

        if (score.compareTo(BigDecimal.ZERO) < 0
                || score.compareTo(BigDecimal.TEN) > 0) {
            throw new IllegalArgumentException(
                    "Điểm đạt phải nằm trong khoảng 0 đến 10."
            );
        }

        if (!"DRAFT".equals(status) && !"PUBLISHED".equals(status)) {
            throw new IllegalArgumentException(
                    "Trạng thái đề thi không hợp lệ."
            );
        }
    }

    private User getSessionUser(HttpSession session) {
        return session != null
                ? (User) session.getAttribute("user")
                : null;
    }

    private boolean hasTeacherPermission(User user) {

        String roleName = user.getRole() != null
                ? user.getRole().getRoleName()
                : "";

        return "TEACHER".equalsIgnoreCase(roleName)
                || "ADMIN".equalsIgnoreCase(roleName);
    }

    private void clearPendingImport(HttpSession session) {

        session.removeAttribute("pendingExamTitle");
        session.removeAttribute("pendingExamDuration");
        session.removeAttribute("pendingExamPassScore");
        session.removeAttribute("pendingExamStatus");
        session.removeAttribute("pendingImportQuestions");
        session.removeAttribute("pendingImportToken");
        session.removeAttribute("importError");
    }
}
