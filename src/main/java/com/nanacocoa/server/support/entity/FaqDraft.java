package com.nanacocoa.server.support.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "support_faq_draft")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class FaqDraft {
    public static final Long SHARED_ID = 1L;

    @Id
    private Long id;
    private long revision;
    @Column(length = 64)
    private String catalogRevision;
    @Column(columnDefinition = "TEXT")
    private String itemsJson;

    public void replace(String catalogRevision, String itemsJson) {
        this.catalogRevision = catalogRevision;
        this.itemsJson = itemsJson;
        revision++;
    }
}
