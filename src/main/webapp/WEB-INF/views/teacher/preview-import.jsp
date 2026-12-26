
<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="java.util.List" %>
<%@ page import="com.onlineexam.service.ParsedQuestion" %>
<%@ page import="java.util.Base64" %>
<%@ page import="com.onlineexam.service.ExtractedDocument" %>

<%!
    private String escapeHtml(String value) {
        if (value == null) return "";

        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
%>

<%
    List<ParsedQuestion> questions =
            (List<ParsedQuestion>) session.getAttribute(
                    "pendingImportQuestions"
            );

    String examTitle = (String) session.getAttribute("pendingExamTitle");
    String token = (String) session.getAttribute("pendingImportToken");
    String errorMessage = (String) request.getAttribute("errorMessage");

    if (questions == null || examTitle == null || token == null) {
        response.sendRedirect(request.getContextPath() + "/teacher/exams");
        return;
    }
%>

<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Xem trước đề thi</title>

    <style>
        body {
            font-family: Arial, sans-serif;
            background: #f5f6fa;
            margin: 0;
            padding: 30px 15px;
        }

        .container {
            max-width: 950px;
            margin: auto;
        }

        .question {
            background: white;
            padding: 22px;
            margin: 18px 0;
            border: 1px solid #ddd;
            border-radius: 8px;
        }

        .field {
            margin-bottom: 16px;
        }

        label {
            display: block;
            font-weight: bold;
            margin-bottom: 7px;
        }

        input[type="text"], textarea {
            width: 100%;
            padding: 10px;
            border: 1px solid #ccc;
            border-radius: 5px;
            box-sizing: border-box;
            font: inherit;
        }

        textarea {
            resize: vertical;
        }

        .option {
            display: flex;
            align-items: center;
            gap: 10px;
            margin: 10px 0;
        }

        .option input[type="text"] {
            flex: 1;
        }

        .option input[type="checkbox"] {
            width: 18px;
            height: 18px;
        }

        .option label {
            margin: 0;
            white-space: nowrap;
            font-weight: normal;
        }

        .type-label {
            display: inline-block;
            padding: 5px 9px;
            border-radius: 4px;
            background: #edf2f7;
            margin-bottom: 15px;
            font-size: 13px;
        }

        .actions {
            display: flex;
            gap: 12px;
            margin-top: 25px;
        }

        button {
            padding: 12px 20px;
            border: none;
            border-radius: 5px;
            cursor: pointer;
            font-size: 15px;
        }

        .confirm {
            background: #198754;
            color: white;
        }

        .cancel {
            background: #ddd;
        }

        .error {
            background: #fce8e8;
            color: #a12626;
            padding: 12px;
            border-radius: 5px;
        }

        .empty {
            background: white;
            padding: 25px;
            border-radius: 8px;
        }
        .question-images {
            display: flex;
            flex-wrap: wrap;
            gap: 12px;
            margin: 15px 0;
        }

        .question-images img {
            max-width: 100%;
            max-height: 300px;
            object-fit: contain;
            border: 1px solid #ddd;
            border-radius: 6px;
        }
    </style>
</head>

<body>
<div class="container">

    <h1>Xem trước đề thi</h1>

    <h3><%= escapeHtml(examTitle) %></h3>

    <p>
        Số câu hỏi được nhận diện:
        <strong><%= questions.size() %></strong>
    </p>

    <% if (errorMessage != null) { %>
        <div class="error"><%= escapeHtml(errorMessage) %></div>
    <% } %>

    <% if (questions.isEmpty()) { %>
        <div class="empty">
            Bạn chưa import câu hỏi. Nếu xác nhận, hệ thống sẽ tạo một đề thi
            chưa có câu hỏi.
        </div>
    <% } %>

    <form method="post"
          action="<%= request.getContextPath() %>/teacher/exams">

        <input type="hidden" name="action" value="confirmImport">
        <input type="hidden" name="importToken"
               value="<%= escapeHtml(token) %>">
        <input type="hidden" name="questionCount"
               value="<%= questions.size() %>">

        <% for (int i = 0; i < questions.size(); i++) {
            ParsedQuestion q = questions.get(i);
        %>

        <div class="question">

            <h3>Câu <%= i + 1 %></h3>

            <div class="type-label">
                <% if ("SINGLE".equals(q.getQuestionType())) { %>
                    Trắc nghiệm một đáp án
                <% } else if ("TRUE_FALSE".equals(q.getQuestionType())) { %>
                    Đúng / Sai
                <% } else { %>
                    Trả lời ngắn
                <% } %>
            </div>

            <% if (!q.getImages().isEmpty()) { %>
                <div class="question-images">
                    <% for (ExtractedDocument.ImageData image : q.getImages()) {
                        String contentType = image.getContentType();

                        if (contentType == null || !contentType.matches(
                                "image/(png|jpeg|gif|webp)")) {
                            continue;
                        }

                        String base64 = Base64.getEncoder()
                                .encodeToString(image.getData());
                    %>

                        <img src="data:<%= contentType %>;base64,<%= base64 %>"
                            alt="Ảnh trong câu hỏi">

                    <% } %>
                </div>
            <% } %>

            <div class="field">
                <label>Nội dung câu hỏi</label>

                <textarea name="questionText_<%= i %>"
                          rows="3"
                          required><%= escapeHtml(q.getQuestionText()) %></textarea>
            </div>

            <% if ("SHORT_ANSWER".equals(q.getQuestionType())) { %>

                <div class="field">
                    <label>Đáp án (tối đa 4 ký tự)</label>

                    <input type="text"
                           name="shortAnswer_<%= i %>"
                           maxlength="4"
                           required
                           value="<%= escapeHtml(q.getShortAnswer()) %>">
                </div>

            <% } else { %>

                <div class="field">
                    <label>
                        <%= "TRUE_FALSE".equals(q.getQuestionType())
                                ? "Các mệnh đề đúng/sai"
                                : "Các lựa chọn và đáp án đúng" %>
                    </label>

                    <% for (int j = 0; j < q.getOptions().size(); j++) {
                        ParsedQuestion.Option option = q.getOptions().get(j);
                    %>

                    <div class="option">

                        <input type="text"
                               name="optionText_<%= i %>_<%= j %>"
                               required
                               value="<%= escapeHtml(option.getText()) %>">

                        <input type="checkbox"
                               id="correct_<%= i %>_<%= j %>"
                               name="optionCorrect_<%= i %>_<%= j %>"
                               value="true"
                               <%= option.isCorrect() ? "checked" : "" %>>

                        <label for="correct_<%= i %>_<%= j %>">
                            <%= "TRUE_FALSE".equals(q.getQuestionType())
                                    ? "Đúng"
                                    : "Đáp án đúng" %>
                        </label>

                    </div>

                    <% } %>
                </div>

            <% } %>

        </div>

        <% } %>

        <div class="actions">
            <button type="submit" class="confirm">
                Xác nhận và lưu đề thi
            </button>
        </div>
    </form>

    <form method="post"
          action="<%= request.getContextPath() %>/teacher/exams">

        <input type="hidden" name="action" value="cancelImport">

        <button type="submit" class="cancel">
            Hủy import
        </button>
    </form>

</div>
</body>
</html>
