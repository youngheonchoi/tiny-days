package com.tinydays.backend.controller.admin;

import com.tinydays.backend.mapper.admin.AdminAccountRepository;
import com.tinydays.backend.service.admin.AdminAccountService;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

@Controller
@RequestMapping("/admin/accounts")
public class AdminAccountController {
    private final AdminAccountRepository repository;
    private final AdminAccountService service;

    public AdminAccountController(AdminAccountRepository repository, AdminAccountService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "") String keyword, @RequestParam(defaultValue = "0") int page, Model model) {
        String query = keyword.strip();
        if (query.length() > 80) query = query.substring(0, 80);
        model.addAttribute("keyword", query);
        model.addAttribute("accounts", repository.search(query, PageRequest.of(Math.clamp(page, 0, 100000), 20,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")))));
        return "admin/accounts/list";
    }

    @GetMapping("/new")
    String newAccount(Model model) {
        model.addAttribute("editing", false);
        model.addAttribute("form", Map.of("loginId", "", "displayName", "", "status", "ACTIVE"));
        return "admin/accounts/edit";
    }

    @PostMapping
    String create(@RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            UUID id = service.create(form);
            redirect.addFlashAttribute("message", "관리자를 등록했습니다.");
            return "redirect:/admin/accounts/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (DataIntegrityViolationException exception) {
            model.addAttribute("error", "이미 사용 중인 관리자 아이디입니다.");
        }
        model.addAttribute("editing", false);
        model.addAttribute("form", safeForm(form));
        return "admin/accounts/edit";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable UUID id, Model model) {
        var account = service.get(id);
        model.addAttribute("form", Map.of("loginId", account.getLoginId(), "displayName", account.getDisplayName(),
                "status", account.isActive() ? "ACTIVE" : "SUSPENDED", "version", Long.toString(account.getVersion())));
        return detailModel(id, model);
    }

    @PostMapping("/{id}")
    String update(@PathVariable UUID id, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect, Authentication authentication) {
        try {
            service.update(id, form, authentication.getName());
            redirect.addFlashAttribute("message", "관리자 정보를 저장했습니다.");
            return "redirect:/admin/accounts/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (ObjectOptimisticLockingFailureException exception) {
            model.addAttribute("error", "다른 창에서 변경되었습니다. 새로고침해주세요.");
        }
        model.addAttribute("form", safeForm(form));
        return detailModel(id, model);
    }

    private String detailModel(UUID id, Model model) {
        model.addAttribute("editing", true);
        model.addAttribute("account", service.get(id));
        return "admin/accounts/edit";
    }

    private Map<String, String> safeForm(Map<String, String> form) {
        var safe = new HashMap<String, String>();
        for (String key : List.of("loginId", "displayName", "status", "version"))
            safe.put(key, form.getOrDefault(key, ""));
        return safe;
    }
}
