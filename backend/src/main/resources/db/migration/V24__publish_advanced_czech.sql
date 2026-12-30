-- Publishes the C1 and C2 lessons drafted in V23, at the product owner's request (30 December 2026).
-- They have not been reviewed by a native Czech speaker.
UPDATE lessons SET published = TRUE WHERE slug IN (
    SELECT slug FROM (
        SELECT l.slug FROM lessons l
        JOIN units u ON u.id = l.unit_id
        JOIN courses c ON c.id = u.course_id
        WHERE c.slug IN ('c1-advanced-czech', 'c2-mastery-czech')
    ) AS advanced
);
UPDATE courses SET published = TRUE WHERE slug IN ('c1-advanced-czech', 'c2-mastery-czech');
