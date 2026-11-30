package com.tinydays.backend.farm;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ItemInventoryMigrationTests {
    @Test void migratesCatalogOwnershipAndEquipmentAndEnforcesItemTypesAndQuantities() throws Exception {
        String url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("7").load().migrate();
        try(var connection=DriverManager.getConnection(url,"sa",""); var sql=connection.createStatement()) {
            String farm=UUID.randomUUID().toString(), floor=UUID.randomUUID().toString(), grass=UUID.randomUUID().toString();
            sql.executeUpdate("INSERT INTO mb_member(member_id,email,nickname,reg_dtm,mod_dtm) VALUES ('"+farm+"','migration@example.com','owner',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.executeUpdate("INSERT INTO gm_farm(farm_id,member_id,name,reg_dtm) VALUES ('"+farm+"','"+farm+"','farm',CURRENT_TIMESTAMP)");
            sql.executeUpdate("INSERT INTO gm_world_asset(world_asset_id,asset_type,code,name,reg_dtm,mod_dtm,default_tile) VALUES ('"+floor+"','MAP_TILE','green01','floor',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,TRUE),('"+grass+"','STRUCTURE','test01','grass',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,NULL)");
            sql.executeUpdate("INSERT INTO gm_farm_tile(farm_tile_id,farm_id,world_asset_id,reg_dtm) VALUES ('"+UUID.randomUUID()+"','"+farm+"','"+floor+"',CURRENT_TIMESTAMP)");
            sql.executeUpdate("UPDATE gm_farm SET equipped_map_asset_id='"+floor+"'");
            Flyway.configure().dataSource(url,"sa","").load().migrate();
            try(var result=sql.executeQuery("SELECT i.quantity,a.default_tile,f.equipped_map_asset_id FROM gm_inventory i JOIN gm_item a ON a.item_id=i.item_id JOIN gm_floor_object d ON d.item_id=a.item_id JOIN gm_farm f ON f.farm_id=i.farm_id")) {
                assertThat(result.next()).isTrue(); assertThat(result.getLong(1)).isEqualTo(1);
                assertThat(result.getBoolean(2)).isTrue(); assertThat(result.getString(3)).isEqualTo(floor);
            }
            try(var result=sql.executeQuery("SELECT item_id FROM gm_decoration_object")) {
                assertThat(result.next()).isTrue(); assertThat(result.getString(1)).isEqualTo(grass);
            }
            String grant="INSERT INTO gm_inventory(inventory_id,farm_id,item_id,asset_type,quantity,reg_dtm) VALUES ('"+UUID.randomUUID()+"','"+farm+"','"+grass+"','STRUCTURE',5,CURRENT_TIMESTAMP)";
            assertThat(sql.executeUpdate(grant)).isEqualTo(1);
            assertThatThrownBy(()->sql.executeUpdate("UPDATE gm_inventory SET quantity=2 WHERE item_id='"+floor+"'" )).isInstanceOf(SQLException.class);
            assertThatThrownBy(()->sql.executeUpdate("UPDATE gm_inventory SET quantity=-1 WHERE item_id='"+grass+"'" )).isInstanceOf(SQLException.class);
            assertThatThrownBy(()->sql.executeUpdate("UPDATE gm_inventory SET asset_type='FOOD' WHERE item_id='"+grass+"'" )).isInstanceOf(SQLException.class);
            assertThatThrownBy(()->sql.executeUpdate("INSERT INTO gm_food_item(item_id) VALUES ('"+grass+"')")).isInstanceOf(SQLException.class);
            assertThatThrownBy(()->sql.executeUpdate(grant)).isInstanceOf(SQLException.class);
        }
    }
}
