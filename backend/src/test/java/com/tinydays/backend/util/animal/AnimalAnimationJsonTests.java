package com.tinydays.backend.util.animal;



import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.*;

class AnimalAnimationJsonTests {
    private final AnimalAnimationJson validator=new AnimalAnimationJson();
    private MockMultipartFile json(String text) { return new MockMultipartFile("json","rabbit.json","application/json",text.getBytes(StandardCharsets.UTF_8)); }
    private MockMultipartFile png() { return new MockMultipartFile("file","rabbit.png","image/png",new byte[]{1}); }
    private String template() throws Exception {
        try(var input=getClass().getResourceAsStream("/static/admin/templates/animal-spritesheet.json")) {
            return new String(input.readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    @Test void downloadableTemplateDefinesEightStandingDirectionsAndFourAnimations() throws Exception {
        var layout=validator.parse(json(template()),png());
        assertThat(layout.width()).isEqualTo(48); assertThat(layout.height()).isEqualTo(48);
        assertThat(layout.clips()).hasSize(5);
        assertThatCode(()->layout.validateImage(384,240)).doesNotThrowAnyException();
    }
    @Test void malformedFieldsAndIncompleteAnimationsAreRejected() throws Exception {
        String valid=template();
        for(String invalid:List.of(
            valid.replace("\"version\": 1","\"version\": 2"),
            valid.replace("\"frameWidth\": 48","\"frameWidth\": 0"),
            valid.replace("\"frameWidth\": 48","\"frameWidth\": 48.5"),
            valid.replace("\"fps\": 8","\"fps\": 31"),
            valid.replace("\"frameCount\": 6","\"frameCount\": 0"),
            valid.replace("\"row\": 1","\"row\": -1"),
            valid.replace("\"SOUTH\"","\"NORTH\""),
            valid.replace("\"WALK_LEFT\"","\"WALK_LEFFT\""),
            valid.replace("\"loop\": false","\"loop\": true"),
            valid.replace("\"fps\": 8","\"fps\": \"8\""),
            valid.replace("\"version\": 1","\"version\": 1, \"version\": 1"),
            valid+" {}", "[]", "{broken")) {
            assertThatThrownBy(()->validator.parse(json(invalid),png())).isInstanceOf(IllegalArgumentException.class);
        }
    }
    @Test void imageFilenameSizeAndRequiredJsonAreChecked() throws Exception {
        assertThatThrownBy(()->validator.parse(null,png())).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JSON");
        assertThatThrownBy(()->validator.parse(new MockMultipartFile("json",new byte[65537]),png())).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("64KB");
        assertThatThrownBy(()->validator.parse(json(template().replace("rabbit.png","different.png")),png())).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("파일명");
        assertThatThrownBy(()->validator.parse(json(template().replace("rabbit.png","../rabbit.png")),png())).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void animationAndStandingFramesMustFitInsideEachRow() throws Exception {
        var layout=validator.parse(json(template()),png());
        assertThatThrownBy(()->layout.validateImage(384,192)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("벗어납니다");
        var longRow=validator.parse(json(template().replace("\"startColumn\": 0","\"startColumn\": 1")),png());
        assertThatThrownBy(()->longRow.validateImage(384,240)).isInstanceOf(IllegalArgumentException.class);
    }
}
