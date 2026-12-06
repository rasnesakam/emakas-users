package com.emakas.userService.repository;

import com.emakas.userService.model.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.UUID;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, UUID> {
    boolean existsByIdIn(Collection<UUID> ids);

    @Modifying
    @Query(value = "insert into revoked_tokens (id) values (:id) on conflict (id) do nothing", nativeQuery = true)
    void revoke(@Param("id") UUID id);
}
