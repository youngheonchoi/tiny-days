package com.tinydays.backend.board;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
@Transactional(readOnly=true)
public class BoardService {
    public enum Category {
        NOTICE("공지사항"),EVENT("이벤트"),UPDATE("업데이트"),GENERAL("일반");
        private final String label;
        Category(String label){this.label=label;}
        public String getLabel(){return label;}
    }
    public record Post(UUID id,Category category,String title,String content,boolean published,long version,Instant createdAt,Instant updatedAt,long views) {}
    public record Summary(UUID id,Category category,String title,boolean published,Instant createdAt) {}
    public record PostPage(List<Summary> items,int page,int totalPages,long totalElements) {}
    private final JdbcTemplate jdbc;
    public BoardService(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public PostPage list(boolean admin,int requestedPage) { return list(admin,requestedPage,null); }
    public PostPage list(boolean admin,int requestedPage,Category category) {
        String where=admin?"":" where published=true";
        var args=new ArrayList<Object>();
        if(category!=null){where+=(where.isEmpty()?" where ":" and ")+"category=?";args.add(category.name());}
        long count=jdbc.queryForObject("select count(*) from gm_board_post"+where,Long.class,args.toArray());
        int size=admin?20:7, total=(int)Math.max(1,(count+size-1)/size);
        int page=Math.clamp(requestedPage,0,total-1);
        args.add(size); args.add(page*size);
        var items=jdbc.query("select post_id,category,title,published,reg_dtm from gm_board_post"+where+" order by reg_dtm desc,post_id desc limit ? offset ?",(r,n)->new Summary(r.getObject("post_id",UUID.class),Category.valueOf(r.getString("category")),r.getString("title"),r.getBoolean("published"),r.getTimestamp("reg_dtm").toInstant()),args.toArray());
        return new PostPage(items,page,total,count);
    }
    public Post get(UUID id,boolean admin) {
        return jdbc.query("select * from gm_board_post where post_id=?"+(admin?"":" and published=true"),(r,n)->new Post(r.getObject("post_id",UUID.class),Category.valueOf(r.getString("category")),r.getString("title"),r.getString("content"),r.getBoolean("published"),r.getLong("version"),r.getTimestamp("reg_dtm").toInstant(),r.getTimestamp("mod_dtm").toInstant(),r.getLong("views")),id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"게시물을 찾을 수 없어요."));
    }
    @Transactional public Post view(UUID id) {
        if(jdbc.update("update gm_board_post set views=views+1 where post_id=? and published=true",id)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"게시물을 찾을 수 없어요.");
        return get(id,false);
    }
    private Category category(Map<String,String> form) {
        try{return Category.valueOf(form.getOrDefault("category",""));}catch(IllegalArgumentException e){throw new IllegalArgumentException("게시판 종류를 선택해주세요.");}
    }
    private String text(Map<String,String> form,String key,int max,String label) {
        String value=form.getOrDefault(key,"").strip();
        if(value.isEmpty()||value.length()>max||value.indexOf(0)>=0)throw new IllegalArgumentException(label+"은 1~"+max+"자로 입력해주세요.");
        return value;
    }
    private long version(String value) {
        try {long v=Long.parseLong(value);if(v>=0)return v;}catch(RuntimeException ignored){}
        throw new IllegalArgumentException("화면이 오래되었어요. 새로고침해주세요.");
    }
    @Transactional public UUID create(Map<String,String> form) {
        UUID id=UUID.randomUUID();
        jdbc.update("insert into gm_board_post(post_id,category,title,content,published) values(?,?,?,?,?)",id,category(form).name(),text(form,"title",120,"제목"),text(form,"content",10000,"내용"),"true".equals(form.get("published")));
        return id;
    }
    @Transactional public void update(UUID id,Map<String,String> form) {
        get(id,true);
        int changed=jdbc.update("update gm_board_post set category=?,title=?,content=?,published=?,version=version+1,mod_dtm=CURRENT_TIMESTAMP where post_id=? and version=?",category(form).name(),text(form,"title",120,"제목"),text(form,"content",10000,"내용"),"true".equals(form.get("published")),id,version(form.get("version")));
        if(changed==0)throw new IllegalArgumentException("다른 창에서 수정됐어요. 새로고침해주세요.");
    }
    @Transactional public void delete(UUID id,String version) {
        get(id,true);
        if(jdbc.update("delete from gm_board_post where post_id=? and version=?",id,version(version))==0)throw new IllegalArgumentException("다른 창에서 수정됐어요. 새로고침해주세요.");
    }
}
