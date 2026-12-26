package com.onlineexam.controller;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.HandlerMapping;

import com.onlineexam.dao.AttemptDAO;
import com.onlineexam.model.User;
import com.onlineexam.service.GradingService;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping({
        "/student/exams",
        "/student/check-pass",
        "/student/take-exam",
        "/student/start-exam",
        "/student/submit-exam"
})
public class AttemptServlet{

    private final AttemptDAO attemptDAO = new AttemptDAO();
    private final GradingService gradingService = new GradingService();

    // =========================================================
    // GET
    // =========================================================

    @GetMapping
    public void doGet(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws ServletException, IOException {

        User user = getLoggedInUser(request);

        if (user == null) {
            response.sendRedirect(
                request.getContextPath() + "/auth/login"
            );
            return;
        }

        if (!isStudent(user)) {
            response.sendError(
                HttpServletResponse.SC_FORBIDDEN,
                "Bạn không có quyền truy cập chức năng này."
            );
            return;
        }

        String path = (String) request.getAttribute(
                HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE
        );

        if ("/student/take-exam".equals(path)) {
            handleTakeExamPage(request, response, user);
        } else {
            handleAvailableExamsPage(request, response);
        }
    }

    // =========================================================
    // POST
    // =========================================================

    @PostMapping
    public void doPost(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws ServletException, IOException {

        User user = getLoggedInUser(request);

        if (user == null) {
            response.sendRedirect(
                request.getContextPath() + "/auth/login"
            );
            return;
        }

        if (!isStudent(user)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String path = (String) request.getAttribute(
                HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE
        );

        if ("/student/check-pass".equals(path)) {
            handleVerifyPassAndStart(request, response, user);

        } else if ("/student/submit-exam".equals(path)) {
            handleSubmitExam(request, response, user);

        } else {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    // =========================================================
    // COMMON
    // =========================================================

    private User getLoggedInUser(HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if (session == null) {
            return null;
        }

        Object obj = session.getAttribute("user");

        return (obj instanceof User) ? (User) obj : null;
    }

    private boolean isStudent(User user) {

        return user.getRole() != null
            && "STUDENT".equalsIgnoreCase(
                user.getRole().getRoleName()
            );
    }

    private Integer parsePositiveInt(String value) {

        try {
            int number = Integer.parseInt(value);

            return number > 0 ? number : null;

        } catch (NumberFormatException e) {
            return null;
        }
    }

    // =========================================================
    // 1. AVAILABLE EXAMS
    // =========================================================

    private void handleAvailableExamsPage(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws ServletException, IOException {

        try {

            List<AttemptDAO.SessionViewDTO> sessions =
                attemptDAO.findAvailableSessions();

            request.setAttribute("sessions", sessions);

            request.getRequestDispatcher(
                "/WEB-INF/views/student/available-exams.jsp"
            ).forward(request, response);

        } catch (SQLException e) {

            e.printStackTrace();

            response.sendError(
                HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                "Lỗi lấy danh sách ca thi."
            );
        }
    }

    // =========================================================
    // 3. TAKE EXAM PAGE
    // Nếu chưa bắt đầu: hiển thị màn hình chờ
    // Nếu đã bắt đầu: khôi phục bài thi
    // =========================================================

    private void handleTakeExamPage(
        HttpServletRequest request,
        HttpServletResponse response,
        User user
    ) throws ServletException, IOException {

        Integer attemptId = parsePositiveInt(
            request.getParameter("attemptId")
        );

        if (attemptId == null) {
            response.sendRedirect(
                request.getContextPath() + "/student/exams"
            );
            return;
        }

        try {
            // Kiểm tra Attempt thuộc học sinh hiện tại
            AttemptDAO.ExamWaitingDTO examInfo =
                attemptDAO.getExamWaitingInfo(
                    attemptId,
                    user.getUserId()
                );

            if (examInfo == null) {
                response.sendError(
                    HttpServletResponse.SC_FORBIDDEN,
                    "Bạn không có quyền truy cập lượt thi này."
                );
                return;
            }

            // Chưa bắt đầu thì không cho truy cập trực tiếp đề thi
            if (examInfo.getStartedAt() == null) {
                response.sendRedirect(
                    request.getContextPath() + "/student/exams"
                );
                return;
            }

            long remainingSeconds = examInfo.getRemainingSeconds();

            if (remainingSeconds <= 0) {
                response.sendError(
                    HttpServletResponse.SC_GONE,
                    "Bài thi đã hết thời gian."
                );
                return;
            }

            // Lấy câu hỏi, tiếp tục xác minh quyền sở hữu
            AttemptDAO.TakeExamDetailDTO detail =
                attemptDAO.getTakeExamDetail(
                    attemptId,
                    user.getUserId()
                );

            if (detail == null) {
                response.sendError(
                    HttpServletResponse.SC_FORBIDDEN
                );
                return;
            }

            request.setAttribute("attemptId", detail.getAttemptId());
            request.setAttribute("examTitle", detail.getExamTitle());
            request.setAttribute("sessionName", detail.getSessionName());
            request.setAttribute("durationMinutes", detail.getDurationMinutes());
            request.setAttribute("questions", detail.getQuestions());
            request.setAttribute("remainingSeconds", remainingSeconds);

            request.getRequestDispatcher(
                "/WEB-INF/views/student/take-exam.jsp"
            ).forward(request, response);

        } catch (SQLException e) {
            e.printStackTrace();

            response.sendError(
                HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                "Lỗi tải bài thi."
            );
        }
    }

    // Xác thực mật khẩu và bắt đầu thi ngay lập tức
    private void handleVerifyPassAndStart(
            HttpServletRequest request,
            HttpServletResponse response,
            User user
    ) throws IOException {
        String contextPath = request.getContextPath();
        Integer sessionId = parsePositiveInt(request.getParameter("sessionId"));

        if (sessionId == null) {
            response.sendRedirect(contextPath + "/student/exams");
            return;
        }

        try {
            AttemptDAO.StartResult result = attemptDAO.beginAttempt(
                    sessionId,
                    user.getUserId(),
                    request.getParameter("sessionPassword")
            );

            switch (result.status()) {
                case STARTED -> response.sendRedirect(
                        contextPath + "/student/take-exam?attemptId=" + result.attemptId()
                );
                case SESSION_UNAVAILABLE -> response.sendError(
                        HttpServletResponse.SC_FORBIDDEN,
                        "Ca thi chưa tới giờ, đã kết thúc hoặc đã đóng."
                );
                case WRONG_PASSWORD -> response.sendRedirect(
                        contextPath + "/student/exams?error=Mat+khau+phong+thi+khong+dung"
                );
            }
        } catch (SQLException e) {
            request.getServletContext().log("Không thể bắt đầu lượt thi.", e);
            response.sendError(
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Không thể bắt đầu bài thi."
            );
        }
    }

    // =========================================================
    // 6. SUBMIT EXAM
    // =========================================================

    private void handleSubmitExam(
            HttpServletRequest request,
            HttpServletResponse response,
            User user
    ) throws ServletException, IOException {

        Integer attemptId = parsePositiveInt(
            request.getParameter("attemptId")
        );

        if (attemptId == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        try {

            // DAO phải xác thực quyền sở hữu và thời hạn làm bài
            attemptDAO.submitAttemptAnswers(
                attemptId,
                user.getUserId(),
                request.getParameterMap()
            );

            try {
                gradingService.gradeAttempt(attemptId);
            } catch (IllegalStateException gradingError) {
                request.getServletContext().log(
                        "Đã nhận bài nhưng chưa xác nhận được kết quả chấm. attemptId="
                                + attemptId,
                        gradingError
                );

                response.setStatus(HttpServletResponse.SC_ACCEPTED);
                response.setContentType("text/plain;charset=UTF-8");
                response.getWriter().println(
                        "Hệ thống đã nhận bài của bạn. "
                        + "Kết quả chưa sẵn sàng. Bạn không cần nộp lại."
                );
                return;
            }

            response.sendRedirect(
                request.getContextPath()
                + "/student/results?attemptId=" + attemptId
            );
        } catch (AttemptDAO.SubmissionExpiredException e) {
            response.sendError(
                    HttpServletResponse.SC_GONE,
                    "Đã hết thời gian nhận bài của lượt thi này."
            );
        } catch (Exception e) {

            e.printStackTrace();

            response.sendRedirect(
                request.getContextPath()
                + "/student/exams?error=Khong+the+nop+bai"
            );
        }
    }
}
