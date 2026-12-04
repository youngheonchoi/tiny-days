package com.tinydays.backend.farm;

import com.tinydays.backend.entity.farm.FarmGrade;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FarmGradeMigrationTests {
    @Test
    void existingFarmsReceiveSeedGradeAndInvalidGradesAreRejected() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").target("2").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("""
                INSERT INTO mb_member (member_id, email, nickname, reg_dtm, mod_dtm)
                VALUES ('11111111-1111-4111-8111-111111111111', 'grade@example.com', '농장주', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
            statement.executeUpdate("""
                INSERT INTO gm_farm (farm_id, member_id, name, reg_dtm)
                VALUES ('22222222-2222-4222-8222-222222222222', '11111111-1111-4111-8111-111111111111', '기존농장', CURRENT_TIMESTAMP)
                """);
            statement.executeUpdate("""
                INSERT INTO gm_world_asset (world_asset_id, asset_type, code, name, object_key,
                  image_width, image_height, frame_width, frame_height, frame_count, fps, byte_size, reg_dtm, mod_dtm)
                VALUES ('33333333-3333-4333-8333-333333333333', 'MAP_TILE', 'green01', '초록선',
                  'world/map_tile/33333333-3333-4333-8333-333333333333/44444444-4444-4444-8444-444444444444.png',
                  64,1,64,1,1,1,72,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """);
            Flyway.configure().dataSource(url, "sa", "").load().migrate();
            try(var result=statement.executeQuery("SELECT equipped_map_asset_id FROM gm_farm")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString(1)).isEqualTo("33333333-3333-4333-8333-333333333333");
            }
            try(var result=statement.executeQuery("SELECT COUNT(*) FROM gm_inventory")) {
                result.next(); assertThat(result.getInt(1)).isEqualTo(1);
            }
            try (var result = statement.executeQuery("SELECT name, grade, points, total_earned_points FROM gm_farm")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString("name")).isEqualTo("기존농장");
                assertThat(result.getString("grade")).isEqualTo("SEED");
                assertThat(result.getLong("points")).isZero();
                assertThat(result.getLong("total_earned_points")).isZero();
            }
            for (var grade : FarmGrade.values()) {
                statement.executeUpdate("UPDATE gm_farm SET grade = '" + grade.name() + "'");
            }
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE gm_farm SET grade = 'UNKNOWN'"))
                .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE gm_farm SET grade = NULL"))
                .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE gm_farm SET points = -1"))
                .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE gm_farm SET points = 1"))
                .isInstanceOf(SQLException.class);
            statement.executeUpdate("UPDATE gm_item SET default_tile=TRUE WHERE code='green01'");
            statement.executeUpdate("""
                INSERT INTO gm_item (item_id, asset_type, code, name, reg_dtm, mod_dtm)
                VALUES ('55555555-5555-4555-8555-555555555555','MAP_TILE','another','다른 타일',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE gm_item SET default_tile=TRUE WHERE code='another'"))
                .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void gradesFollowTheSpecifiedOrder() {
        assertThat(Arrays.stream(FarmGrade.values()).map(FarmGrade::getDisplayName).toList())
            .containsExactly("씨앗", "새싹", "풀잎", "꽃", "나무", "숲", "들판", "무지개", "별빛", "달빛", "햇빛", "낙원");
    }
}
