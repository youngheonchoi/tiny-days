package com.tinydays.backend.controller.friend;

import com.tinydays.backend.service.friend.FriendService;
import com.tinydays.backend.service.farm.FarmTileService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/client/friends")
public class ClientFriendController {
    private final FriendService service;
    public ClientFriendController(FriendService service) { this.service=service; }
    private UUID member(Authentication auth) { return (UUID)auth.getPrincipal(); }
    public record Code(String code) {}
    public record Gift(UUID itemId, UUID requestId) {}
    public record Read(Instant through) {}
    @GetMapping public FriendService.State state(Authentication auth) { return service.state(member(auth)); }
    @GetMapping("/status") public FriendService.Status status(Authentication auth) { return service.status(member(auth)); }
    @GetMapping("/toys") public List<FarmTileService.Tile> toys(Authentication auth) { return service.toys(member(auth)); }
    @GetMapping("/news") public FriendService.NewsState news(Authentication auth) { return service.news(member(auth)); }
    @PostMapping("/news/read") @ResponseStatus(HttpStatus.NO_CONTENT) public void read(Authentication auth,@RequestBody Read body) { service.read(member(auth),body.through()); }
    @PostMapping("/requests") @ResponseStatus(HttpStatus.NO_CONTENT) public void request(Authentication auth,@RequestBody Code body) { service.request(member(auth),body.code()); }
    @PostMapping("/{id}/accept") @ResponseStatus(HttpStatus.NO_CONTENT) public void accept(Authentication auth,@PathVariable UUID id) { service.respond(member(auth),id,true); }
    @PostMapping("/{id}/decline") @ResponseStatus(HttpStatus.NO_CONTENT) public void decline(Authentication auth,@PathVariable UUID id) { service.respond(member(auth),id,false); }
    @PostMapping("/{id}/remove") @ResponseStatus(HttpStatus.NO_CONTENT) public void remove(Authentication auth,@PathVariable UUID id) { service.remove(member(auth),id); }
    @PostMapping("/{id}/greet") @ResponseStatus(HttpStatus.NO_CONTENT) public void greet(Authentication auth,@PathVariable UUID id) { service.greet(member(auth),id); }
    @PostMapping("/{id}/gift") @ResponseStatus(HttpStatus.NO_CONTENT) public void gift(Authentication auth,@PathVariable UUID id,@RequestBody Gift body) { service.send(member(auth),id,body.itemId(),body.requestId()); }
    @PostMapping("/gifts/{id}/collect") @ResponseStatus(HttpStatus.NO_CONTENT) public void collect(Authentication auth,@PathVariable UUID id) { service.collect(member(auth),id); }
    @GetMapping("/{id}/farm") public FriendService.Visit visit(Authentication auth,@PathVariable UUID id) { return service.visit(member(auth),id); }
    @PostMapping("/{id}/animals/{animal}/pet") public FriendService.Visit pet(Authentication auth,@PathVariable UUID id,@PathVariable UUID animal) { return service.pet(member(auth),id,animal); }
}
