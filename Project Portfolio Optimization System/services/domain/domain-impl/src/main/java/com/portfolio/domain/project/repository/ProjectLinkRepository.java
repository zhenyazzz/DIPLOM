package com.portfolio.domain.project.repository;

import com.portfolio.domain.project.entity.ProjectLinkEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectLinkRepository extends JpaRepository<ProjectLinkEntity, UUID> {

    List<ProjectLinkEntity> findByFromProjectIdOrToProjectId(UUID fromProjectId, UUID toProjectId);

    List<ProjectLinkEntity> findByLinkType(String linkType);

    boolean existsByFromProjectIdAndToProjectIdAndLinkType(UUID fromProjectId, UUID toProjectId, String linkType);

    @Query("""
            select link from ProjectLinkEntity link
            where link.fromProjectId in :ids or link.toProjectId in :ids
            """)
    List<ProjectLinkEntity> findTouching(@Param("ids") Collection<UUID> ids);
}
