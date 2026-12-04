package com.tinydays.backend.mapper.admin;

import com.tinydays.backend.entity.admin.AdminAccount;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, UUID> {
    Optional<AdminAccount> findByLoginId(String loginId);

    boolean existsByLoginIdAndActiveTrue(String loginId);

    boolean existsByLoginId(String loginId);

    @Query("select a from AdminAccount a where lower(a.loginId) like lower(concat('%', :keyword, '%')) or lower(a.displayName) like lower(concat('%', :keyword, '%'))")
    Page<AdminAccount> search(@Param("keyword") String keyword, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AdminAccount a order by a.id")
    List<AdminAccount> lockAccounts();
}
