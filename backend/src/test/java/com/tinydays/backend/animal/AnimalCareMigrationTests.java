package com.tinydays.backend.animal;

import java.sql.DriverManager;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class AnimalCareMigrationTests {
    @Test void dailyChecksStartAtMigrationWithoutResettingExistingStats() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("32").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var sql=c.createStatement()) {
            String member=UUID.randomUUID().toString(),animal=UUID.randomUUID().toString(),owned=UUID.randomUUID().toString();
            sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('"+member+"','daily@example.com','owner',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,reg_dtm) values('"+member+"','"+member+"','daily',CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_animal(animal_id,code,name,reg_dtm,mod_dtm) values('"+animal+"','daily','daily',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm_animal(farm_animal_id,farm_id,animal_id,fullness,health,intimacy,reg_dtm) values('"+owned+"','"+member+"','"+animal+"',0,40,70,CURRENT_TIMESTAMP)");
            var before=Instant.now().minusSeconds(1);
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rs=sql.executeQuery("select fullness,health,intimacy,daily_state_check_dtm from gm_farm_animal")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt("fullness")).isZero();
                assertThat(rs.getInt("health")).isEqualTo(40);
                assertThat(rs.getInt("intimacy")).isEqualTo(70);
                assertThat(rs.getTimestamp("daily_state_check_dtm").toInstant()).isAfterOrEqualTo(before);
            }
            assertThatThrownBy(()->sql.executeUpdate("update gm_farm_animal set daily_state_check_dtm=null")).isInstanceOf(java.sql.SQLException.class);
        }
    }
    @Test void collectionBackfillsCurrentAndPreviouslyEvolvedAnimals() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("15").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var sql=c.createStatement()) {
            String farm=UUID.randomUUID().toString(),root=UUID.randomUUID().toString(),child=UUID.randomUUID().toString(),owned=UUID.randomUUID().toString();
            sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('"+farm+"','collection@example.com','owner',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,reg_dtm) values('"+farm+"','"+farm+"','collection',CURRENT_TIMESTAMP)");
            for(String id:new String[]{root,child}) sql.executeUpdate("insert into gm_animal(animal_id,code,name,reg_dtm,mod_dtm) values('"+id+"','"+id+"','animal',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm_animal(farm_animal_id,farm_id,animal_id,reg_dtm) values('"+owned+"','"+farm+"','"+child+"',CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_animal_evolution(evolution_id,farm_animal_id,from_animal_id,to_animal_id) values('"+UUID.randomUUID()+"','"+owned+"','"+root+"','"+child+"')");
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rs=sql.executeQuery("select count(*) from gm_shelter_adoption where farm_id='"+farm+"'")) {
                assertThat(rs.next()).isTrue(); assertThat(rs.getInt(1)).isEqualTo(1);
            }
            try(var rs=sql.executeQuery("select count(*) from gm_animal_collection where farm_id='"+farm+"'")) {
                assertThat(rs.next()).isTrue(); assertThat(rs.getInt(1)).isEqualTo(2);
            }
        }
    }
    @Test void upgradingKeepsOwnershipAndStartsExistingAnimalsAtFreshState() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("11").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var sql=c.createStatement()) {
            String member=UUID.randomUUID().toString(),animal=UUID.randomUUID().toString(),owned=UUID.randomUUID().toString();
            sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('"+member+"','upgrade@example.com','owner',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,points,total_earned_points,reg_dtm) values('"+member+"','"+member+"','upgrade',150,200,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_animal(animal_id,code,name,reg_dtm,mod_dtm) values('"+animal+"','rabbit','rabbit',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm_animal(farm_animal_id,farm_id,animal_id,growth_stage,reg_dtm) values('"+owned+"','"+member+"','"+animal+"',2,TIMESTAMP WITH TIME ZONE '2020-01-01 00:00:00+00')");
            var before=Instant.now().minusSeconds(1);
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rs=sql.executeQuery("select a.*,f.points,f.total_earned_points from gm_farm_animal a join gm_farm f on a.farm_id=f.farm_id")) {
                assertThat(rs.next()).isTrue(); assertThat(rs.getString("farm_animal_id")).isEqualTo(owned);
                assertThat(rs.getInt("growth_stage")).isEqualTo(2); assertThat(rs.getInt("fullness")).isEqualTo(100);
                assertThat(rs.getInt("health")).isEqualTo(100); assertThat(rs.getInt("intimacy")).isZero();
                assertThat(rs.getTimestamp("state_check_dtm").toInstant()).isAfterOrEqualTo(before);
                assertThat(rs.getObject("last_pet_dtm")).isNull(); assertThat(rs.getLong("points")).isEqualTo(150); assertThat(rs.getLong("total_earned_points")).isEqualTo(200);
            }
        }
    }
}
