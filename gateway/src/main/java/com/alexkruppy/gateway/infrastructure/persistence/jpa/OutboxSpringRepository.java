package com.alexkruppy.gateway.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxSpringRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {

    @Query("select e from OutboxEventJpaEntity e where e.publishedAt is null order by e.createdAt asc, e.id asc limit :limit")
    List<OutboxEventJpaEntity> findUnpublished(@Param("limit") int limit);

    List<OutboxEventJpaEntity> findByAggregateIdOrderByCreatedAtAsc(UUID aggregateId);
}
