package com.portfolio.domain.project.repository;

import com.portfolio.domain.project.entity.ProjectEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<ProjectEntity, UUID> {

    @Query("select p from ProjectEntity p join fetch p.department order by p.code")
    List<ProjectEntity> findAllWithDepartment();

    @Query("select p from ProjectEntity p join fetch p.department where p.status = :status order by p.code")
    List<ProjectEntity> findByStatusWithDepartment(@Param("status") String status);

    @Query("select p from ProjectEntity p join fetch p.department where p.id = :id")
    Optional<ProjectEntity> findWithDepartmentById(@Param("id") UUID id);

    @Query("select p from ProjectEntity p join fetch p.department where p.id in :ids")
    List<ProjectEntity> findWithDepartmentByIdIn(@Param("ids") Collection<UUID> ids);

    boolean existsByCode(String code);

    Optional<ProjectEntity> findByCode(String code);
}
