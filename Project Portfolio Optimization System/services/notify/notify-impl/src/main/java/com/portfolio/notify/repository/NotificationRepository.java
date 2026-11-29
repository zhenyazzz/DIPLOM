package com.portfolio.notify.repository;

import com.portfolio.notify.entity.NotificationEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {

    @Query("""
            select n from NotificationEntity n
            where n.userId = :userId
            order by case when n.readAt is null then 0 else 1 end, n.createdAt desc
            """)
    List<NotificationEntity> findByUserIdUnreadFirst(@Param("userId") UUID userId);
}
