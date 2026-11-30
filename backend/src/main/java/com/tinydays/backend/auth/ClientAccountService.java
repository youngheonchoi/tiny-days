package com.tinydays.backend.auth;
import com.tinydays.backend.member.*;
import com.tinydays.backend.farm.*;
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
@Transactional(readOnly=true)
public class ClientAccountService {
 private final MemberRepository members; private final MemberSocialRepository socials;
 private final ClientSessionRepository sessions; private final FarmRepository farms;
 private final SecureRandom random=new SecureRandom();
 public ClientAccountService(MemberRepository m,MemberSocialRepository s,ClientSessionRepository c,FarmRepository f){members=m;socials=s;sessions=c;farms=f;}
 public static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 @Transactional
 public UUID googleLogin(OidcUser user){
  if(!Boolean.TRUE.equals(user.getEmailVerified())||user.getEmail()==null||user.getSubject()==null||user.getSubject().length()>255)
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"확인된 Google 이메일이 필요합니다.");
  String issuer=user.getIssuer().toString();
  if(!issuer.equals("https://accounts.google.com")&&!issuer.equals("accounts.google.com"))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  var social=socials.findByProviderAndSubject("GOOGLE",user.getSubject());
  Member member;
  if(social.isPresent())member=activeMember(social.get().getMemberId());
  else{
   String email=user.getEmail().strip().toLowerCase(Locale.ROOT);
   // Never attach a new Google subject to an existing account using email alone.
   if(members.findByEmail(email).isPresent())throw new ResponseStatusException(HttpStatus.CONFLICT,"이미 등록된 이메일입니다. 관리자에게 문의해주세요.");
   member=members.saveAndFlush(new Member(email,"농장주"));
   socials.saveAndFlush(new MemberSocial(member.getId(),user.getSubject()));
  }
  member.recordLogin();members.flush();return member.getId();
 }
 private Member activeMember(UUID id){return members.findById(id).filter(Member::isActive).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));}
 public UUID authenticate(String token){
  if(token==null||!token.matches("[A-Za-z0-9_-]{43}"))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  var session=sessions.findByTokenHash(hash(token)).filter(s->s.getExpiresAt().isAfter(Instant.now())).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
  return activeMember(session.getMemberId()).getId();
 }
 @Transactional
 public String issueSession(UUID memberId){activeMember(memberId);byte[] bytes=new byte[32];random.nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);sessions.saveAndFlush(new ClientSession(memberId,hash(token)));return token;}
 public Map<String,Object> profile(UUID memberId){
  var member=activeMember(memberId);var data=new LinkedHashMap<String,Object>();
  data.put("authenticated",true);data.put("nickname",member.getNickname());data.put("farmName",farms.findByMemberId(memberId).map(Farm::getName).orElse(null));return data;
 }
 @Transactional
 public Map<String,Object> createFarm(UUID memberId,Map<String,String> form){
  // Lock the member row so duplicate submissions cannot create multiple farms.
  var member=members.lockById(memberId).filter(Member::isActive).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
  String name=form.getOrDefault("name","").strip();
  if(name.isEmpty()||name.length()>20||name.codePoints().anyMatch(Character::isISOControl))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"농장 이름은 1~20자로 입력해주세요.");
  if(farms.findByMemberId(member.getId()).isEmpty())farms.saveAndFlush(new Farm(member.getId(),name));
  return profile(memberId);
 }
 @Transactional
 public void logout(String token){sessions.findByTokenHash(hash(token)).ifPresent(sessions::delete);}
}
