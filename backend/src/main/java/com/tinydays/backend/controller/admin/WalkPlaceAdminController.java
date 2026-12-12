package com.tinydays.backend.controller.admin;

import org.springframework.web.multipart.MultipartFile;
import com.tinydays.backend.storage.StorageException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;

import com.tinydays.backend.mapper.animal.AnimalWalkMapper;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.service.animal.WalkPlaceService;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/walks")
public class WalkPlaceAdminController {
    private final AnimalWalkMapper mapper;
    private final WalkPlaceService service;
    private final WorldAssetRepository items;
    public WalkPlaceAdminController(AnimalWalkMapper mapper, WalkPlaceService service, WorldAssetRepository items) {
        this.mapper=mapper; this.service=service; this.items=items;
    }
    @GetMapping String list(Model model) {
        model.addAttribute("places",mapper.places());
        return "admin/walks/list";
    }
    @GetMapping("/new") String create(Model model) {
        model.addAttribute("form",Map.of("name","","description","","active","false","dropChance","30","fullnessCost","30","intimacyGain","5","durationMinutes","60","experienceReward","100"));
        return form(null,model);
    }
    @GetMapping("/{id}") String edit(@PathVariable UUID id, Model model) {
        var place=mapper.place(id);
        var values=new HashMap<String,String>();
        values.put("name",place.name()); values.put("description",place.description());
        values.put("active",Boolean.toString(place.active())); values.put("dropChance",Integer.toString(place.dropChance()));
        values.put("fullnessCost",Integer.toString(place.fullnessCost())); values.put("intimacyGain",Integer.toString(place.intimacyGain()));
        values.put("durationMinutes",Integer.toString(place.durationMinutes()));
        values.put("experienceReward",Integer.toString(place.experienceReward()));
        values.put("version",Long.toString(place.version()));
        mapper.rewards(id).forEach(r -> values.put("weight_"+r.itemId(),Integer.toString(r.weight())));
        model.addAttribute("form",values);
        return form(id,model);
    }
    private String form(UUID id, Model model) {
        model.addAttribute("id",id);
        if (id!=null) model.addAttribute("place",mapper.place(id));
        model.addAttribute("toys",items.findAll().stream().filter(i -> i.getType().equals("TOY"))
                .sorted(Comparator.comparing(com.tinydays.backend.entity.world.WorldAsset::getName)).toList());
        return "admin/walks/edit";
    }
    @PostMapping("/{id}/thumbnail") String thumbnail(@PathVariable UUID id, @RequestParam long version,
            @RequestParam(name="file",required=false) MultipartFile file, RedirectAttributes redirect) {
        try { service.thumbnail(id,version,file); redirect.addFlashAttribute("message","썸네일을 저장했습니다."); }
        catch (IllegalArgumentException | StorageException e) { redirect.addFlashAttribute("error",e.getMessage()); }
        return "redirect:/admin/walks/"+id;
    }
    @PostMapping("/{id}/thumbnail/delete") String removeThumbnail(@PathVariable UUID id, @RequestParam long version, RedirectAttributes redirect) {
        try { service.removeThumbnail(id,version); redirect.addFlashAttribute("message","썸네일을 삭제했습니다."); }
        catch (IllegalArgumentException e) { redirect.addFlashAttribute("error",e.getMessage()); }
        return "redirect:/admin/walks/"+id;
    }
    @GetMapping("/{id}/thumbnail") ResponseEntity<byte[]> thumbnail(@PathVariable UUID id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore()).body(service.thumbnail(id,false));
    }
    @PostMapping String create(@RequestParam Map<String,String> values, Model model, RedirectAttributes redirect) {
        return save(null,values,model,redirect);
    }
    @PostMapping("/{id}") String edit(@PathVariable UUID id, @RequestParam Map<String,String> values, Model model, RedirectAttributes redirect) {
        return save(id,values,model,redirect);
    }
    private String save(UUID id, Map<String,String> values, Model model, RedirectAttributes redirect) {
        try {
            UUID saved=service.save(id,values);
            redirect.addFlashAttribute("message","저장했습니다.");
            return "redirect:/admin/walks/"+saved;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error",e.getMessage()); model.addAttribute("form",values);
            return form(id,model);
        }
    }
}
