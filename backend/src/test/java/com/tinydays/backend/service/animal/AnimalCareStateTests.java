package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.entity.animal.Animal;

import com.tinydays.backend.service.animal.AnimalCareService;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class AnimalCareStateTests {
    private FarmAnimal animal() { return new FarmAnimal(UUID.randomUUID(),UUID.randomUUID()); }
    private FarmAnimal at(java.time.Instant start) {
        var a=animal();
        org.springframework.test.util.ReflectionTestUtils.setField(a,"checkedAt",start);
        org.springframework.test.util.ReflectionTestUtils.setField(a,"dailyCheckedAt",start);
        return a;
    }
    @Test void fullnessKeepsHourlyRemainderButHealthOnlyChangesAtNineInKorea() {
        var start=java.time.Instant.parse("2026-12-01T00:00:00Z"); var a=at(start);
        a.advance(start.plusSeconds(3599)); assertThat(a.getFullness()).isEqualTo(100);
        a.advance(start.plusSeconds(10*3600+1800)); assertThat(a.getFullness()).isEqualTo(50);
        assertThat(a.getCheckedAt()).isEqualTo(start.plusSeconds(10*3600));
        a.advance(start.plusSeconds(20*3600)); assertThat(a.getFullness()).isZero(); assertThat(a.getHealth()).isEqualTo(100);
        a.advance(start.plusSeconds(86400-1)); assertThat(a.getHealth()).isEqualTo(100);
        a.advance(start.plusSeconds(86400)); assertThat(a.getHealth()).isEqualTo(80);
        a.advance(start.plusSeconds(86400)); assertThat(a.getHealth()).isEqualTo(80);
        a.advance(start); assertThat(a.getHealth()).isEqualTo(80);
    }
    @Test void firstZeroHealthDayKeepsIntimacyAndLaterDaysLoseThreeEvenAfterFeeding() {
        var start=java.time.Instant.parse("2026-12-01T00:00:00Z"); var a=at(start); a.pet(start,100);
        a.advance(start.plusSeconds(5*86400)); assertThat(a.getHealth()).isZero(); assertThat(a.getIntimacy()).isEqualTo(100);
        a.feed();
        a.advance(start.plusSeconds(6*86400)); assertThat(a.getIntimacy()).isEqualTo(97);
        a.heal(); a.feed();
        a.advance(start.plusSeconds(6*86400+3600)); assertThat(a.getFullness()).isEqualTo(95);
        a.feed(); a.advance(start.plusSeconds(6*86400+7200)); assertThat(a.getFullness()).isEqualTo(95);
        a.advance(start.plusSeconds(7*86400)); assertThat(a.getHealth()).isEqualTo(80); assertThat(a.getIntimacy()).isEqualTo(97);
    }
    @Test void longOfflineCatchupMatchesDailyChecksAndClampsAtZero() {
        var start=java.time.Instant.parse("2026-12-01T00:00:00Z"); var bulk=at(start); var daily=at(start);
        bulk.pet(start,100); daily.pet(start,100);
        bulk.advance(start.plusSeconds(39*86400));
        for(int day=1;day<=39;day++) daily.advance(start.plusSeconds(day*86400L));
        assertThat(bulk.getFullness()).isZero(); assertThat(bulk.getHealth()).isZero(); assertThat(bulk.getIntimacy()).isZero();
        assertThat(daily.getIntimacy()).isEqualTo(bulk.getIntimacy());
        assertThat(daily.getHealth()).isEqualTo(bulk.getHealth());
        bulk.advance(start.plusSeconds(1000000L*3600)); assertThat(bulk.getIntimacy()).isZero();
    }
    @Test void feedingBeforeNinePreventsThatDaysHealthLossAndNineDoesNotRoundFullnessUp() {
        var start=java.time.Instant.parse("2026-12-01T00:30:00Z"); var a=at(start);
        a.advance(java.time.Instant.parse("2026-12-02T00:00:00Z"));
        assertThat(a.getHealth()).isEqualTo(80);
        a.advance(java.time.Instant.parse("2026-12-02T23:59:59Z")); a.feed();
        a.advance(java.time.Instant.parse("2026-12-03T00:00:00Z")); assertThat(a.getHealth()).isEqualTo(80);
        assertThat(a.getFullness()).isEqualTo(100);
    }
    @Test void petCooldownIsExactAndGainIsClamped() {
        var a=animal(); var now=a.getCheckedAt();
        assertThat(a.pet(now,99)).isEqualTo(99); assertThat(a.pet(now.plusSeconds(3599),5)).isZero();
        assertThat(a.pet(now.plusSeconds(3600),5)).isEqualTo(1); assertThat(a.getIntimacy()).isEqualTo(100);
        assertThat(a.petReady(now.plusSeconds(7200))).isTrue(); assertThat(a.pet(now.plusSeconds(7200),5)).isZero();
        assertThat(a.petReady(now.plusSeconds(7201))).isFalse();
    }

    @Test void walkingPausesHourlyHungerAndReturnsExactlyOnceWithThirtyFullnessAndFiveIntimacy() {
        var start=java.time.Instant.parse("2026-12-01T23:30:00Z"); var a=at(start);
        a.pet(start,99); a.startWalk(start,30,5,60);
        a.advance(start.plusSeconds(3599));
        assertThat(a.getFullness()).isEqualTo(100); assertThat(a.getIntimacy()).isEqualTo(99);
        assertThat(a.getHealth()).isEqualTo(100); assertThat(a.isWalking(start.plusSeconds(3599))).isTrue();
        a.advance(start.plusSeconds(3600));
        assertThat(a.getWalkEndsAt()).isNull(); assertThat(a.getFullness()).isEqualTo(70); assertThat(a.getIntimacy()).isEqualTo(100);
        a.advance(start.plusSeconds(3600)); assertThat(a.getFullness()).isEqualTo(70);
        a.advance(start.plusSeconds(7199)); assertThat(a.getFullness()).isEqualTo(70);
        a.advance(start.plusSeconds(7200)); assertThat(a.getFullness()).isEqualTo(65);
    }

    @Test void configuredWalkDurationControlsTheExactReturnAndPausesHunger() {
        var start=java.time.Instant.parse("2026-12-01T23:30:00Z"); var a=at(start);
        a.startWalk(start,7,12,120);
        a.advance(start.plusSeconds(7199));
        assertThat(a.getWalkEndsAt()).isEqualTo(start.plusSeconds(7200));
        assertThat(a.getFullness()).isEqualTo(100); assertThat(a.getIntimacy()).isZero();
        a.advance(start.plusSeconds(7200));
        assertThat(a.getWalkEndsAt()).isNull();
        assertThat(a.getFullness()).isEqualTo(93); assertThat(a.getIntimacy()).isEqualTo(12);
        a.advance(start.plusSeconds(10800));
        assertThat(a.getFullness()).isEqualTo(88); assertThat(a.getIntimacy()).isEqualTo(12);
        var shortWalk=at(start); shortWalk.startWalk(start,0,0,1);
        shortWalk.advance(start.plusSeconds(59)); assertThat(shortWalk.getWalkEndsAt()).isNotNull();
        shortWalk.advance(start.plusSeconds(60)); assertThat(shortWalk.getWalkEndsAt()).isNull();
        assertThat(shortWalk.getFullness()).isEqualTo(100);
    }
    @Test void longOfflineWalkCompletionMatchesChronologicalDailyAdvancement() {
        var start=java.time.Instant.parse("2026-12-01T23:00:00Z"); var bulk=at(start); var daily=at(start);
        bulk.startWalk(start,30,5,60); daily.startWalk(start,30,5,60);
        bulk.advance(start.plusSeconds(10*86400));
        for(int hour=1;hour<=240;hour++) daily.advance(start.plusSeconds(hour*3600L));
        assertThat(bulk.getFullness()).isEqualTo(daily.getFullness());
        assertThat(bulk.getHealth()).isEqualTo(daily.getHealth());
        assertThat(bulk.getIntimacy()).isEqualTo(daily.getIntimacy());
        assertThat(bulk.getWalkEndsAt()).isNull();
    }
    @Test void evolutionWeightsCoverEveryRollWithExactPercentages() {
        var parent=UUID.randomUUID();
        var pink=new Animal("pink","분홍","",true); pink.configureEvolution(parent,3333);
        var black=new Animal("black","검정","",true); black.configureEvolution(parent,1667);
        var gray=new Animal("gray","회색","",true); gray.configureEvolution(parent,5000);
        var candidates=java.util.List.of(pink,black,gray);
        var counts=new java.util.HashMap<UUID,Integer>();
        for(int i=0;i<10000;i++) counts.merge(AnimalCareService.pickCandidate(candidates,i).getId(),1,Integer::sum);
        assertThat(counts.get(pink.getId())).isEqualTo(3333); assertThat(counts.get(black.getId())).isEqualTo(1667); assertThat(counts.get(gray.getId())).isEqualTo(5000);
        assertThatThrownBy(()->AnimalCareService.pickCandidate(java.util.List.of(pink),0)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void evolutionNormalizesTotalsOverOneHundredAndKeepsRelativeWeights() {
        for(int weight:new int[]{1700,10000}) {
            var candidates=new java.util.ArrayList<Animal>();
            for(int i=0;i<6;i++) {
                var child=new Animal("child_"+i,"동물","",true);
                child.configureEvolution(UUID.randomUUID(),weight); candidates.add(child);
            }
            var counts=new java.util.HashMap<UUID,Integer>();
            for(int roll=0;roll<6*weight;roll++) counts.merge(AnimalCareService.pickCandidate(candidates,roll).getId(),1,Integer::sum);
            for(var child:candidates) assertThat(counts.get(child.getId())).isEqualTo(weight);
            assertThatThrownBy(()->AnimalCareService.pickCandidate(candidates,6L*weight)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(()->AnimalCareService.pickCandidate(candidates,-1)).isInstanceOf(IllegalArgumentException.class);
        }
        var first=new Animal("first","첫째","",true); first.configureEvolution(UUID.randomUUID(),10000);
        var second=new Animal("second","둘째","",true); second.configureEvolution(UUID.randomUUID(),5000);
        var zero=new Animal("zero","제외","",true); zero.configureEvolution(UUID.randomUUID(),0);
        var candidates=java.util.List.of(zero,first,second);
        var counts=new java.util.HashMap<UUID,Integer>();
        for(int roll=0;roll<15000;roll++) counts.merge(AnimalCareService.pickCandidate(candidates,roll).getId(),1,Integer::sum);
        assertThat(counts.get(first.getId())).isEqualTo(10000);
        assertThat(counts.get(second.getId())).isEqualTo(5000);
        assertThat(counts).doesNotContainKey(zero.getId());
        assertThatThrownBy(()->AnimalCareService.pickCandidate(java.util.List.of(),0)).isInstanceOf(IllegalArgumentException.class);
    }
}
