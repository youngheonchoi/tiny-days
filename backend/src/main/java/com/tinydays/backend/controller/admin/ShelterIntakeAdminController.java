package com.tinydays.backend.controller.admin;

import com.tinydays.backend.service.animal.ShelterIntakeService;

import java.util.*;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/admin/shelter")
public class ShelterIntakeAdminController {
    private final ShelterIntakeService service;

    public ShelterIntakeAdminController(ShelterIntakeService service) {
        this.service = service;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("entries", service.adminList(page));
        model.addAttribute("page", Math.clamp(page, 0, 100000));
        return "admin/shelter/list";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable UUID id, @RequestParam String reason,
                         @RequestParam(defaultValue = "false") boolean published, @RequestParam long version, RedirectAttributes redirect) {
        try {
            service.moderate(id, reason, published, version);
            redirect.addFlashAttribute("message", "저장했습니다.");
        } catch (ResponseStatusException error) {
            redirect.addFlashAttribute("error", error.getReason());
        }
        return "redirect:/admin/shelter";
    }
}
