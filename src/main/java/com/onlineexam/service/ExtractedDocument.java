package com.onlineexam.service;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ExtractedDocument {

    public enum BlockType {
        TEXT, IMAGE
    }

    public static class Block {
        private final BlockType type;
        private final String text;
        private final ImageData image;

        private Block(BlockType type, String text, ImageData image) {
            this.type = type;
            this.text = text;
            this.image = image;
        }

        public static Block text(String text) {
            return new Block(BlockType.TEXT, text, null);
        }

        public static Block image(ImageData image) {
            return new Block(BlockType.IMAGE, null, image);
        }

        public BlockType getType() {
            return type;
        }

        public String getText() {
            return text;
        }

        public ImageData getImage() {
            return image;
        }
    }

    public static class ImageData implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String fileName;
        private final String contentType;
        private final byte[] data;

        public ImageData(String fileName, String contentType, byte[] data) {
            this.fileName = fileName;
            this.contentType = contentType;
            this.data = data.clone();
        }

        public String getFileName() {
            return fileName;
        }

        public String getContentType() {
            return contentType;
        }

        public byte[] getData() {
            return data.clone();
        }
    }

    private final List<Block> blocks = new ArrayList<>();

    public void addText(String text) {
        if (text != null && !text.isEmpty()) {
            blocks.add(Block.text(text));
        }
    }

    public void addImage(ImageData image) {
        if (image != null && image.getData().length > 0) {
            blocks.add(Block.image(image));
        }
    }

    public List<Block> getBlocks() {
        return blocks;
    }

    public String getAllText() {
        StringBuilder result = new StringBuilder();

        for (Block block : blocks) {
            if (block.getType() == BlockType.TEXT) {
                result.append(block.getText()).append(System.lineSeparator());
            }
        }

        return result.toString();
    }
}