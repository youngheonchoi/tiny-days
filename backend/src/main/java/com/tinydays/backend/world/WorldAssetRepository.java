package com.tinydays.backend.world;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface WorldAssetRepository extends JpaRepository<WorldAsset, UUID> {
    boolean existsByTypeAndCode(String type, String code);
    @Query("select a from WorldAsset a where a.type = :type and (lower(a.code) like lower(concat('%', :keyword, '%')) or lower(a.name) like lower(concat('%', :keyword, '%')))")
    Page<WorldAsset> search(@Param("type") String type, @Param("keyword") String keyword, Pageable pageable);
}
