CREATE TABLE support_inquiry_attachments (
    inquiry_id BIGINT PRIMARY KEY,
    media_type VARCHAR(16) NOT NULL,
    source_sha256 VARCHAR(64) NOT NULL,
    photo MEDIUMBLOB NOT NULL,
    CONSTRAINT fk_support_attachment_inquiry FOREIGN KEY (inquiry_id) REFERENCES support_inquiries(id),
    CONSTRAINT ck_support_attachment_media_type CHECK (media_type IN ('image/jpeg', 'image/png'))
);
