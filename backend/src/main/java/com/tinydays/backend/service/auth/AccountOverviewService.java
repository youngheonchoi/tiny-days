package com.tinydays.backend.service.auth;

import org.springframework.stereotype.Service;

import com.tinydays.backend.dto.auth.AccountOverviewDtos.Metric;
import com.tinydays.backend.dto.auth.AccountOverviewDtos.Section;
import com.tinydays.backend.dto.auth.AccountOverviewDtos.Activity;
import com.tinydays.backend.dto.auth.AccountOverviewDtos.Overview;

import com.tinydays.backend.entity.farm.FarmGrade;
import com.tinydays.backend.mapper.auth.AccountOverviewMapper;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.animal.AnimalCareService;

import java.time.*;
import java.util.*;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class AccountOverviewService {
    private final AccountOverviewMapper mapper;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final ClientAccountService accounts;
    private final AnimalCareService care;

    public AccountOverviewService(AccountOverviewMapper mapper, MemberRepository members, FarmRepository farms, ClientAccountService accounts, AnimalCareService care) {
        this.mapper = mapper;
        this.members = members;
        this.farms = farms;
        this.accounts = accounts;
        this.care = care;
    }

    private Metric metric(String label, long value) {
        return number(label, value, label.contains("날짜") ? "일" : label.endsWith("동물") ? "마리" : label.endsWith("기록") ? "회" : label.endsWith("종류") ? "종" : "개");
    }

    private Metric number(String label, long n, String unit) {
        return new Metric(label, Long.toString(n), unit);
    }

    private Metric avg(String label, List<AnimalCareService.State> animals, java.util.function.ToIntFunction<AnimalCareService.State> value) {
        return new Metric(label, animals.isEmpty() ? "—" : String.format(Locale.ROOT, "%.1f", animals.stream().mapToInt(value).average().orElse(0)), "%");
    }

    @Transactional
    public Overview overview(UUID memberId) {
        var member = members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var selected = farms.findByMemberId(memberId);
        if (selected.isEmpty())
            return new Overview(accounts.profile(memberId), member.getEmail(), member.getCreatedAt(), member.getLastLoginAt(), null, null, null, null, "0", 0, List.of(), List.of(), List.of());
        var farm = selected.get();
        var id = farm.getId();
        var animals = care.list(memberId);
        var grade = farm.getGrade();
        var grades = FarmGrade.values();
        var next = grade.ordinal() + 1 < grades.length ? grades[grade.ordinal() + 1] : null;
        double progress = next == null ? 100 : Math.max(0, Math.min(100, 100.0 * (farm.getExperiencePoints() - grade.getRequiredExperience()) / (next.getRequiredExperience() - grade.getRequiredExperience())));
        var sections = new ArrayList<Section>();
        sections.add(new Section("농장의 발자취", List.of(
                number("함께한 날짜", java.time.temporal.ChronoUnit.DAYS.between(member.getCreatedAt().atZone(ZoneId.of("Asia/Seoul")).toLocalDate(), LocalDate.now(ZoneId.of("Asia/Seoul"))) + 1, "일"),
                number("보유 포인트", farm.getPoints(), "P"), number("누적 획득 포인트", farm.getTotalEarnedPoints(), "P"), number("사용한 포인트", farm.getTotalEarnedPoints() - farm.getPoints(), "P"),
                number("보유 동물", animals.size(), "마리"), number("최대 보유 수", grade.getAnimalCapacity(), "마리"), number("남은 자리", Math.max(0, grade.getAnimalCapacity() - animals.size()), "마리"))));
        sections.add(new Section("동물 돌봄 현황", List.of(
                number("배고픈 동물", animals.stream().filter(a -> a.fullness() < 100).count(), "마리"), number("아픈 동물", animals.stream().filter(a -> a.health() < 100).count(), "마리"),
                number("쓰다듬기 요청", animals.stream().filter(a -> "PET".equals(a.bubble())).count(), "마리"), number("성장 가능한 동물", animals.stream().filter(AnimalCareService.State::canGrow).count(), "마리"),
                number("친밀도 가득", animals.stream().filter(a -> a.intimacy() == 100).count(), "마리"), number("장난감 장착 동물", animals.stream().filter(a -> a.toyItemId() != null).count(), "마리"),
                number("이름 지은 동물", animals.stream().filter(a -> !a.canName()).count(), "마리"), avg("평균 포만감", animals, AnimalCareService.State::fullness), avg("평균 건강", animals, AnimalCareService.State::health), avg("평균 친밀도", animals, AnimalCareService.State::intimacy))));
        long discovered = mapper.discoveredCount(id);
        long total = mapper.catalogCount(id);
        sections.add(new Section("만남과 성장", List.of(number("발견한 동물 종류", discovered, "종"), number("도감 전체 종류", total, "종"), new Metric("도감 달성률", total == 0 ? "0" : String.format(Locale.ROOT, "%.1f", 100.0 * discovered / total), "%"),
                metric("입양 기록", mapper.adoptionCount(id)), metric("입양한 날짜", mapper.adoptionDayCount(id)),
                metric("성장 기록", mapper.evolutionCount(id)),
                metric("성장한 보유 동물", mapper.evolvedAnimalCount(id)),
                metric("보호소로 보낸 동물", mapper.intakeCount(id)))));
        var inventory = new ArrayList<Metric>();
        inventory.add(metric("아이템 종류", mapper.inventoryTypeCount(id)));
        inventory.add(metric("아이템 총 수량", mapper.inventoryQuantity(id)));
        for (var type : List.of("STRUCTURE", "MAP_TILE", "TOY")) {
            String label = switch (type) {
                case "STRUCTURE" -> "장식";
                case "MAP_TILE" -> "바닥";
                default -> "장난감";
            };
            inventory.add(metric(label + " 종류", mapper.inventoryTypeCountByType(id, type)));
            inventory.add(metric(label + " 보유 수량", mapper.inventoryQuantityByType(id, type)));
        }
        inventory.add(metric("배치한 장식", mapper.placementCount(id)));
        inventory.add(metric("구매 기록", mapper.purchaseCount(id)));
        for (String toyGrade : List.of("일반", "특별", "희귀", "명품"))
            inventory.add(metric(toyGrade + " 장난감", mapper.toyQuantityByGrade(id, toyGrade)));
        sections.add(new Section("가방과 꾸미기", inventory));
        var species = mapper.species(id);
        var activities = new ArrayList<Activity>();
        activities.addAll(mapper.purchaseActivities(id));
        activities.addAll(mapper.adoptionActivities(id));
        activities.addAll(mapper.evolutionActivities(id));
        activities.addAll(mapper.intakeActivities(id));
        var created = mapper.farmCreatedAt(id).toInstant();
        return new Overview(accounts.profile(memberId), member.getEmail(), member.getCreatedAt(), member.getLastLoginAt(), created, next == null ? null : next.getDisplayName(), next == null ? null : Long.toString(next.getRequiredExperience()), next == null ? "0" : Long.toString(Math.max(0, next.getRequiredExperience() - farm.getExperiencePoints())), Long.toString(farm.getExperiencePoints()), progress, sections, species, activities.stream().sorted(Comparator.comparing(Activity::at).reversed()).limit(12).toList());
    }
}
