package com.onlineexam.service;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ParsedQuestion implements Serializable {

    private static final long serialVersionUID = 1L;

    private String questionText;
    private String questionType;
    private String shortAnswer;
    private final List<Option> options = new ArrayList<>();
    private final List<ExtractedDocument.ImageData> images = new ArrayList<>();

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText;
    }

    public String getQuestionType() {
        return questionType;
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    public String getShortAnswer() {
        return shortAnswer;
    }

    public void setShortAnswer(String shortAnswer) {
        this.shortAnswer = shortAnswer;
    }

    public List<Option> getOptions() {
        return options;
    }

    public void addOption(String text, boolean correct) {
        options.add(new Option(text, correct));
    }

    public List<ExtractedDocument.ImageData> getImages() {
        return images;
    }

    public void addImage(ExtractedDocument.ImageData image) {
        if (image != null) {
            images.add(image);
        }
    }

    public static class Option implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String text;
        private final boolean correct;

        public Option(String text, boolean correct) {
            this.text = text;
            this.correct = correct;
        }

        public String getText() {
            return text;
        }

        public boolean isCorrect() {
            return correct;
        }
    }
}