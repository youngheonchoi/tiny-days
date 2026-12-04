package com.tinydays.backend.service.board;

import com.tinydays.backend.dto.board.BoardDtos.Category;
import com.tinydays.backend.dto.board.BoardDtos.Post;
import com.tinydays.backend.dto.board.BoardDtos.PostPage;

import com.tinydays.backend.mapper.board.BoardMapper;

import java.util.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
@Transactional(readOnly = true)
public class BoardService {
    private final BoardMapper mapper;

    public BoardService(BoardMapper mapper) {
        this.mapper = mapper;
    }

    public PostPage list(boolean admin, int requestedPage) {
        return list(admin, requestedPage, null);
    }

    public PostPage list(boolean admin, int requestedPage, Category category) {
        long count = mapper.count(admin, category);
        int size = admin ? 20 : 7, total = (int) Math.max(1, (count + size - 1) / size);
        int page = Math.clamp(requestedPage, 0, total - 1);
        var items = mapper.findPage(admin, category, size, page * size);
        return new PostPage(items, page, total, count);
    }

    public Post get(UUID id, boolean admin) {
        return mapper.findPost(id, admin).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시물을 찾을 수 없어요."));
    }

    @Transactional
    public Post view(UUID id) {
        if (mapper.incrementViews(id) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "게시물을 찾을 수 없어요.");
        return get(id, false);
    }

    private Category category(Map<String, String> form) {
        try {
            return Category.valueOf(form.getOrDefault("category", ""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("게시판 종류를 선택해주세요.");
        }
    }

    private String text(Map<String, String> form, String key, int max, String label) {
        String value = form.getOrDefault(key, "").strip();
        if (value.isEmpty() || value.length() > max || value.indexOf(0) >= 0)
            throw new IllegalArgumentException(label + "은 1~" + max + "자로 입력해주세요.");
        return value;
    }

    private long version(String value) {
        try {
            long v = Long.parseLong(value);
            if (v >= 0) return v;
        } catch (RuntimeException ignored) {
        }
        throw new IllegalArgumentException("화면이 오래되었어요. 새로고침해주세요.");
    }

    @Transactional
    public UUID create(Map<String, String> form) {
        UUID id = UUID.randomUUID();
        mapper.insert(id, category(form).name(), text(form, "title", 120, "제목"), text(form, "content", 10000, "내용"), "true".equals(form.get("published")));
        return id;
    }

    @Transactional
    public void update(UUID id, Map<String, String> form) {
        get(id, true);
        int changed = mapper.update(category(form).name(), text(form, "title", 120, "제목"), text(form, "content", 10000, "내용"), "true".equals(form.get("published")), id, version(form.get("version")));
        if (changed == 0) throw new IllegalArgumentException("다른 창에서 수정됐어요. 새로고침해주세요.");
    }

    @Transactional
    public void delete(UUID id, String version) {
        get(id, true);
        if (mapper.delete(id, version(version)) == 0) throw new IllegalArgumentException("다른 창에서 수정됐어요. 새로고침해주세요.");
    }
}
