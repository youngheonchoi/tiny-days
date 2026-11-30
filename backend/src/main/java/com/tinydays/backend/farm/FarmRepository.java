package com.tinydays.backend.farm;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface FarmRepository extends JpaRepository<Farm,UUID>{Optional<Farm> findByMemberId(UUID id);}
