package com.tinydays.backend.storage;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.*;
import java.util.*;

@Component
public class PngSpriteValidator {
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    public Map<String, Object> validate(MultipartFile file, int frameWidth, int frameHeight, int frameCount) {
        return validate(file,frameWidth,frameHeight,frameCount,false);
    }
    public Map<String,Object> validateStill(MultipartFile file) {
        return validate(file,0,0,1,true);
    }
    private Map<String,Object> validate(MultipartFile file,int frameWidth,int frameHeight,int frameCount,boolean still) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) throw new IllegalArgumentException("8MB 이하 PNG 파일을 선택해주세요.");
        try (var input = new MemoryCacheImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("PNG 이미지 파일만 등록할 수 있습니다.");
            var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase("png")) throw new IllegalArgumentException("PNG 이미지 파일만 등록할 수 있습니다.");
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 4096 || height > 4096) throw new IllegalArgumentException("이미지 가로·세로는 최대 4096px입니다.");
                if(still) { frameWidth=width; frameHeight=height; frameCount=1; }
                int maxFrame=still?4096:2048;
                if (frameWidth < 1 || frameHeight < 1 || frameWidth > maxFrame || frameHeight > maxFrame
                        || frameCount < 1 || frameCount > 256 || width % frameWidth != 0 || height % frameHeight != 0
                        || frameCount > (width / frameWidth) * (height / frameHeight)) {
                    throw new IllegalArgumentException("이미지 크기와 프레임 크기·개수를 확인해주세요. 프레임은 왼쪽 위부터 가로 순서로 읽습니다.");
                }
                var image = reader.read(0);
                var output = new ByteArrayOutputStream();
                ImageIO.write(image, "png", output); // Re-encode to remove unneeded metadata and trailing data.
                byte[] bytes = output.toByteArray();
                if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("변환된 PNG 파일은 8MB 이하여야 합니다.");
                return Map.of("width", width, "height", height, "bytes", bytes);
            } finally { reader.dispose(); }
        } catch (IOException exception) { throw new IllegalArgumentException("PNG 파일을 읽지 못했습니다. 정상적인 파일인지 확인해주세요."); }
    }
}
