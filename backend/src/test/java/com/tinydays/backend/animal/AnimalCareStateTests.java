package com.tinydays.backend.animal;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class AnimalCareStateTests {
    private FarmAnimal animal() { return new FarmAnimal(UUID.randomUUID(),UUID.randomUUID()); }
    @Test void catchesUpHourlyPreservesRemainderAndHurtsOnFirstEmptyHour() {
        var a=animal(); var start=a.getCheckedAt();
        a.advance(start.plusSeconds(3599)); assertThat(a.getFullness()).isEqualTo(100);
        a.advance(start.plusSeconds(10*3600+1800)); assertThat(a.getFullness()).isEqualTo(50); assertThat(a.getCheckedAt()).isEqualTo(start.plusSeconds(10*3600));
        a.advance(start.plusSeconds(11*3600)); assertThat(a.getFullness()).isEqualTo(45);
        a.advance(start.plusSeconds(20*3600)); assertThat(a.getFullness()).isZero(); assertThat(a.getHealth()).isEqualTo(90);
        a.advance(start.plusSeconds(21*3600)); assertThat(a.getHealth()).isEqualTo(80);
        a.advance(start.plusSeconds(1000000L*3600)); assertThat(a.getHealth()).isZero(); assertThat(a.getFullness()).isZero();
        a.advance(start); assertThat(a.getHealth()).isZero();
    }
    @Test void feedingDoesNotResetClockAndStopsStarvationWhileHealingDoesNotFeed() {
        var a=animal(); var start=a.getCheckedAt(); a.advance(start.plusSeconds(20*3600));
        a.feed(); a.advance(start.plusSeconds(21*3600)); assertThat(a.getFullness()).isEqualTo(95); assertThat(a.getHealth()).isEqualTo(90);
        a.heal(); assertThat(a.getHealth()).isEqualTo(100); assertThat(a.getFullness()).isEqualTo(95);
    }
    @Test void petCooldownIsExactAndGainIsClamped() {
        var a=animal(); var now=a.getCheckedAt();
        assertThat(a.pet(now,99)).isEqualTo(99); assertThat(a.pet(now.plusSeconds(3599),5)).isZero();
        assertThat(a.pet(now.plusSeconds(3600),5)).isEqualTo(1); assertThat(a.getIntimacy()).isEqualTo(100);
        assertThat(a.petReady(now.plusSeconds(7200))).isTrue(); assertThat(a.pet(now.plusSeconds(7200),5)).isZero();
        assertThat(a.petReady(now.plusSeconds(7201))).isFalse();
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
}
