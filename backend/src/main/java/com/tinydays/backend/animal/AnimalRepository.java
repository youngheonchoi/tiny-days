package com.tinydays.backend.animal;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface AnimalRepository extends JpaRepository<Animal, UUID> {
    boolean existsByCode(String code);
    @Query("select a from Animal a where lower(a.code) like lower(concat('%', :keyword, '%')) or lower(a.name) like lower(concat('%', :keyword, '%'))")
    Page<Animal> search(@Param("keyword") String keyword, Pageable pageable);
}
