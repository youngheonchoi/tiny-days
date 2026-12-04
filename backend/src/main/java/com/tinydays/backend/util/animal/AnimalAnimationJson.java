package com.tinydays.backend.util.animal;

import java.io.IOException;
import java.util.*;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AnimalAnimationJson {
    private final JsonMapper mapper = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private static final List<String> DIRECTIONS = List.of("SOUTH", "SOUTH_EAST", "EAST", "NORTH_EAST", "NORTH", "NORTH_WEST", "WEST", "SOUTH_WEST");
    private static final List<String> ACTIONS = List.of("EAT_LEFT", "EAT_RIGHT", "WALK_LEFT", "WALK_RIGHT");

    public record Clip(int row, int startColumn, int frameCount) {
    }

    public record Layout(String json, int width, int height, List<Clip> clips) {
        public void validateImage(int imageWidth, int imageHeight) {
            int columns = imageWidth / width, rows = imageHeight / height;
            for (var clip : clips)
                if (clip.row() >= rows || clip.startColumn() + clip.frameCount() > columns)
                    throw new IllegalArgumentException("JSON의 줄·시작 칸·프레임 수가 PNG 크기를 벗어납니다. 줄과 칸 번호는 0부터 시작합니다.");
        }
    }

    public Layout parse(MultipartFile file, MultipartFile png) {
        if (file == null || file.isEmpty() || file.getSize() > 65536) throw invalid("64KB 이하 JSON 파일을 선택해주세요.");
        JsonNode root;
        try {
            root = mapper.readTree(file.getBytes());
        } catch (IOException | RuntimeException exception) {
            throw invalid("JSON 문법을 확인해주세요. 같은 항목 이름을 중복해서 사용할 수 없습니다.");
        }
        shape(root, "version", "image", "frameWidth", "frameHeight", "standing", "animations");
        number(root, "version", 1, 1);
        var name = root.get("image");
        if (!name.isString() || name.asText().isBlank() || name.asText().contains("/") || name.asText().contains("\\")
                || png == null || !name.asText().equals(png.getOriginalFilename()))
            throw invalid("JSON의 image 값은 함께 업로드하는 PNG 파일명과 같아야 합니다.");
        int width = number(root, "frameWidth", 1, 2048), height = number(root, "frameHeight", 1, 2048);
        var standing = root.get("standing");
        shape(standing, "row", "startColumn", "directions");
        var directions = standing.get("directions");
        if (!directions.isArray() || directions.size() != 8) throw invalid("standing.directions에 정자세 8방향을 모두 입력해주세요.");
        for (int index = 0; index < 8; index++)
            if (!directions.get(index).isString() || !DIRECTIONS.get(index).equals(directions.get(index).asText()))
                throw invalid("정자세 방향 순서는 SOUTH, SOUTH_EAST, EAST, NORTH_EAST, NORTH, NORTH_WEST, WEST, SOUTH_WEST입니다.");
        var clips = new ArrayList<Clip>();
        clips.add(new Clip(number(standing, "row", 0, 4095), number(standing, "startColumn", 0, 4095), 8));
        var animations = root.get("animations");
        shape(animations, ACTIONS.toArray(String[]::new));
        for (String action : ACTIONS) {
            var clip = animations.get(action);
            shape(clip, "row", "startColumn", "frameCount", "fps", "loop");
            int count = number(clip, "frameCount", 1, 256);
            number(clip, "fps", 1, 30);
            var loop = clip.get("loop");
            if (!loop.isBoolean() || loop.asBoolean() != action.startsWith("WALK"))
                throw invalid(action + "의 loop는 걷기 true, 먹기 false로 입력해주세요.");
            clips.add(new Clip(number(clip, "row", 0, 4095), number(clip, "startColumn", 0, 4095), count));
        }
        return new Layout(mapper.writeValueAsString(root), width, height, List.copyOf(clips));
    }

    private int number(JsonNode parent, String key, int min, int max) {
        var value = parent.get(key);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < min || value.asInt() > max)
            throw invalid(key + " 값은 " + min + "~" + max + " 사이의 정수여야 합니다.");
        return value.asInt();
    }

    private void shape(JsonNode node, String... keys) {
        if (node == null || !node.isObject() || node.size() != keys.length || Arrays.stream(keys).anyMatch(key -> !node.has(key)))
            throw invalid("JSON 항목을 다운로드 양식과 동일하게 입력해주세요: " + String.join(", ", keys));
    }

    private IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException(message);
    }
}
