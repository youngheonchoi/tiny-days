package com.tinydays.backend.controller.admin;

import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.service.animal.AnimalService;
import com.tinydays.backend.storage.AnimalAssetStorage;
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
@RequestMapping("/admin/animals")
public class AnimalAdminController {
    private final AnimalRepository repository;
    private final AnimalService service;
    private final AnimalAssetStorage storage;

    public AnimalAdminController(AnimalRepository repository, AnimalService service, AnimalAssetStorage storage) {
        this.repository = repository;
        this.service = service;
        this.storage = storage;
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

    @GetMapping("/new")
    String newAnimal(Model model) {
        model.addAttribute("form", Map.of("name", "", "description", "", "active", "true", "carePoints", "0"));
        return "admin/animals/new";
    }

    @PostMapping
    String create(@RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            UUID id = service.create(form);
            redirect.addFlashAttribute("message", "동물을 등록했습니다. PNG와 JSON을 함께 등록해주세요.");
            return "redirect:/admin/animals/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (DataIntegrityViolationException exception) {
            model.addAttribute("error", "동물 등록이 다른 요청과 충돌했습니다. 다시 등록해주세요.");
        }
        model.addAttribute("form", form);
        return "admin/animals/new";
    }

    @GetMapping("/bulk")
    String bulk(Model model) {
        model.addAttribute("form",Map.of("active","true","carePoints","0"));
        return bulkModel(null,model);
    }

    @GetMapping("/{id}/children/bulk")
    String bulkChildren(@PathVariable UUID id, Model model) {
        model.addAttribute("form",Map.of("active","true"));
        return bulkModel(id,model);
    }

    @PostMapping("/bulk")
    String bulk(@RequestParam Map<String,String> form, @RequestParam(name="files",required=false) List<MultipartFile> files,
                Model model, RedirectAttributes redirect) {
        return saveBulk(null,form,files,model,redirect);
    }

    @PostMapping("/{id}/children/bulk")
    String bulkChildren(@PathVariable UUID id, @RequestParam Map<String,String> form,
                        @RequestParam(name="files",required=false) List<MultipartFile> files, Model model, RedirectAttributes redirect) {
        return saveBulk(id,form,files,model,redirect);
    }

    private String saveBulk(UUID parentId, Map<String,String> form, List<MultipartFile> files, Model model, RedirectAttributes redirect) {
        try {
            int count=service.createBulk(parentId,form,files);
            redirect.addFlashAttribute("message",count+"종 "+(parentId==null ? "동물을" : "성장 동물을")+" 등록했어요.");
            return parentId==null ? "redirect:/admin/animals" : "redirect:/admin/animals/"+parentId+"#children";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error",e.getMessage());
        } catch (StorageException | DataIntegrityViolationException | ObjectOptimisticLockingFailureException e) {
            model.addAttribute("error","동물을 등록하지 못했어요. 파일을 다시 선택해 등록해주세요.");
        }
        model.addAttribute("form",form);
        return bulkModel(parentId,model);
    }

