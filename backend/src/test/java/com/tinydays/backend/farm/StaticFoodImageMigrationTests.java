package com.tinydays.backend.farm;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class StaticFoodImageMigrationTests {
    @Test void legacyFoodImagesKeepTheirFileAndUseTheEntireImageWithoutAnimation() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("13").load().migrate();
        String id=UUID.randomUUID().toString();
        try(var c=DriverManager.getConnection(url,"sa","");var sql=c.createStatement()) {
            sql.executeUpdate("insert into gm_item(item_id,asset_type,code,name,object_key,image_width,image_height,frame_width,frame_height,frame_count,fps,byte_size,version,reg_dtm,mod_dtm) values('"+id+"','FOOD','food01','food','world/food/preserved.png',64,16,16,16,4,6,100,7,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_food_item(item_id) values('"+id+"')");
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rs=sql.executeQuery("select * from gm_item where item_id='"+id+"'")) {
                assertThat(rs.next()).isTrue(); assertThat(rs.getString("object_key")).isEqualTo("world/food/preserved.png");
                assertThat(rs.getInt("frame_width")).isEqualTo(64); assertThat(rs.getInt("frame_height")).isEqualTo(16);
                assertThat(rs.getInt("frame_count")).isEqualTo(1); assertThat(rs.getInt("fps")).isEqualTo(1); assertThat(rs.getLong("version")).isEqualTo(8);
            }
        }
    }
}
