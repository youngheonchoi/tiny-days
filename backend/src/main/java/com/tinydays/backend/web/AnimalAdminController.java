package com.tinydays.backend.web;

import com.tinydays.backend.animal.*;
import com.tinydays.backend.storage.*;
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
@RequestMapping("/admin/animals")
public class AnimalAdminController {
    private final AnimalRepository repository;
    private final AnimalService service;
    private final AnimalAssetStorage storage;
    public AnimalAdminController(AnimalRepository repository, AnimalService service, AnimalAssetStorage storage) {
        this.repository = repository; this.service = service; this.storage = storage;
    }
    @GetMapping
    String list(@RequestParam(defaultValue = "") String keyword, @RequestParam(defaultValue = "0") int page, Model model) {
        String query = keyword.strip();
        if (query.length() > 80) query = query.substring(0, 80);
        model.addAttribute("animals", repository.search(query, PageRequest.of(Math.clamp(page, 0, 100000), 20,
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")))));
        model.addAttribute("keyword", query);
        return "admin/animals/list";
    }
    @GetMapping("/new") String newAnimal(Model model) {
        model.addAttribute("form", Map.of("code", "", "name", "", "description", "", "active", "true"));
        return "admin/animals/new";
    }
    @PostMapping
    String create(@RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            UUID id = service.create(form);
            redirect.addFlashAttribute("message", "동물을 등록했습니다. 성장 단계·행동별 에셋을 추가해주세요.");
            return "redirect:/admin/animals/" + id;
        } catch (IllegalArgumentException exception) { model.addAttribute("error", exception.getMessage()); }
        catch (DataIntegrityViolationException exception) { model.addAttribute("error", "이미 사용 중인 동물 코드입니다."); }
        model.addAttribute("form", form);
        return "admin/animals/new";
    }
    @GetMapping("/{id}") String detail(@PathVariable UUID id, Model model) {
        var animal = service.get(id);
        model.addAttribute("form", Map.of("code", animal.getCode(), "name", animal.getName(),
            "description", animal.getDescription(), "active", Boolean.toString(animal.isActive()), "version", Long.toString(animal.getVersion())));
        return detailModel(id, model);
    }
    @PostMapping("/{id}")
    String update(@PathVariable UUID id, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            service.update(id, form);
            redirect.addFlashAttribute("message", "동물 정보를 저장했습니다.");
            return "redirect:/admin/animals/" + id;
        } catch (IllegalArgumentException exception) { model.addAttribute("error", exception.getMessage()); }
        catch (ObjectOptimisticLockingFailureException exception) { model.addAttribute("error", "다른 창에서 변경되었습니다. 새로고침한 뒤 다시 저장해주세요."); }
        model.addAttribute("form", form);
        return detailModel(id, model);
    }
    @PostMapping("/{id}/assets")
    String upload(@PathVariable UUID id, @RequestParam Map<String, String> form,
            @RequestParam(name = "file", required = false) MultipartFile file, RedirectAttributes redirect) {
        try { service.upload(id, form, file); redirect.addFlashAttribute("message", "에셋을 저장했습니다. 같은 단계·행동에 있던 파일은 교체됩니다."); }
        catch (IllegalArgumentException | StorageException exception) { redirect.addFlashAttribute("assetError", exception.getMessage()); }
        catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException exception) {
            redirect.addFlashAttribute("assetError", "다른 창에서 에셋이 변경되었습니다. 새로고침한 뒤 다시 등록해주세요.");
        }
        redirect.addFlashAttribute("assetForm", form);
        return "redirect:/admin/animals/" + id + "#assets";
    }
    @PostMapping("/{id}/assets/{assetId}/delete")
    String deleteAsset(@PathVariable UUID id, @PathVariable UUID assetId, RedirectAttributes redirect) {
        service.deleteAsset(id, assetId);
        redirect.addFlashAttribute("message", "에셋을 삭제했습니다.");
        return "redirect:/admin/animals/" + id + "#assets";
    }
    @PostMapping("/{id}/spritesheet")
    String uploadSheet(@PathVariable UUID id, @RequestParam Map<String,String> form,
            @RequestParam(name="file",required=false) MultipartFile file,
            @RequestParam(name="json",required=false) MultipartFile json, RedirectAttributes redirect) {
        try {
            service.uploadSheet(id,form,file,json);
            redirect.addFlashAttribute("message","PNG와 JSON을 통합 시트로 저장했습니다. 같은 성장 단계의 통합 시트는 교체됩니다.");
            return "redirect:/admin/animals/"+id+"#assets";
        } catch(IllegalArgumentException | StorageException exception) { redirect.addFlashAttribute("sheetError",exception.getMessage()); }
        catch(DataIntegrityViolationException | ObjectOptimisticLockingFailureException exception) {
            redirect.addFlashAttribute("sheetError","다른 창에서 에셋이 변경되었습니다. 새로고침한 뒤 다시 등록해주세요.");
        }
        redirect.addFlashAttribute("sheetStage",form.getOrDefault("stage","1"));
        return "redirect:/admin/animals/"+id+"#sheet-upload";
    }

    @GetMapping("/assets/{assetId}/json")
    ResponseEntity<String> animationJson(@PathVariable UUID assetId) {
        String json=service.getAsset(assetId).getAnimationJson();
        if(json==null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename("animal-spritesheet.json").build().toString()).body(json);
    }
    @PostMapping("/{id}/delete") String deleteAnimal(@PathVariable UUID id, RedirectAttributes redirect) {
        try { service.deleteAnimal(id); }
        catch(IllegalArgumentException | DataIntegrityViolationException exception) {
            redirect.addFlashAttribute("error","사용자가 보유한 동물은 삭제할 수 없습니다. 사용 설정을 해제해주세요.");
            return "redirect:/admin/animals/"+id;
        }
        redirect.addFlashAttribute("message", "동물과 연결된 에셋을 삭제했습니다.");
        return "redirect:/admin/animals";
    }
    @GetMapping("/assets/{assetId}/image")
    ResponseEntity<byte[]> image(@PathVariable UUID assetId) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore())
            .body(storage.read(service.getAsset(assetId).getObjectKey()));
    }
    private String detailModel(UUID id, Model model) {
        model.addAttribute("animal", service.get(id));
        model.addAttribute("assets", service.listAssets(id));
        model.addAttribute("actions", Arrays.stream(AnimalAction.values()).filter(action->action!=AnimalAction.SHEET).toList());
        if (!model.containsAttribute("assetForm")) model.addAttribute("assetForm", Map.of("stage", "1", "action", "IDLE", "frameWidth", "64", "frameHeight", "64", "frameCount", "1", "fps", "6"));
        return "admin/animals/detail";
    }
}