    private String bulkModel(UUID parentId, Model model) {
        if (parentId!=null) {
            var parent=service.get(parentId);
            if (parent.getParentAnimalId()!=null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
            model.addAttribute("parent",parent);
        }
        model.addAttribute("batchPath",parentId==null ? "/admin/animals/bulk" : "/admin/animals/"+parentId+"/children/bulk");
        model.addAttribute("backPath",parentId==null ? "/admin/animals" : "/admin/animals/"+parentId+"#children");
        return "admin/animals/bulk";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable UUID id, Model model) {
        var animal = service.get(id);
        model.addAttribute("form", Map.of("code", animal.getCode(), "name", animal.getName(),
                "description", animal.getDescription(), "active", Boolean.toString(animal.isActive()), "version", Long.toString(animal.getVersion()),
                "carePoints", Long.toString(animal.getCarePoints()), "probability", java.math.BigDecimal.valueOf(animal.getEvolutionWeight(), 2).toPlainString()));
        return detailModel(id, model);
    }

    @PostMapping("/{id}/children")
    String child(@PathVariable UUID id, @RequestParam Map<String, String> form, RedirectAttributes redirect) {
        try {
            service.createChild(id, form);
            redirect.addFlashAttribute("message", "성장 동물을 등록했습니다. 아래에서 해당 동물의 PNG와 JSON을 등록해주세요.");
        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {
            redirect.addFlashAttribute("childError", ex instanceof IllegalArgumentException ? ex.getMessage() : "동물 등록이 다른 요청과 충돌했습니다. 다시 등록해주세요.");
            redirect.addFlashAttribute("childForm", form);
        }
        return "redirect:/admin/animals/" + id + "#children";
    }

    @PostMapping("/{id}")
    String update(@PathVariable UUID id, @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        try {
            service.update(id, form);
            redirect.addFlashAttribute("message", "동물 정보를 저장했습니다.");
            return "redirect:/admin/animals/" + id;
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
        } catch (ObjectOptimisticLockingFailureException exception) {
            model.addAttribute("error", "다른 창에서 변경되었습니다. 새로고침한 뒤 다시 저장해주세요.");
        }
        model.addAttribute("form", form);
        return detailModel(id, model);
    }

    @PostMapping("/{id}/assets")
    String upload(@PathVariable UUID id, @RequestParam Map<String, String> form,
                  @RequestParam(name = "file", required = false) MultipartFile file, RedirectAttributes redirect) {
        try {
            service.upload(id, form, file);
            redirect.addFlashAttribute("message", "에셋을 저장했습니다.");
        } catch (IllegalArgumentException | StorageException exception) {
            redirect.addFlashAttribute("assetError", exception.getMessage());
        } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException exception) {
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
    String uploadSheet(@PathVariable UUID id, @RequestParam Map<String, String> form,
                       @RequestParam(name = "file", required = false) MultipartFile file,
                       @RequestParam(name = "json", required = false) MultipartFile json, RedirectAttributes redirect) {
        try {
            service.uploadSheet(id, form, file, json);
            redirect.addFlashAttribute("message", "PNG와 JSON을 저장했습니다. 기존 통합 시트가 있으면 교체됩니다.");
            return "redirect:/admin/animals/" + id + "#assets";
        } catch (IllegalArgumentException | StorageException exception) {
            redirect.addFlashAttribute("sheetError", exception.getMessage());
        } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException exception) {
            redirect.addFlashAttribute("sheetError", "다른 창에서 에셋이 변경되었습니다. 새로고침한 뒤 다시 등록해주세요.");
        }
        return "redirect:/admin/animals/" + id + "#sheet-upload";
    }

    @GetMapping("/assets/{assetId}/json")
    ResponseEntity<String> animationJson(@PathVariable UUID assetId) {
        String json = service.getAsset(assetId).getAnimationJson();
        if (json == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("animal-spritesheet.json").build().toString()).body(json);
    }

    @PostMapping("/{id}/delete")
    String deleteAnimal(@PathVariable UUID id, RedirectAttributes redirect) {
        try {
            service.deleteAnimal(id);
        } catch (IllegalArgumentException | DataIntegrityViolationException exception) {
            redirect.addFlashAttribute("error", "사용자가 보유한 동물은 삭제할 수 없습니다. 사용 설정을 해제해주세요.");
            return "redirect:/admin/animals/" + id;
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
        var animal = service.get(id);
        model.addAttribute("children", service.children(id));
        model.addAttribute("growthReady", service.growthReady(id));
        if (animal.getParentAnimalId() != null) model.addAttribute("parent", service.get(animal.getParentAnimalId()));
        if (!model.containsAttribute("childForm"))
            model.addAttribute("childForm", Map.of("name", "", "description", "", "probability", "0"));
        return "admin/animals/detail";
    }
}
