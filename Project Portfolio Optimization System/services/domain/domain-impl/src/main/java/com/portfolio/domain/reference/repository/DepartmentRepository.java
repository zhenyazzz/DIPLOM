package com.portfolio.domain.reference.repository;

import com.portfolio.domain.reference.entity.DepartmentEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DepartmentRepository extends JpaRepository<DepartmentEntity, UUID> {

    @Cacheable(cacheNames = "departments", key = "'id:' + #id")
    @Override
    Optional<DepartmentEntity> findById(UUID id);

    @Cacheable(cacheNames = "departments", key = "'code:' + #code")
    Optional<DepartmentEntity> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, UUID id);

    boolean existsByParentId(UUID parentId);

    List<DepartmentEntity> findAllByOrderByCodeAsc();

    List<DepartmentEntity> findByActiveOrderByCodeAsc(boolean active);

    @Query(value = "select count(*) from domain.projects where department_id = :id", nativeQuery = true)
    long countProjectReferences(@Param("id") UUID id);
}
