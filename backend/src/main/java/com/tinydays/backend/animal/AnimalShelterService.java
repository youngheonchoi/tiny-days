package com.tinydays.backend.animal;

import com.tinydays.backend.storage.*;
import com.tinydays.backend.farm.FarmRepository;
import com.tinydays.backend.member.MemberRepository;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(readOnly=true)
public class AnimalShelterService {
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final AnimalAssetStorage storage;
    private final FarmRepository farms;
    private final MemberRepository members;
    private final FarmAnimalRepository owned;
    private final JsonMapper json=JsonMapper.builder().build();
    private static final Comparator<AnimalAsset> PREVIEW_ORDER=Comparator.comparingInt(AnimalAsset::getGrowthStage)
        .thenComparingInt(asset->switch(asset.getAction()) { case SHEET->0; case IDLE->1; case WALK->2; default->3; })
        .thenComparing(AnimalAsset::getId);
    public AnimalShelterService(AnimalRepository animals, AnimalAssetRepository assets, AnimalAssetStorage storage,
                                FarmRepository farms, MemberRepository members, FarmAnimalRepository owned) {
        this.animals=animals; this.assets=assets; this.storage=storage;
        this.farms=farms; this.members=members; this.owned=owned;
    }
    public record Visitor(UUID id,String name,String description,boolean active,boolean hasImage,boolean owned) {}
    public record Owned(UUID id,UUID ownedAnimalId,String name,String description,boolean active,boolean hasImage,int growthStage) {}
    public record Preview(String imageDataUrl,int imageWidth,int frameWidth,int frameHeight,int frameCount,int fps,int startFrame) {}
    public List<Visitor> list(UUID memberId) {
        var registered=animals.findByActiveTrueOrderByNameAscCodeAsc();
        if(registered.isEmpty()) return List.of();
        var withImages=new HashSet<UUID>();
        assets.findByAnimalIdIn(registered.stream().map(Animal::getId).toList()).forEach(a->withImages.add(a.getAnimalId()));
        var adopted=new HashSet<UUID>();
        farms.findByMemberId(memberId).ifPresent(farm->owned.findByFarmId(farm.getId()).forEach(a->adopted.add(a.getAnimalId())));
        return registered.stream().map(a->new Visitor(a.getId(),a.getName(),a.getDescription(),true,withImages.contains(a.getId()),adopted.contains(a.getId()))).toList();
    }
    public Preview preview(UUID animalId) {
        animals.findById(animalId).filter(Animal::isActive).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"이용 가능한 동물을 찾을 수 없어요."));
        return previewAsset(animalId);
    }
    public List<Owned> ownedList(UUID memberId) {
        var farm=farms.findByMemberId(memberId);
        if(farm.isEmpty()) return List.of();
        var entries=owned.findByFarmId(farm.get().getId());
        if(entries.isEmpty()) return List.of();
        var byAnimal=new HashMap<UUID,FarmAnimal>();
        entries.forEach(entry->byAnimal.put(entry.getAnimalId(),entry));
        var withImages=new HashSet<UUID>();
        assets.findByAnimalIdIn(byAnimal.keySet()).forEach(asset->withImages.add(asset.getAnimalId()));
        return animals.findAllById(byAnimal.keySet()).stream().map(animal->{
            var entry=byAnimal.get(animal.getId());
            return new Owned(animal.getId(),entry.getId(),animal.getName(),animal.getDescription(),animal.isActive(),withImages.contains(animal.getId()),entry.getGrowthStage());
        }).sorted(Comparator.comparing(Owned::name).thenComparing(Owned::id)).toList();
    }
    @Transactional
    public List<Owned> adopt(UUID memberId,UUID animalId) {
        members.lockById(memberId).filter(member->member.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm=farms.findByMemberId(memberId).orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"농장을 먼저 만들어주세요."));
        animals.findById(animalId).filter(Animal::isActive).orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"현재 데려갈 수 없는 동물이에요."));
        if(!owned.existsByFarmIdAndAnimalId(farm.getId(),animalId)) owned.saveAndFlush(new FarmAnimal(farm.getId(),animalId));
        return ownedList(memberId);
    }
    public Preview ownedPreview(UUID memberId,UUID ownedId) {
        var farm=farms.findByMemberId(memberId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var entry=owned.findById(ownedId).filter(animal->animal.getFarmId().equals(farm.getId()))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"보유한 동물을 찾을 수 없어요."));
        return previewAsset(entry.getAnimalId());
    }
    private Preview previewAsset(UUID animalId) {
        var asset=assets.findByAnimalIdOrderByGrowthStageAscActionAsc(animalId).stream().min(PREVIEW_ORDER)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"등록된 동물 이미지가 없어요."));
        int start=0,count=asset.getFrameCount(),fps=asset.getFps();
        if(asset.getAnimationJson()!=null) {
            var standing=json.readTree(asset.getAnimationJson()).path("standing");
            start=standing.path("row").asInt()*(asset.getImageWidth()/asset.getFrameWidth())+standing.path("startColumn").asInt();
            count=1; fps=1;
        }
        try {
            return new Preview("data:image/png;base64,"+Base64.getEncoder().encodeToString(storage.read(asset.getObjectKey())),
                asset.getImageWidth(),asset.getFrameWidth(),asset.getFrameHeight(),count,fps,start);
        } catch(StorageException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"동물 이미지를 불러오지 못했어요.");
        }
    }
}
