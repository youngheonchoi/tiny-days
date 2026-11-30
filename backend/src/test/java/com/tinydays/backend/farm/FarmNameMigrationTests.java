package com.tinydays.backend.farm;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FarmNameMigrationTests {
    @Test
    void preservesExistingDuplicatesAndReservesTheirName() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("6").load().migrate();
        try(var connection=DriverManager.getConnection(url,"sa","");var statement=connection.createStatement()) {
            for(int index=1;index<=2;index++) {
                String id="00000000-0000-4000-8000-00000000000"+index;
                statement.executeUpdate("INSERT INTO mb_member(member_id,email,nickname,reg_dtm,mod_dtm) VALUES ('"+id+"','user"+index+"@example.com','농장주',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
                statement.executeUpdate("INSERT INTO gm_farm(farm_id,member_id,name,reg_dtm) VALUES ('"+id+"','"+id+"','기존중복',CURRENT_TIMESTAMP)");
            }
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var result=statement.executeQuery("SELECT COUNT(*),COUNT(name_key) FROM gm_farm WHERE name='기존중복'")) {
                result.next(); assertThat(result.getInt(1)).isEqualTo(2); assertThat(result.getInt(2)).isEqualTo(1);
            }
            assertThatThrownBy(()->statement.executeUpdate("UPDATE gm_farm SET name_key='기존중복' WHERE name_key IS NULL"))
                .isInstanceOf(SQLException.class);
        }
    }
}
