package com.tinydays.backend.farm;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.farm.FarmGrade;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.assertj.core.api.Assertions.*;

class FarmPointsTests {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(FarmGrade.class)
    void animalCapacityStartsAtThreeAndIncreasesByThree(FarmGrade grade) {
        assertThat(grade.getAnimalCapacity()).isEqualTo((grade.ordinal()+1)*3);
    }

    @ParameterizedTest
    @EnumSource(FarmGrade.class)
    void promotesAtEachThreshold(FarmGrade grade) {
        long threshold = grade.getRequiredExperience();
        assertThat(FarmGrade.forExperience(threshold)).isEqualTo(grade);
        assertThat(FarmGrade.forExperience(threshold + 1)).isEqualTo(grade);
        if (threshold > 0) {
            assertThat(FarmGrade.forExperience(threshold - 1)).isEqualTo(FarmGrade.values()[grade.ordinal() - 1]);
        }
    }

    @Test
    void spendingKeepsLifetimePointsAndGradeAndLaterEarningsAccumulate() {
        var farm = new Farm(UUID.randomUUID(), "테스트");
        farm.earnPoints(10_000);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.SEED);
        assertThat(farm.getExperiencePoints()).isZero();
        farm.earnExperience(150_000);
        farm.spendPoints(10_000);
        assertThat(farm.getPoints()).isZero();
        assertThat(farm.getTotalEarnedPoints()).isEqualTo(10_000);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.TREE);
        farm.earnPoints(5_000);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.TREE);
        farm.earnExperience(150_000);
        assertThat(farm.getPoints()).isEqualTo(5_000);
        assertThat(farm.getTotalEarnedPoints()).isEqualTo(15_000);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.FOREST);
    }

    @Test
    void rejectsInvalidChangesWithoutPartialUpdates() {
        var farm = new Farm(UUID.randomUUID(), "테스트");
        farm.earnPoints(100);
        assertThatThrownBy(() -> farm.earnPoints(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> farm.earnPoints(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> farm.spendPoints(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> farm.spendPoints(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> farm.spendPoints(101)).isInstanceOf(IllegalArgumentException.class);
        assertThat(farm.getPoints()).isEqualTo(100);
        assertThat(farm.getTotalEarnedPoints()).isEqualTo(100);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.SEED);
    }

    @Test
    void overflowDoesNotPartiallyCreditPoints() {
        var farm = new Farm(UUID.randomUUID(), "테스트");
        farm.earnPoints(Long.MAX_VALUE);
        farm.spendPoints(Long.MAX_VALUE);
        assertThatThrownBy(() -> farm.earnPoints(1)).isInstanceOf(ArithmeticException.class);
        assertThat(farm.getPoints()).isZero();
        assertThat(farm.getTotalEarnedPoints()).isEqualTo(Long.MAX_VALUE);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.SEED);
    }

    @Test void experienceIsIndependentOfCurrencyAndRejectsInvalidAndOverflowingChanges() {
        var farm=new Farm(UUID.randomUUID(),"경험치");
        farm.earnExperience(1_000);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.SPROUT);
        assertThat(farm.getPoints()).isZero();
        assertThat(farm.getTotalEarnedPoints()).isZero();
        assertThatThrownBy(()->farm.earnExperience(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->farm.earnExperience(-1)).isInstanceOf(IllegalArgumentException.class);
        farm.earnExperience(Long.MAX_VALUE-1_000);
        assertThatThrownBy(()->farm.earnExperience(1)).isInstanceOf(ArithmeticException.class);
        assertThat(farm.getExperiencePoints()).isEqualTo(Long.MAX_VALUE);
        assertThat(farm.getGrade()).isEqualTo(FarmGrade.PARADISE);
    }
}
