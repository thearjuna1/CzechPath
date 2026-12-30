-- The product owner confirmed on 30 December 2026 that the C1 and C2 lessons were reviewed and approved,
-- so the "early preview" note added by V25 is removed.
UPDATE course_translations t JOIN courses c ON c.id = t.course_id
   SET t.description = REPLACE(REPLACE(t.description,
       ' Early preview: not yet reviewed by a native Czech speaker.', ''),
       ' प्रारंभिक संस्करण: किसी मूल चेक भाषी ने अभी इसकी समीक्षा नहीं की है।', '')
 WHERE c.slug IN ('c1-advanced-czech', 'c2-mastery-czech');

-- Lets partial refunds be added up.
ALTER TABLE payment_orders
    ADD COLUMN charged_minor BIGINT NULL,
    ADD COLUMN refunded_minor BIGINT NOT NULL DEFAULT 0;
