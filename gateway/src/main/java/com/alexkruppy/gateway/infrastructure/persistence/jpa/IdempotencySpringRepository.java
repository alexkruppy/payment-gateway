package com.alexkruppy.gateway.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface IdempotencySpringRepository extends JpaRepository<IdempotencyJpaEntity, String> {

    Optional<IdempotencyJpaEntity> findByIdempotencyKey(String key);

    @Query("select e.idempotencyKey from IdempotencyJpaEntity e where e.idempotencyKey = :key")
    List<String> findKeysByIdempotencyKey(@Param("key") String key);

    @Modifying
    @Query("update IdempotencyJpaEntity e set e.responseJson = :responseJson where e.idempotencyKey = :key")
    int complete(@Param("key") String key, @Param("responseJson") String responseJson);
}
