CREATE TABLE support_faq_draft (
    id BIGINT PRIMARY KEY,
    revision BIGINT NOT NULL,
    catalog_revision VARCHAR(64),
    items_json TEXT,
    CONSTRAINT ck_support_faq_draft_singleton CHECK (id = 1),
    CONSTRAINT ck_support_faq_draft_content CHECK (
        (catalog_revision IS NULL AND items_json IS NULL)
        OR (catalog_revision IS NOT NULL AND items_json IS NOT NULL)
    )
);

INSERT INTO support_faq_draft (id, revision) VALUES (1, 0);
