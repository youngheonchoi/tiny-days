package com.tinydays.backend.board;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/client/posts")
public class ClientBoardController {
    private final BoardService service;
    public ClientBoardController(BoardService service){this.service=service;}
    @GetMapping public BoardService.PostPage list(@RequestParam(defaultValue="0") int page,@RequestParam(required=false) BoardService.Category category){return service.list(false,page,category);}
    @GetMapping("/{id}") public BoardService.Post detail(@PathVariable UUID id){return service.view(id);}
}
