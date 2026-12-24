
package com.onlineexam.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.pdfbox.util.Matrix;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFPictureData;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

public final class ExamFileExtractor {

    private ExamFileExtractor() {
    }

    public static String extract(InputStream input, String fileName)
            throws IOException {
        return extractDocument(input, fileName).getAllText();
    }

    public static ExtractedDocument extractDocument(
            InputStream input, String fileName) throws IOException {

        if (input == null || fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("File không hợp lệ.");
        }

        String lowerName = fileName.toLowerCase();
        ExtractedDocument result = new ExtractedDocument();

        if (lowerName.endsWith(".txt")) {
            result.addText(new String(
                    input.readAllBytes(), StandardCharsets.UTF_8
            ));
            return result;
        }

        if (lowerName.endsWith(".pdf")) {
            return extractPdf(input);
        }

        if (lowerName.endsWith(".docx")) {
            extractDocx(input, result);
            return result;
        }

        throw new IllegalArgumentException(
                "Chỉ hỗ trợ file TXT, PDF và DOCX."
        );
    }

    // ==================== PDF ====================

    private static ExtractedDocument extractPdf(InputStream input)
            throws IOException {

        ExtractedDocument result = new ExtractedDocument();

        try (PDDocument document = Loader.loadPDF(input.readAllBytes())) {

            if (document.isEncrypted()) {
                throw new IOException("PDF được bảo vệ bằng mật khẩu.");
            }

            PDFWithImagesStripper stripper =
                    new PDFWithImagesStripper();

            stripper.getText(document);

            if (!stripper.hasText()) {
                throw new IOException(
                        "Không tìm thấy văn bản trong PDF. "
                        + "Có thể đây là PDF scan và cần OCR."
                );
            }

            for (PDFEvent event : stripper.getEvents()) {

                if (event.image != null) {
                    result.addImage(event.image);
                } else if (event.text != null) {
                    result.addText(event.text);
                }
            }
        }

        return result;
    }

    private static class PDFEvent {
        float y;
        float x;
        String text;
        ExtractedDocument.ImageData image;

        PDFEvent(float x, float y, String text,
                 ExtractedDocument.ImageData image) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.image = image;
        }
    }

    private static class PDFWithImagesStripper extends PDFTextStripper {

        private final List<PDFEvent> events = new ArrayList<>();
        private int pageNumber;
        private float pageHeight;
        private boolean hasText;

        PDFWithImagesStripper() throws IOException {
            setSortByPosition(true);
        }

        List<PDFEvent> getEvents() {
            events.sort(
                    Comparator.comparingInt((PDFEvent e) -> pageNumberOf(e))
                            .thenComparingDouble(e -> e.y)
                            .thenComparingDouble(e -> e.x)
            );

            return events;
        }

        private int pageNumberOf(PDFEvent event) {
            return eventPageNumbers.get(events.indexOf(event));
        }

        private final List<Integer> eventPageNumbers = new ArrayList<>();

        boolean hasText() {
            return hasText;
        }

        @Override
        protected void startPage(PDPage page) throws IOException {
            super.startPage(page);
            pageNumber++;
            pageHeight = page.getCropBox().getHeight();
        }

        @Override
        protected void writeString(
                String text, List<TextPosition> positions)
                throws IOException {

            super.writeString(text, positions);

            if (text == null || text.isBlank() || positions.isEmpty()) {
                return;
            }

            hasText = true;

            float x = positions.get(0).getXDirAdj();
            float y = positions.get(0).getYDirAdj();

            addEvent(new PDFEvent(x, y, text, null));
        }

        private void addEvent(PDFEvent event) {
            events.add(event);
            eventPageNumbers.add(pageNumber);
        }

        @Override
        protected void processOperator(
                Operator operator, List<COSBase> operands)
                throws IOException {

            if ("Do".equals(operator.getName())
                    && !operands.isEmpty()
                    && operands.get(0) instanceof COSName name) {

                PDResources resources = getResources();

                if (resources != null) {
                    PDXObject xObject = resources.getXObject(name);

                    if (xObject instanceof PDImageXObject imageObject) {
                        extractImage(imageObject);
                    }
                }
            }

            // Vẫn xử lý operator bình thường, bao gồm cả Form XObject.
            super.processOperator(operator, operands);
        }

        private void extractImage(PDImageXObject imageObject)
                throws IOException {

            BufferedImage image = imageObject.getImage();

            if (image == null) {
                return;
            }

            Matrix matrix = getGraphicsState()
                    .getCurrentTransformationMatrix();

            java.awt.geom.Point2D.Float p1 =
                    matrix.transformPoint(0, 0);
            java.awt.geom.Point2D.Float p2 =
                    matrix.transformPoint(1, 0);
            java.awt.geom.Point2D.Float p3 =
                    matrix.transformPoint(0, 1);
            java.awt.geom.Point2D.Float p4 =
                    matrix.transformPoint(1, 1);

            float x = Math.min(
                    Math.min(p1.x, p2.x),
                    Math.min(p3.x, p4.x)
            );

            float maxY = Math.max(
                    Math.max(p1.y, p2.y),
                    Math.max(p3.y, p4.y)
            );

            float y = pageHeight - maxY;

            ByteArrayOutputStream output = new ByteArrayOutputStream();

            if (!ImageIO.write(image, "png", output)) {
                throw new IOException("Không thể chuyển đổi ảnh PDF.");
            }

            String fileName = "pdf-image-" + pageNumber
                    + "-" + (events.size() + 1) + ".png";

            ExtractedDocument.ImageData imageData =
                    new ExtractedDocument.ImageData(
                            fileName,
                            "image/png",
                            output.toByteArray()
                    );

            addEvent(new PDFEvent(x, y, null, imageData));
        }
    }

    // ==================== DOCX ====================

    private static void extractDocx(
            InputStream input, ExtractedDocument result) throws IOException {

        try (XWPFDocument document = new XWPFDocument(input)) {

            for (IBodyElement element : document.getBodyElements()) {

                if (element instanceof XWPFParagraph paragraph) {
                    extractParagraph(paragraph, result);

                } else if (element instanceof XWPFTable table) {

                    for (XWPFTableRow row : table.getRows()) {
                        for (XWPFTableCell cell : row.getTableCells()) {
                            for (XWPFParagraph paragraph : cell.getParagraphs()) {
                                extractParagraph(paragraph, result);
                            }
                        }
                    }
                }
            }
        }

        if (result.getAllText().isBlank()) {
            throw new IOException("Không tìm thấy văn bản trong DOCX.");
        }
    }

    private static void extractParagraph(
            XWPFParagraph paragraph, ExtractedDocument result) {

        for (XWPFRun run : paragraph.getRuns()) {

            String text = run.text();

            if (text != null && !text.isEmpty()) {
                result.addText(text);
            }

            for (XWPFPicture picture : run.getEmbeddedPictures()) {
                try {
                    XWPFPictureData pictureData = picture.getPictureData();

                    result.addImage(new ExtractedDocument.ImageData(
                            pictureData.getFileName(),
                            pictureData.getPackagePart().getContentType(),
                            pictureData.getData()
                    ));

                } catch (Exception e) {
                    throw new IllegalArgumentException(
                            "Không thể đọc một hình ảnh trong DOCX.", e
                    );
                }
            }
        }

        result.addText(System.lineSeparator());
    }
}
