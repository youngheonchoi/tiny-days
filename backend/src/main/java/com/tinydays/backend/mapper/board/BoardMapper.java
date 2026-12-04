package com.tinydays.backend.mapper.board;

import com.tinydays.backend.dto.board.BoardDtos.Category;
import com.tinydays.backend.dto.board.BoardDtos.Post;
import com.tinydays.backend.dto.board.BoardDtos.Summary;

import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BoardMapper {
    private final JdbcTemplate jdbc;

    public BoardMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long count(boolean admin, Category category) {
        String where = admin ? "" : " where published=true";
        var args = new ArrayList<Object>();
        if (category != null) {
            where += (where.isEmpty() ? " where " : " and ") + "category=?";
            args.add(category.name());
        }
        return jdbc.queryForObject("select count(*) from gm_board_post" + where, Long.class, args.toArray());
    }

    public List<Summary> findPage(boolean admin, Category category, int size, int offset) {
        String where = admin ? "" : " where published=true";
        var args = new ArrayList<Object>();
        if (category != null) {
            where += (where.isEmpty() ? " where " : " and ") + "category=?";
            args.add(category.name());
        }
        args.add(size);
        args.add(offset);
        return jdbc.query("select post_id,category,title,published,reg_dtm from gm_board_post" + where + " order by reg_dtm desc,post_id desc limit ? offset ?", (r, n) -> new Summary(r.getObject("post_id", UUID.class), Category.valueOf(r.getString("category")), r.getString("title"), r.getBoolean("published"), r.getTimestamp("reg_dtm").toInstant()), args.toArray());
    }

    public List<Post> findPost(UUID id, boolean admin) {
        return jdbc.query("select * from gm_board_post where post_id=?" + (admin ? "" : " and published=true"), (r, n) -> new Post(r.getObject("post_id", UUID.class), Category.valueOf(r.getString("category")), r.getString("title"), r.getString("content"), r.getBoolean("published"), r.getLong("version"), r.getTimestamp("reg_dtm").toInstant(), r.getTimestamp("mod_dtm").toInstant(), r.getLong("views")), id);
    }

    public int incrementViews(UUID id) {
        return jdbc.update("update gm_board_post set views=views+1 where post_id=? and published=true", id);
    }

    public int insert(UUID id, String category, String title, String content, boolean published) {
        return jdbc.update("insert into gm_board_post(post_id,category,title,content,published) values(?,?,?,?,?)", id, category, title, content, published);
    }

    public int update(String category, String title, String content, boolean published, UUID id, long version) {
        return jdbc.update("update gm_board_post set category=?,title=?,content=?,published=?,version=version+1,mod_dtm=CURRENT_TIMESTAMP where post_id=? and version=?", category, title, content, published, id, version);
    }

    public int delete(UUID id, long version) {
        return jdbc.update("delete from gm_board_post where post_id=? and version=?", id, version);
    }
}
