package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.entity.animal.AnimalAction;
import com.tinydays.backend.entity.animal.AnimalAsset;
import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.mapper.animal.AnimalAssetRepository;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.storage.AnimalAssetStorage;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnimalPreviewTests {
    private final AnimalRepository animals=mock(AnimalRepository.class);
    private final AnimalAssetRepository assets=mock(AnimalAssetRepository.class);
    private final AnimalAssetStorage storage=mock(AnimalAssetStorage.class);
    private final FarmRepository farms=mock(FarmRepository.class);
    private final FarmAnimalRepository owned=mock(FarmAnimalRepository.class);
    private final AnimalShelterService service=new AnimalShelterService(animals,assets,storage,farms,mock(MemberRepository.class),owned,mock(AnimalCollectionService.class),mock(com.tinydays.backend.mapper.animal.AnimalShelterMapper.class),mock(DailyShelterVisitorService.class));

    @Test void ownedSpriteUsesCommonSheetEvenWhenLegacyStageDiffersAndExposesAllJsonClips() throws Exception {
        UUID member=UUID.randomUUID(),animal=UUID.randomUUID();
        var farm=new Farm(member,"테스트");
        var entry=mock(FarmAnimal.class);
        UUID id=UUID.randomUUID();
        when(farms.findByMemberId(member)).thenReturn(Optional.of(farm));
        when(owned.findById(id)).thenReturn(Optional.of(entry));
        when(entry.getFarmId()).thenReturn(farm.getId());
        when(entry.getAnimalId()).thenReturn(animal);
        var baby=new AnimalAsset(animal,1,AnimalAction.IDLE);
        baby.replace("baby",48,48,48,48,1,1,10);
        var grown=sheet(animal,2,"grown");
        when(assets.findByAnimalIdOrderByGrowthStageAscActionAsc(animal)).thenReturn(List.of(baby,grown));
        when(storage.read("grown")).thenReturn(new byte[]{1,2});

        var preview=service.ownedPreview(member,id);
        assertThat(preview.frameCount()).isEqualTo(1);
        assertThat(preview.startFrame()).isZero();
        assertThat(preview.animations()).containsOnlyKeys("WALK_RIGHT","WALK_LEFT","EAT_RIGHT","EAT_LEFT");
        assertThat(preview.animations().get("WALK_RIGHT")).isEqualTo(new AnimalShelterService.Clip(32,8,8,true));
        assertThat(preview.animations().get("WALK_LEFT")).isEqualTo(new AnimalShelterService.Clip(24,8,8,true));
        assertThat(preview.animations().get("EAT_RIGHT")).isEqualTo(new AnimalShelterService.Clip(16,6,8,false));
        assertThat(preview.animations().get("EAT_LEFT")).isEqualTo(new AnimalShelterService.Clip(8,6,8,false));
        verify(storage,never()).read("baby");
    }

    @Test void legacySpriteWithoutJsonRetainsItsPreviewFrames() {
        var animal=new Animal("rabbit","토끼","",true);
        var asset=new AnimalAsset(animal.getId(),1,AnimalAction.IDLE);
        asset.replace("legacy",192,48,48,48,4,8,10);
        when(animals.findById(animal.getId())).thenReturn(Optional.of(animal));
        when(assets.findByAnimalIdOrderByGrowthStageAscActionAsc(animal.getId())).thenReturn(List.of(asset));
        when(storage.read("legacy")).thenReturn(new byte[]{1});
        var preview=service.preview(animal.getId());
        assertThat(preview.frameCount()).isEqualTo(4);
        assertThat(preview.animations()).isEmpty();
    }

    private AnimalAsset sheet(UUID animal,int stage,String key) throws Exception {
        var asset=new AnimalAsset(animal,stage,AnimalAction.SHEET);
        asset.replace(key,384,240,48,48,40,8,10);
        try(var input=getClass().getResourceAsStream("/static/admin/templates/animal-spritesheet.json")) {
            asset.setAnimationJson(new String(input.readAllBytes(),StandardCharsets.UTF_8));
        }
        return asset;
    }
}
