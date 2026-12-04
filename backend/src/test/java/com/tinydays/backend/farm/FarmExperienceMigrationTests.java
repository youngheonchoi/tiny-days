package com.tinydays.backend.farm;

import com.tinydays.backend.entity.farm.FarmGrade;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FarmExperienceMigrationTests {
    @Test void rebalancingPreservesExperienceAndCurrencyAndMatchesEveryGradeBoundary() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("31").load().migrate();
        var experiences=new java.util.ArrayList<Long>();
        for(var grade:FarmGrade.values()) {
            experiences.add(grade.getRequiredExperience());
            if(grade.getRequiredExperience()>0) experiences.add(grade.getRequiredExperience()-1);
        }
        try(var connection=DriverManager.getConnection(url,"sa",""); var sql=connection.createStatement()) {
            for(int i=0;i<experiences.size();i++) {
                UUID member=UUID.randomUUID(),farm=UUID.randomUUID();
                sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('"+member+"','balance"+i+"@example.com','등급',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
                sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,grade,points,total_earned_points,experience_points,reg_dtm) values('"+farm+"','"+member+"','등급"+i+"','PARADISE',100,1000000,"+experiences.get(i)+",CURRENT_TIMESTAMP)");
            }
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rows=sql.executeQuery("select experience_points,grade,points,total_earned_points,version from gm_farm")) {
                int count=0;
                while(rows.next()) {
                    long experience=rows.getLong("experience_points");
                    assertThat(experiences).contains(experience);
                    assertThat(rows.getString("grade")).isEqualTo(FarmGrade.forExperience(experience).name());
                    assertThat(rows.getLong("points")).isEqualTo(100);
                    assertThat(rows.getLong("total_earned_points")).isEqualTo(1000000);
                    assertThat(rows.getLong("version")).isEqualTo(1);
                    count++;
                }
                assertThat(count).isEqualTo(experiences.size());
            }
        }
    }

    @Test void experienceStartsAtZeroWithoutConvertingPointsAndResetsGrade() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("29").load().migrate();
        try(var connection=DriverManager.getConnection(url,"sa",""); var sql=connection.createStatement()) {
            sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('11111111-1111-4111-8111-111111111111','experience@example.com','경험치',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,grade,points,total_earned_points,reg_dtm) values('22222222-2222-4222-8222-222222222222','11111111-1111-4111-8111-111111111111','기존농장','PARADISE',100,1000000,CURRENT_TIMESTAMP)");
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rows=sql.executeQuery("select experience_points,grade,points,total_earned_points from gm_farm")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getLong("experience_points")).isZero();
                assertThat(rows.getString("grade")).isEqualTo("SEED");
                assertThat(rows.getLong("points")).isEqualTo(100);
                assertThat(rows.getLong("total_earned_points")).isEqualTo(1000000);
            }
            assertThatThrownBy(()->sql.executeUpdate("update gm_farm set experience_points=-1")).isInstanceOf(SQLException.class);
            assertThatThrownBy(()->sql.executeUpdate("update gm_farm set experience_points=null")).isInstanceOf(SQLException.class);
        }
    }
}
