package com.tinydays.backend.auth;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface MemberSocialRepository extends JpaRepository<MemberSocial,UUID> {
 Optional<MemberSocial> findByProviderAndSubject(String provider,String subject);
}
