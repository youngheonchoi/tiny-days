package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.animal.*;
import com.tinydays.backend.mapper.farm.FarmInventoryRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.storage.AnimalAssetStorage;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AnimalCareQueryTests {
    private final MemberRepository members = mock(MemberRepository.class);
    private final FarmRepository farms = mock(FarmRepository.class);
    private final FarmAnimalRepository owned = mock(FarmAnimalRepository.class);
    private final AnimalRepository animals = mock(AnimalRepository.class);
    private final AnimalAssetRepository assets = mock(AnimalAssetRepository.class);
    private final AnimalCareMapper mapper = mock(AnimalCareMapper.class);
    private final AnimalCollectionService collection = mock(AnimalCollectionService.class);
    private final AnimalShelterService shelter = new AnimalShelterService(animals, assets,
            mock(AnimalAssetStorage.class), farms, members, owned, collection,
            mock(AnimalShelterMapper.class), mock(DailyShelterVisitorService.class));
    private final AnimalCareService service = new AnimalCareService(members, farms, owned, animals, assets,
            mock(FarmInventoryRepository.class), mock(WorldAssetRepository.class), shelter, mapper, collection, mock(AnimalWalkMapper.class));
    private final Member member = new Member("query@example.com", "테스트");
    private final Farm farm = new Farm(member.getId(), "테스트농장");
    private final Animal animal = new Animal("rabbit", "토끼", "설명", true);
    private final FarmAnimal entry = new FarmAnimal(farm.getId(), animal.getId());

    private void prepare() {
        when(members.lockById(member.getId())).thenReturn(Optional.of(member));
        when(farms.findByMemberId(member.getId())).thenReturn(Optional.of(farm));
        when(owned.findByFarmId(farm.getId())).thenReturn(List.of(entry));
        when(animals.findAllById(any())).thenReturn(List.of(animal));
        when(animals.findById(animal.getId())).thenReturn(Optional.of(animal));
    }

    private void verifySingleReadUnderMemberLock() {
        var order = inOrder(members, farms, owned);
        order.verify(members).lockById(member.getId());
        order.verify(farms).findByMemberId(member.getId());
        order.verify(owned).findByFarmId(farm.getId());
        verify(owned, times(1)).findByFarmId(farm.getId());
        verify(owned, never()).findById(any());
        verify(farms, times(1)).findByMemberId(member.getId());
    }

    @Test void listReusesOneReadForCatchupAndResponse() {
        prepare();
        ReflectionTestUtils.setField(entry, "checkedAt", Instant.now().minusSeconds(3605));
        var result = service.list(member.getId()).getFirst();
        assertThat(result.fullness()).isEqualTo(95);
        assertThat(result.bubble()).isEqualTo("HUNGER");
        assertThat(result.ownedAnimalId()).isEqualTo(entry.getId());
        verifySingleReadUnderMemberLock();
    }

    @Test void feedReturnsTheUpdatedEntryWithoutReadingItAgain() {
        prepare();
        ReflectionTestUtils.setField(entry, "checkedAt", Instant.now().minusSeconds(3605));
        var result = service.act(member.getId(), entry.getId(), "feed", null);
        assertThat(result.animals().getFirst().fullness()).isEqualTo(100);
        assertThat(result.animals().getFirst().bubble()).isEqualTo("PET");
        assertThat(farm.getExperiencePoints()).isEqualTo(100);
        verifySingleReadUnderMemberLock();
    }

    @Test void namingReturnsTheNewNameFromTheSameEntries() {
        prepare();
        var result = service.nameAnimal(member.getId(), entry.getId(), "새이름");
        assertThat(result.animals().getFirst().name()).isEqualTo("새이름");
        assertThat(result.animals().getFirst().canName()).isFalse();
        verifySingleReadUnderMemberLock();
    }

    @Test void foreignOrDetachedAnimalCannotBeSelectedOutsideTheFarmList() {
        prepare();
        var other = new FarmAnimal(UUID.randomUUID(), animal.getId());
        other.shelter();
        ReflectionTestUtils.setField(other, "farmId", null);
        assertThatThrownBy(() -> service.act(member.getId(), other.getId(), "feed", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
        assertThat(other.getFullness()).isEqualTo(100);
        verifySingleReadUnderMemberLock();
    }

    @Test void noFarmAndDeletedMembersDoNotLoadOwnedData() {
        when(members.lockById(member.getId())).thenReturn(Optional.of(member));
        assertThat(service.list(member.getId())).isEmpty();
        when(members.lockById(member.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.list(member.getId()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(401));
        verifyNoInteractions(owned);
    }
}
