package com.tinydays.backend.controller.admin;

import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.member.MemberService;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

@Controller
@RequestMapping("/admin/members")
public class MemberAdminController {
    private final MemberRepository repository;
    private final MemberService service;

    public MemberAdminController(MemberRepository repository, MemberService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "") String keyword, @RequestParam(defaultValue = "") String status,
                @RequestParam(defaultValue = "0") int page, Model model) {
        Boolean active = switch (status) {
            case "" -> null;
            case "ACTIVE" -> true;
            case "SUSPENDED" -> false;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
        String query = keyword.strip();
        if (query.length() > 80) query = query.substring(0, 80);
        model.addAttribute("keyword", query);
        model.addAttribute("status", status);
        model.addAttribute("members", repository.search(query, active, PageRequest.of(Math.clamp(page, 0, 100000), 20,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")))));
        return "admin/members/list";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable UUID id, Model model) {
        var member = service.get(id);
        model.addAttribute("member", member);
        var farm = service.getFarm(id).orElse(null);
        model.addAttribute("farm", farm);
        model.addAttribute("form", Map.of("farmName", farm == null ? "" : farm.getName(), "farmVersion", farm == null ? "" : Long.toString(farm.getVersion()), "status", member.isActive() ? "ACTIVE" : "SUSPENDED", "version", Long.toString(member.getVersion())));
        return "admin/members/detail";
    }

    @PostMapping("/{id}")
    String update(@PathVariable UUID id, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            service.update(id, form);
            redirect.addFlashAttribute("message", "사용자 정보를 저장했습니다.");
            return "redirect:/admin/members/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (ObjectOptimisticLockingFailureException exception) {
            model.addAttribute("error", "다른 창에서 변경되었습니다. 새로고침해주세요.");
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            model.addAttribute("error", "이미 사용 중인 농장명입니다.");
        }
        model.addAttribute("member", service.get(id));
        model.addAttribute("farm", service.getFarm(id).orElse(null));
        model.addAttribute("form", form);
        return "admin/members/detail";
    }
}
