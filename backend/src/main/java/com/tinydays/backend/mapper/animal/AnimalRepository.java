package com.tinydays.backend.mapper.animal;

import com.tinydays.backend.entity.animal.Animal;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.UUID;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

public interface AnimalRepository extends JpaRepository<Animal, UUID> {
    boolean existsByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Animal a where a.id = :id")
    Optional<Animal> lockById(@Param("id") UUID id);

    List<Animal> findByActiveTrueOrderByNameAscCodeAsc();

    List<Animal> findByParentAnimalIdOrderByCodeAsc(UUID parentAnimalId);

    boolean existsByParentAnimalId(UUID parentAnimalId);

    @Query("select a from Animal a where lower(a.code) like lower(concat('%', :keyword, '%')) or lower(a.name) like lower(concat('%', :keyword, '%'))")
    Page<Animal> search(@Param("keyword") String keyword, Pageable pageable);
}
