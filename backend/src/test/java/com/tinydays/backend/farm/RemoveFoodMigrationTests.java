package com.tinydays.backend.farm;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class RemoveFoodMigrationTests {
    @Test void removesLegacyFoodTablesStockAndPurchasesWhilePreservingOtherItems() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("20").load().migrate();
        String farm=UUID.randomUUID().toString(), food=UUID.randomUUID().toString(), toy=UUID.randomUUID().toString();
        try(var c=DriverManager.getConnection(url,"sa","");var sql=c.createStatement()) {
            sql.executeUpdate("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values('"+farm+"','migration@example.com','owner',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_farm(farm_id,member_id,name,reg_dtm) values('"+farm+"','"+farm+"','farm',CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_item(item_id,asset_type,code,name,reg_dtm,mod_dtm) values('"+food+"','FOOD','food01','food',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),('"+toy+"','TOY','toy01','toy',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("insert into gm_food_item(item_id) values('"+food+"')");
            sql.executeUpdate("insert into gm_toy_item(item_id) values('"+toy+"')");
            for(String id:new String[]{food,toy}) {
                String type=id.equals(food)?"FOOD":"TOY";
                sql.executeUpdate("insert into gm_inventory(inventory_id,farm_id,item_id,asset_type,quantity,reg_dtm) values('"+UUID.randomUUID()+"','"+farm+"','"+id+"','"+type+"',3,CURRENT_TIMESTAMP)");
                sql.executeUpdate("insert into gm_item_purchase(purchase_id,farm_id,item_id) values('"+UUID.randomUUID()+"','"+farm+"','"+id+"')");
            }
            sql.executeUpdate("insert into gm_food_drop(food_drop_id,farm_id,item_id,position_x,start_y,status,reg_dtm,expires_dtm) values('"+UUID.randomUUID()+"','"+farm+"','"+food+"',0.5,0.2,'ACTIVE',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            for(String table:new String[]{"gm_item","gm_inventory","gm_item_purchase"}) {
                try(var rs=sql.executeQuery("select item_id from "+table)) {
                    assertThat(rs.next()).isTrue(); assertThat(rs.getString(1)).isEqualTo(toy); assertThat(rs.next()).isFalse();
                }
            }
            for(String table:new String[]{"gm_food_drop","gm_food_item"}) {
                assertThatThrownBy(()->sql.executeQuery("select * from "+table)).isInstanceOf(SQLException.class);
            }
            assertThatThrownBy(()->sql.executeUpdate("update gm_item set asset_type='FOOD' where item_id='"+toy+"'")).isInstanceOf(SQLException.class);
        }
    }
}
