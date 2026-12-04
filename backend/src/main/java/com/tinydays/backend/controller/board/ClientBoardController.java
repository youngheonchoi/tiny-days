package com.tinydays.backend.controller.board;

import com.tinydays.backend.dto.board.BoardDtos;

import com.tinydays.backend.service.board.BoardService;

import java.util.UUID;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/posts")
public class ClientBoardController {
    private final BoardService service;

    public ClientBoardController(BoardService service) {
        this.service = service;
    }

    @GetMapping
    public BoardDtos.PostPage list(@RequestParam(defaultValue = "0") int page, @RequestParam(required = false) BoardDtos.Category category) {
        return service.list(false, page, category);
    }

    @GetMapping("/{id}")
    public BoardDtos.Post detail(@PathVariable UUID id) {
        return service.view(id);
    }
}
