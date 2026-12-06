package com.portfolio.domain.reference.repository;

import com.portfolio.domain.reference.entity.DepartmentEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<DepartmentEntity, UUID> {

    @Cacheable(cacheNames = "departments", key = "'id:' + #id")
    @Override
    Optional<DepartmentEntity> findById(UUID id);

    @Cacheable(cacheNames = "departments", key = "'code:' + #code")
    Optional<DepartmentEntity> findByCode(String code);

    boolean existsByCode(String code);
}
