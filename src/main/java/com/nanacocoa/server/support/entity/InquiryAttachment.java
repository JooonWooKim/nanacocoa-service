package com.nanacocoa.server.support.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "support_inquiry_attachments")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class InquiryAttachment {
    @Id
    private Long inquiryId;

    @Column(nullable = false, length = 16)
    private String mediaType;

    @Column(nullable = false, length = 64)
    private String sourceSha256;

    @Lob
    @Column(nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] photo;

    public InquiryAttachment(Long inquiryId, String mediaType, String sourceSha256, byte[] photo) {
        this.inquiryId = inquiryId;
        this.mediaType = mediaType;
        this.sourceSha256 = sourceSha256;
        this.photo = photo;
    }
}
