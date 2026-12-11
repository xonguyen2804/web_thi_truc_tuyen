
package com.onlineexam.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class QuestionParser {

    public List<ParsedQuestion> parse(InputStream input) throws IOException {
        ExtractedDocument document = new ExtractedDocument();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {

            StringBuilder text = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                text.append(line).append(System.lineSeparator());
            }

            document.addText(text.toString());
        }

        return parse(document);
    }

    public List<ParsedQuestion> parse(ExtractedDocument document) {

        List<ParsedQuestion> questions = new ArrayList<>();
        List<ExtractedDocument.ImageData> pendingImages = new ArrayList<>();

        ParsedQuestion currentQuestion = null;

        for (ExtractedDocument.Block block : document.getBlocks()) {

            if (block.getType() == ExtractedDocument.BlockType.IMAGE) {
                ExtractedDocument.ImageData image = block.getImage();

                if (currentQuestion == null) {
                    pendingImages.add(image);
                } else {
                    currentQuestion.addImage(image);
                }

                continue;
            }

            String[] lines = block.getText().split("\\R");

            for (String rawLine : lines) {
                String line = rawLine.trim();

                if (line.isEmpty()) {
                    continue;
                }

                // 1. Nhận diện câu hỏi
                if (line.matches("^(Câu|Cau)\\s*\\d+[:\\.].*")) {

                    if (currentQuestion != null) {
                        finishQuestion(currentQuestion, questions);
                    }

                    currentQuestion = new ParsedQuestion();

                    currentQuestion.setQuestionText(
                            line.replaceFirst(
                                    "^(Câu|Cau)\\s*\\d+[:\\.]\\s*", ""
                            ).trim()
                    );

                    for (ExtractedDocument.ImageData image : pendingImages) {
                        currentQuestion.addImage(image);
                    }
                    pendingImages.clear();

                    continue;
                }

                if (currentQuestion == null) {
                    continue;
                }

                // 2. Nhận diện SINGLE
                if (line.matches("^[A-D][\\.\\)]\\s*.*")) {

                    currentQuestion.setQuestionType("SINGLE");

                    boolean isCorrect = line.endsWith(" *");

                    String cleanText = line.substring(2)
                            .replaceAll("\\s*\\*$", "")
                            .trim();

                    currentQuestion.addOption(cleanText, isCorrect);
                    continue;
                }

                // 3. Nhận diện TRUE_FALSE
                if (line.matches("^(Ý|Y)\\s*\\d+[:\\.].*")) {

                    currentQuestion.setQuestionType("TRUE_FALSE");

                    boolean isCorrect = line.endsWith(" Đ")
                            || line.endsWith(" đ");

                    String cleanText = line
                            .replaceFirst(
                                    "^(Ý|Y)\\s*\\d+[:\\.]\\s*", ""
                            )
                            .replaceAll("\\s+[ĐđSs]$", "")
                            .trim();

                    currentQuestion.addOption(cleanText, isCorrect);
                    continue;
                }

                // 4. Nhận diện SHORT_ANSWER
                if (currentQuestion.getOptions().isEmpty()) {

                    currentQuestion.setQuestionType("SHORT_ANSWER");

                    String answer = line.trim();

                    if (answer.length() > 4) {
                        answer = answer.substring(0, 4);
                    }

                    currentQuestion.setShortAnswer(answer);
                }
            }
        }

        if (currentQuestion != null) {
            finishQuestion(currentQuestion, questions);
        }

        // Trường hợp tài liệu chỉ có ảnh mà không có câu hỏi:
        // không tự tạo câu hỏi giả để chứa ảnh.

        return questions;
    }

    private void finishQuestion(
            ParsedQuestion question, List<ParsedQuestion> questions) {

        if (question.getQuestionType() == null) {
            question.setQuestionType("SINGLE");
        }

        questions.add(question);
    }
}
