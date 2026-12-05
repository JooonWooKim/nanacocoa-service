package com.nanacocoa.server.support.repository;

import com.nanacocoa.server.support.entity.FaqDraft;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FaqDraftRepository extends JpaRepository<FaqDraft, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from FaqDraft d where d.id = :id")
    Optional<FaqDraft> findForUpdate(@Param("id") Long id);
}
