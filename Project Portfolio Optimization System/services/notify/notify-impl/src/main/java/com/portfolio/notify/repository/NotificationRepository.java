package com.portfolio.notify.repository;

import com.portfolio.notify.entity.NotificationEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {

    @Query("""
            select n from NotificationEntity n
            where n.userId = :userId
            order by case when n.readAt is null then 0 else 1 end, n.createdAt desc
            """)
    List<NotificationEntity> findByUserIdUnreadFirst(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationEntity n
            set n.readAt = :readAt
            where n.userId = :userId and n.readAt is null
            """)
    int markAllUnreadRead(@Param("userId") UUID userId, @Param("readAt") Instant readAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from NotificationEntity n
            where n.userId = :userId
            """)
    int deleteAllByUserId(@Param("userId") UUID userId);
}
