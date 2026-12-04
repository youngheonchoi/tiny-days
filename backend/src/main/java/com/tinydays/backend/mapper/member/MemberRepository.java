package com.tinydays.backend.mapper.member;

import com.tinydays.backend.entity.member.Member;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface MemberRepository extends JpaRepository<Member, UUID> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :id")
    java.util.Optional<Member> lockById(@Param("id") UUID id);

    java.util.Optional<Member> findByEmail(String email);

    @Query("select m from Member m where (lower(m.email) like lower(concat('%', :keyword, '%')) or lower(m.nickname) like lower(concat('%', :keyword, '%'))) and (:active is null or m.active = :active)")
    Page<Member> search(@Param("keyword") String keyword, @Param("active") Boolean active, Pageable pageable);
}
