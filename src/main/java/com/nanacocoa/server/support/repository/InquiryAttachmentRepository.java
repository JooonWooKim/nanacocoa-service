package com.nanacocoa.server.support.repository;

import com.nanacocoa.server.support.entity.InquiryAttachment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InquiryAttachmentRepository extends JpaRepository<InquiryAttachment, Long> {
    @Query("select a.sourceSha256 from InquiryAttachment a where a.inquiryId = :id")
    Optional<String> findSourceDigest(@Param("id") Long id);
}
