package com.tinydays.backend.service.auth;

import com.tinydays.backend.entity.auth.ClientSession;
import com.tinydays.backend.entity.auth.MemberSocial;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.auth.ClientSessionRepository;
import com.tinydays.backend.mapper.auth.MemberSocialRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.farm.FarmTileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.*;
import java.time.Instant;
import java.security.*;
import java.nio.charset.StandardCharsets;

@Service
@Transactional(readOnly = true)
public class ClientAccountService {
    private final MemberRepository members;
    private final MemberSocialRepository socials;
    private final ClientSessionRepository sessions;
    private final FarmRepository farms;
    private final FarmTileService tiles;
    private final SecureRandom random = new SecureRandom();
    private final com.tinydays.backend.mapper.auth.MemberAgreementMapper agreements;
    private final LegalPolicyService policies;

    public ClientAccountService(MemberRepository m, MemberSocialRepository s, ClientSessionRepository c, FarmRepository f, FarmTileService tiles,
                                com.tinydays.backend.mapper.auth.MemberAgreementMapper agreements, LegalPolicyService policies) {
        members = m;
        socials = s;
        sessions = c;
        farms = f;
        this.tiles = tiles;
        this.agreements = agreements;
        this.policies = policies;
    }

    public record GoogleIdentity(String subject, String email) {}

    public GoogleIdentity verifiedIdentity(OidcUser user) {
        if (!Boolean.TRUE.equals(user.getEmailVerified()) || user.getEmail() == null || user.getSubject() == null || user.getSubject().length() > 255)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "확인된 Google 이메일이 필요합니다.");
        String issuer = user.getIssuer().toString();
        if (!issuer.equals("https://accounts.google.com") && !issuer.equals("accounts.google.com"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return new GoogleIdentity(user.getSubject(), user.getEmail().strip().toLowerCase(Locale.ROOT));
    }

    @Transactional
    public UUID existingGoogleMember(GoogleIdentity identity) {
        var social = socials.findByProviderAndSubject("GOOGLE", identity.subject());
        if (social.isEmpty()) return null;
        var member = members.lockById(social.get().getMemberId()).filter(Member::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        member.recordLogin();
        return member.getId();
    }

    @Transactional
    public UUID registerGoogle(GoogleIdentity identity, String terms, String privacy, boolean accepted, boolean ageConfirmed) {
        policies.validate(terms, privacy, accepted, ageConfirmed);
        if (socials.findByProviderAndSubject("GOOGLE", identity.subject()).isPresent() || members.findByEmail(identity.email()).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입한 계정이에요. 다시 로그인해주세요.");
        var member = members.saveAndFlush(new Member(identity.email(), "농장주"));
        socials.saveAndFlush(new MemberSocial(member.getId(), identity.subject()));
        members.lockById(member.getId()).orElseThrow();
        agreements.insert(member.getId(), terms, privacy);
        member.recordLogin();
        return member.getId();
    }

    public static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public UUID googleLogin(OidcUser user) {
        if (!Boolean.TRUE.equals(user.getEmailVerified()) || user.getEmail() == null || user.getSubject() == null || user.getSubject().length() > 255)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "확인된 Google 이메일이 필요합니다.");
        String issuer = user.getIssuer().toString();
        if (!issuer.equals("https://accounts.google.com") && !issuer.equals("accounts.google.com"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var social = socials.findByProviderAndSubject("GOOGLE", user.getSubject());
        Member member;
        if (social.isPresent()) member = activeMember(social.get().getMemberId());
        else {
            String email = user.getEmail().strip().toLowerCase(Locale.ROOT);
            // Never attach a new Google subject to an existing account using email alone.
            if (members.findByEmail(email).isPresent())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 이메일입니다. 관리자에게 문의해주세요.");
            member = members.saveAndFlush(new Member(email, "농장주"));
            socials.saveAndFlush(new MemberSocial(member.getId(), user.getSubject()));
        }
        member.recordLogin();
        members.flush();
        return member.getId();
    }

    private Member activeMember(UUID id) {
        return members.findById(id).filter(Member::isActive).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public UUID authenticate(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}"))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var session = sessions.findByTokenHash(hash(token)).filter(s -> s.getExpiresAt().isAfter(Instant.now())).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return activeMember(session.getMemberId()).getId();
    }

    @Transactional
    public String issueSession(UUID memberId) {
        activeMember(memberId);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.saveAndFlush(new ClientSession(memberId, hash(token)));
        return token;
    }

    public Map<String, Object> profile(UUID memberId) {
        var member = activeMember(memberId);
        var data = new LinkedHashMap<String, Object>();
        var farm = farms.findByMemberId(memberId);
        data.put("authenticated", true);
        data.put("nickname", member.getNickname());
        data.put("farmName", farm.map(Farm::getName).orElse(null));
        data.put("farmGrade", farm.map(f -> f.getGrade().name()).orElse(null));
        data.put("animalCapacity", farm.map(f -> f.getGrade().getAnimalCapacity()).orElse(null));
        data.put("farmGradeName", farm.map(f -> f.getGrade().getDisplayName()).orElse(null));
        data.put("points", farm.map(f -> Long.toString(f.getPoints())).orElse(null));
        data.put("totalEarnedPoints", farm.map(f -> Long.toString(f.getTotalEarnedPoints())).orElse(null));
        return data;
    }

    @Transactional
    public Map<String, Object> createFarm(UUID memberId, Map<String, String> form) {
        // Lock the member row so duplicate submissions cannot create multiple farms.
        var member = members.lockById(memberId).filter(Member::isActive).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        String name = form.getOrDefault("name", "").strip();
        if (name.isEmpty() || name.length() > 10 || name.codePoints().anyMatch(Character::isISOControl))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "농장 이름은 1~10자로 입력해주세요.");
        if (farms.findByMemberId(member.getId()).isEmpty()) {
            if (farms.existsByName(name)) throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 농장명입니다.");
            Farm farm;
            try {
                farm = farms.saveAndFlush(new Farm(member.getId(), name));
            } catch (org.springframework.dao.DataIntegrityViolationException exception) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 농장명입니다.");
            }
            tiles.grantDefault(farm);
        }
        return profile(memberId);
    }

    @Transactional
    public void logout(String token) {
        sessions.findByTokenHash(hash(token)).ifPresent(sessions::delete);
    }
}
