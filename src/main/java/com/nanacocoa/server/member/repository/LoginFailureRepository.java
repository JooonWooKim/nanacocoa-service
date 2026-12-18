package com.nanacocoa.server.member.repository;

import com.nanacocoa.server.member.entity.LoginFailure;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginFailureRepository extends JpaRepository<LoginFailure, Long> {
    @Modifying
    @Query(value = "insert into login_failures (email_hash, failures, expires_at_ms) values (:hash, 0, 0) "
            + "on duplicate key update email_hash = email_hash", nativeQuery = true)
    void ensureRow(@Param("hash") String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from LoginFailure f where f.emailHash = :hash")
    LoginFailure lockByHash(@Param("hash") String hash);

    @Modifying
    @Query("delete from LoginFailure f where f.expiresAtMs <= :now")
    void deleteExpired(@Param("now") long now);
}
