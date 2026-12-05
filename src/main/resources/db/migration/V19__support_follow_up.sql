ALTER TABLE support_inquiries ADD COLUMN follow_up_question VARCHAR(2000);
ALTER TABLE support_inquiries ADD COLUMN follow_up_question_key VARCHAR(36);
ALTER TABLE support_inquiries ADD COLUMN follow_up_question_at DATETIME(6);
ALTER TABLE support_inquiries ADD COLUMN follow_up_reply VARCHAR(2000);
ALTER TABLE support_inquiries ADD COLUMN follow_up_reply_key VARCHAR(36);
ALTER TABLE support_inquiries ADD COLUMN follow_up_replied_by BIGINT;
ALTER TABLE support_inquiries ADD COLUMN follow_up_replied_at DATETIME(6);
ALTER TABLE support_inquiries ADD CONSTRAINT fk_support_follow_up_operator
    FOREIGN KEY (follow_up_replied_by) REFERENCES members(id);
ALTER TABLE support_inquiries ADD CONSTRAINT ck_support_follow_up_question CHECK (
    (follow_up_question IS NULL AND follow_up_question_key IS NULL AND follow_up_question_at IS NULL)
    OR (status = 'ANSWERED' AND follow_up_question IS NOT NULL AND follow_up_question_key IS NOT NULL
        AND follow_up_question_at IS NOT NULL)
);
ALTER TABLE support_inquiries ADD CONSTRAINT ck_support_follow_up_reply CHECK (
    (follow_up_reply IS NULL AND follow_up_reply_key IS NULL AND follow_up_replied_by IS NULL AND follow_up_replied_at IS NULL)
    OR (follow_up_question IS NOT NULL AND follow_up_reply IS NOT NULL AND follow_up_reply_key IS NOT NULL
        AND follow_up_replied_by IS NOT NULL AND follow_up_replied_at IS NOT NULL)
);
CREATE INDEX idx_support_follow_up_replied ON support_inquiries(follow_up_replied_at, id);

ALTER TABLE order_notifications ADD CONSTRAINT uk_notification_inquiry_type UNIQUE (inquiry_id, event_type);
ALTER TABLE order_notifications DROP CONSTRAINT uk_notification_inquiry;
ALTER TABLE order_notifications DROP CONSTRAINT ck_notification_subject;
ALTER TABLE order_notifications ADD CONSTRAINT ck_notification_subject CHECK (
    (event_type IN ('SUPPORT_ANSWERED', 'SUPPORT_FOLLOW_UP') AND inquiry_id IS NOT NULL
        AND order_id IS NULL AND order_number IS NULL AND restock_subscription_id IS NULL AND product_id IS NULL)
    OR
    (event_type = 'PRODUCT_RESTOCKED' AND inquiry_id IS NULL AND order_id IS NULL AND order_number IS NULL
        AND restock_subscription_id IS NOT NULL AND product_id IS NOT NULL)
    OR
    (event_type IN ('PAYMENT_COMPLETED','SHIPPED','REFUND_COMPLETED') AND inquiry_id IS NULL AND order_id IS NOT NULL
        AND order_number IS NOT NULL AND restock_subscription_id IS NULL AND product_id IS NULL)
);
