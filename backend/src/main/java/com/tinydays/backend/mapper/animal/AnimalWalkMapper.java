package com.tinydays.backend.mapper.animal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalWalkMapper {
    private final JdbcTemplate jdbc;
    public AnimalWalkMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Place(UUID id, String name, String description, boolean active, int dropChance, int fullnessCost, int intimacyGain, int durationMinutes, int experienceReward, long version, boolean hasThumbnail) {}
    public record Reward(UUID itemId, String name, String grade, int weight, boolean active) {}
    public record Walk(UUID id, UUID farmId, UUID ownedAnimalId, UUID placeId, String animalName,
                       String placeName, Instant startedAt, Instant returnsAt, boolean completed, UUID rewardItemId, String toyName, int experienceReward) {}

    public List<Place> places() {
        return jdbc.query("select * from gm_walk_place order by name,walk_place_id", (r,n) -> new Place(
                r.getObject("walk_place_id",UUID.class),r.getString("name"),r.getString("description"),r.getBoolean("active"),r.getInt("drop_chance"),r.getInt("fullness_cost"),r.getInt("intimacy_gain"),r.getInt("duration_minutes"),r.getInt("experience_reward"),r.getLong("version"),r.getString("thumbnail_key")!=null));
    }
    public Place place(UUID id) {
        return places().stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"산책 장소를 찾을 수 없어요."));
    }
    public String thumbnailKey(UUID id) {
        return jdbc.queryForObject("select thumbnail_key from gm_walk_place where walk_place_id=?",String.class,id);
    }
    public boolean thumbnail(UUID id, long version, String key) {
        return jdbc.update("update gm_walk_place set thumbnail_key=?,version=version+1,mod_dtm=CURRENT_TIMESTAMP where walk_place_id=? and version=?",key,id,version)==1;
    }
    public List<Reward> rewards(UUID place) {
        return jdbc.query("select r.item_id,i.name,t.grade,r.weight,i.active from gm_walk_reward r join gm_item i on i.item_id=r.item_id join gm_toy_item t on t.item_id=r.item_id where r.walk_place_id=? order by i.code,r.item_id",
                (r,n) -> new Reward(r.getObject("item_id",UUID.class),r.getString("name"),r.getString("grade"),r.getInt("weight"),r.getBoolean("active")),place);
    }
    public void create(UUID id, String name, String description, boolean active, int chance, int fullnessCost, int intimacyGain, int durationMinutes, int experienceReward) {
        jdbc.update("insert into gm_walk_place(walk_place_id,name,description,active,drop_chance,fullness_cost,intimacy_gain,duration_minutes,experience_reward) values(?,?,?,?,?,?,?,?,?)",id,name,description,active,chance,fullnessCost,intimacyGain,durationMinutes,experienceReward);
    }
    public boolean update(UUID id, long version, String name, String description, boolean active, int chance, int fullnessCost, int intimacyGain, int durationMinutes, int experienceReward) {
        return jdbc.update("update gm_walk_place set name=?,description=?,active=?,drop_chance=?,fullness_cost=?,intimacy_gain=?,duration_minutes=?,experience_reward=?,version=version+1,mod_dtm=CURRENT_TIMESTAMP where walk_place_id=? and version=?",name,description,active,chance,fullnessCost,intimacyGain,durationMinutes,experienceReward,id,version)==1;
    }
    public void replaceRewards(UUID id, Map<UUID,Integer> weights) {
        jdbc.update("delete from gm_walk_reward where walk_place_id=?",id);
        weights.forEach((toy,weight) -> jdbc.update("insert into gm_walk_reward(walk_place_id,item_id,weight) values(?,?,?)",id,toy,weight));
    }
    public void start(UUID id, UUID farm, UUID animal, UUID place, UUID toy, Instant now, Instant returnsAt, int experienceReward) {
        jdbc.update("insert into gm_animal_walk(walk_id,farm_id,farm_animal_id,walk_place_id,reward_item_id,reg_dtm,return_dtm,experience_reward) values(?,?,?,?,?,?,?,?)",id,farm,animal,place,toy,Timestamp.from(now),Timestamp.from(returnsAt),experienceReward);
    }
    private List<Walk> query(String condition, Object... args) {
        return jdbc.query("select w.*,coalesce(a.custom_name,c.name) animal_name,p.name place_name,i.name toy_name from gm_animal_walk w join gm_farm_animal a on a.farm_animal_id=w.farm_animal_id join gm_animal c on c.animal_id=a.animal_id join gm_walk_place p on p.walk_place_id=w.walk_place_id left join gm_item i on i.item_id=w.reward_item_id " + condition,
                (r,n) -> new Walk(r.getObject("walk_id",UUID.class),r.getObject("farm_id",UUID.class),r.getObject("farm_animal_id",UUID.class),r.getObject("walk_place_id",UUID.class),r.getString("animal_name"),r.getString("place_name"),r.getTimestamp("reg_dtm").toInstant(),r.getTimestamp("return_dtm").toInstant(),r.getTimestamp("completed_dtm")!=null,r.getObject("reward_item_id",UUID.class),r.getString("toy_name"),r.getInt("experience_reward")),args);
    }
    public Optional<Walk> request(UUID id) { return query("where w.walk_id=?",id).stream().findFirst(); }
    public List<Walk> due(UUID farm, Instant now) {
        return query("where w.farm_id=? and w.completed_dtm is null and w.return_dtm<=? order by w.return_dtm,w.walk_id",farm,Timestamp.from(now));
    }
    public List<Walk> recent(UUID farm) {
        return query("where w.farm_id=? and w.completed_dtm is not null order by w.return_dtm desc,w.walk_id limit 10",farm);
    }
    public int complete(UUID id, Instant now) {
        return jdbc.update("update gm_animal_walk set completed_dtm=? where walk_id=? and completed_dtm is null",Timestamp.from(now),id);
    }

    public int returnEarly(UUID farm, UUID animal, Instant now) {
        return jdbc.update("update gm_animal_walk set completed_dtm=?,reward_item_id=null,experience_reward=0 where farm_id=? and farm_animal_id=? and completed_dtm is null",
                Timestamp.from(now),farm,animal);
    }
}
