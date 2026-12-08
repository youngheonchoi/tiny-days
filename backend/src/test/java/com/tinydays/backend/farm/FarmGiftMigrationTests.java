package com.tinydays.backend.farm;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FarmGiftMigrationTests {
    @Test void upgradeKeepsPendingGiftAndProgressWithFiveMinuteGraceAndRaisesLimit() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("34").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var sql=c.createStatement()) {
            var member=UUID.randomUUID(); var gift=UUID.randomUUID();
            sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('"+member+"','gift-upgrade@example.com','owner',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,reg_dtm) values('"+member+"','"+member+"','gift',CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm_gift(farm_id,cycle_date,collected_count,active_seconds,last_visit_dtm,pending_gift_id,gift_position) values('"+member+"',CURRENT_DATE,3,1200,CURRENT_TIMESTAMP,'"+gift+"',0.5)");
            var before=Instant.now();
            Flyway.configure().dataSource(url,"sa","").target("35").load().migrate();
            try(var rows=sql.executeQuery("select * from gm_farm_gift")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getObject("pending_gift_id",UUID.class)).isEqualTo(gift);
                assertThat(rows.getInt("collected_count")).isEqualTo(3);
                assertThat(rows.getInt("active_seconds")).isEqualTo(1200);
                assertThat(rows.getTimestamp("pending_expires_dtm").toInstant()).isAfterOrEqualTo(before.plusSeconds(299)).isBeforeOrEqualTo(Instant.now().plusSeconds(300));
            }
            sql.executeUpdate("update gm_farm_gift set collected_count=5");
            assertThatThrownBy(()->sql.executeUpdate("update gm_farm_gift set collected_count=6")).isInstanceOf(SQLException.class);
            assertThatThrownBy(()->sql.executeUpdate("update gm_farm_gift set pending_expires_dtm=null")).isInstanceOf(SQLException.class);
            Flyway.configure().dataSource(url,"sa","").target("36").load().migrate();
            try(var rows=sql.executeQuery("select * from gm_farm_gift")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getInt("collected_count")).isEqualTo(5);
                assertThat(rows.getObject("farm_id",UUID.class)).isEqualTo(member);
                assertThatThrownBy(()->rows.findColumn("active_seconds")).isInstanceOf(SQLException.class);
                assertThatThrownBy(()->rows.findColumn("pending_expires_dtm")).isInstanceOf(SQLException.class);
            }
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var rows=sql.executeQuery("select count(*) from gm_farm_gift")) { rows.next(); assertThat(rows.getInt(1)).isZero(); }
            try(var rows=sql.executeQuery("select count(*) from gm_farm")) { rows.next(); assertThat(rows.getInt(1)).isEqualTo(1); }
            sql.executeUpdate("delete from gm_farm where farm_id='"+member+"'");
            try(var rows=sql.executeQuery("select count(*) from gm_farm_gift")) { rows.next(); assertThat(rows.getInt(1)).isZero(); }
        }
    }
}
