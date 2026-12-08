package com.tinydays.backend.controller.website;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WebsiteController {
    private final com.tinydays.backend.service.auth.LegalPolicyService policies;
    public WebsiteController(com.tinydays.backend.service.auth.LegalPolicyService policies) { this.policies = policies; }

    @GetMapping({"/privacy", "/terms"})
    public String policy(jakarta.servlet.http.HttpServletRequest request, org.springframework.ui.Model model) {
        String name = request.getRequestURI().equals(request.getContextPath() + "/privacy") ? "privacy" : "terms";
        model.addAttribute("title", name.equals("privacy") ? "개인정보처리방침" : "이용약관");
        model.addAttribute("body", policies.content(name));
        model.addAttribute("policy", policies.metadata());
        return "website/policy";
    }
    @GetMapping("/")
    public String home() {
        return "website/index";
    }
}
