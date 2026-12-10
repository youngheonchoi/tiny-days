package com.tinydays.backend.controller.admin;

import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.service.world.WorldAssetService;
import com.tinydays.backend.storage.StorageException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

@Controller
@RequestMapping("/admin/{section:structures|maps|toys}")
public class WorldAssetAdminController {
    private final WorldAssetRepository repository;
    private final WorldAssetService service;

    public WorldAssetAdminController(WorldAssetRepository repository, WorldAssetService service) {
        this.repository = repository;
        this.service = service;
    }

    private void common(String section, Model model) {
        WorldAssetService.typeFor(section);
        model.addAttribute("section", section);
        model.addAttribute("base", "/admin/" + section);
        String label = switch (section) {
            case "structures" -> "구조물";
            case "maps" -> "바닥 타일";
            default -> "장난감";
        };
        model.addAttribute("title", label + " 관리");
        model.addAttribute("itemLabel", label);
    }

    @GetMapping
    String list(@PathVariable String section, @RequestParam(defaultValue = "") String keyword, @RequestParam(defaultValue = "0") int page, Model model) {
        common(section, model);
        String query = keyword.strip();
        if (query.length() > 80) query = query.substring(0, 80);
        model.addAttribute("keyword", query);
        model.addAttribute("items", repository.search(WorldAssetService.typeFor(section), query,
                PageRequest.of(Math.clamp(page, 0, 100000), 20, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")))));
        return "admin/world/list";
    }

    @GetMapping("/new")
    String newItem(@PathVariable String section, Model model) {
        common(section, model);
        model.addAttribute("editing", false);
        model.addAttribute("form", Map.of("name", "", "description", "", "active", "true", "price", "0", "grade", "일반", "intimacyGain", "1"));
        return "admin/world/edit";
    }

    @GetMapping("/bulk")
    String bulk(@PathVariable String section, Model model) {
        requireBulkSection(section);
        common(section,model);
        model.addAttribute("form",Map.of("price","0","active","true","grade","일반","intimacyGain","1"));
        return "admin/world/bulk";
    }

    @PostMapping("/bulk")
    String bulk(@PathVariable String section, @RequestParam Map<String,String> form,
                @RequestParam(name="files",required=false) List<MultipartFile> files, Model model, RedirectAttributes redirect) {
        requireBulkSection(section);
        try {
            int count=service.createBulk(section,form,files);
            redirect.addFlashAttribute("message",count+"개 "+(switch(section) { case "maps" -> "타일을"; case "structures" -> "구조물을"; default -> "장난감을"; })+" 등록했어요.");
            return "redirect:/admin/"+section;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error",e.getMessage());
        } catch (StorageException | DataIntegrityViolationException e) {
            model.addAttribute("error","등록하지 못했어요. 파일을 다시 선택해 등록해주세요.");
        }
        common(section,model);
        model.addAttribute("form",form);
        return "admin/world/bulk";
    }

    private void requireBulkSection(String section) {
        WorldAssetService.typeFor(section);
    }

    @PostMapping
    String create(@PathVariable String section, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            UUID id = service.create(section, form);
            redirect.addFlashAttribute("message", "등록했습니다. PNG 에셋을 추가해주세요.");
            return "redirect:/admin/" + section + "/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (DataIntegrityViolationException exception) {
            model.addAttribute("error", "등록 또는 기본 제공 타일 설정이 다른 요청과 충돌했습니다. 새로고침해주세요.");
        }
        common(section, model);
        model.addAttribute("editing", false);
        model.addAttribute("form", form);
        return "admin/world/edit";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable String section, @PathVariable UUID id, Model model) {
        var item = service.get(section, id);
        var form = new HashMap<>(Map.of("code", item.getCode(), "name", item.getName(), "description", item.getDescription(),
                "active", Boolean.toString(item.isActive()), "defaultTile", Boolean.toString(item.isDefaultTile()), "version", Long.toString(item.getVersion()), "price", Long.toString(item.getPrice())));
        form.putAll(service.toyDefinition(item));
        model.addAttribute("form", form);
        return detailModel(section, id, model);
    }

    private String detailModel(String section, UUID id, Model model) {
        common(section, model);
        model.addAttribute("editing", true);
        var item = service.get(section, id);
        model.addAttribute("item", item);
        if (!model.containsAttribute("assetForm")) model.addAttribute("assetForm", Map.of(
                "frameWidth", item.getFrameWidth() == null ? (section.equals("maps") ? "64" : "32") : item.getFrameWidth().toString(),
                "frameHeight", item.getFrameHeight() == null ? (section.equals("maps") ? "3" : "32") : item.getFrameHeight().toString(),
                "frameCount", item.getFrameCount() == null ? "1" : item.getFrameCount().toString(),
                "fps", item.getFps() == null ? (section.equals("maps") ? "1" : "6") : item.getFps().toString()));
        return "admin/world/edit";
    }

    @PostMapping("/{id}")
    String update(@PathVariable String section, @PathVariable UUID id, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            service.update(section, id, form);
            redirect.addFlashAttribute("message", "정보를 저장했습니다.");
            return "redirect:/admin/" + section + "/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (ObjectOptimisticLockingFailureException exception) {
            model.addAttribute("error", "다른 창에서 변경되었습니다. 새로고침해주세요.");
        } catch (DataIntegrityViolationException exception) {
            model.addAttribute("error", "기본 제공 타일 설정이 다른 요청과 충돌했습니다. 새로고침해주세요.");
        }
        model.addAttribute("form", form);
        return detailModel(section, id, model);
    }

    @PostMapping("/{id}/asset")
    String upload(@PathVariable String section, @PathVariable UUID id, @RequestParam Map<String, String> form,
                  @RequestParam(name = "file", required = false) MultipartFile file, RedirectAttributes redirect) {
        try {
            service.upload(section, id, form, file);
            redirect.addFlashAttribute("message", "PNG 에셋을 저장했습니다.");
        } catch (IllegalArgumentException | StorageException exception) {
            redirect.addFlashAttribute("assetError", exception.getMessage());
        } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException exception) {
            redirect.addFlashAttribute("assetError", "다른 창에서 에셋이 변경되었습니다. 새로고침해주세요.");
        }
        redirect.addFlashAttribute("assetForm", form);
        return "redirect:/admin/" + section + "/" + id + "#assets";
    }

    @GetMapping("/{id}/image")
    ResponseEntity<byte[]> image(@PathVariable String section, @PathVariable UUID id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore()).body(service.image(section, id));
    }

    @PostMapping("/{id}/delete")
    String delete(@PathVariable String section, @PathVariable UUID id, RedirectAttributes redirect) {
        try {
            service.delete(section, id);
        } catch (IllegalArgumentException | DataIntegrityViolationException exception) {
            redirect.addFlashAttribute("error", "사용 중인 아이템은 삭제할 수 없습니다. 사용 설정을 해제해주세요.");
            return "redirect:/admin/" + section + "/" + id;
        }
        redirect.addFlashAttribute("message", "삭제했습니다.");
        return "redirect:/admin/" + section;
    }
}
