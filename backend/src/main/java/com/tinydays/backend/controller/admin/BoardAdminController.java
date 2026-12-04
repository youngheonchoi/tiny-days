package com.tinydays.backend.controller.admin;

import com.tinydays.backend.dto.board.BoardDtos;

import com.tinydays.backend.service.board.BoardService;

import java.util.*;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/board")
public class BoardAdminController {
    private final BoardService service;

    public BoardAdminController(BoardService service) {
        this.service = service;
    }

    private void common(Model model) {
        model.addAttribute("categories", BoardDtos.Category.values());
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("posts", service.list(true, page));
        return "admin/board/list";
    }

    @GetMapping("/new")
    public String form(Model model) {
        common(model);
        model.addAttribute("editing", false);
        model.addAttribute("form", Map.of("category", "GENERAL", "title", "", "content", "", "published", "true"));
        return "admin/board/edit";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable UUID id, Model model) {
        var p = service.get(id, true);
        common(model);
        model.addAttribute("editing", true);
        model.addAttribute("id", id);
        model.addAttribute("form", Map.of("category", p.category().name(), "title", p.title(), "content", p.content(), "published", Boolean.toString(p.published()), "version", Long.toString(p.version())));
        return "admin/board/edit";
    }

    @PostMapping
    public String create(@RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            UUID id = service.create(form);
            redirect.addFlashAttribute("message", "등록했습니다.");
            return "redirect:/admin/board/" + id;
        } catch (IllegalArgumentException e) {
            common(model);
            model.addAttribute("editing", false);
            model.addAttribute("form", form);
            model.addAttribute("error", e.getMessage());
            return "admin/board/edit";
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable UUID id, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            service.update(id, form);
            redirect.addFlashAttribute("message", "저장했습니다.");
            return "redirect:/admin/board/" + id;
        } catch (IllegalArgumentException e) {
            common(model);
            model.addAttribute("editing", true);
            model.addAttribute("id", id);
            model.addAttribute("form", form);
            model.addAttribute("error", e.getMessage());
            return "admin/board/edit";
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID id, @RequestParam String version, RedirectAttributes redirect) {
        try {
            service.delete(id, version);
            redirect.addFlashAttribute("message", "삭제했습니다.");
            return "redirect:/admin/board";
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/board/" + id;
        }
    }
}
