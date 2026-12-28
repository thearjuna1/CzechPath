-- Choices and accepted answers that differ by teaching language.
ALTER TABLE lesson_exercise_translations
    ADD COLUMN options_json JSON NULL,
    ADD COLUMN expected_answers_json JSON NULL;

UPDATE lesson_exercise_translations t
JOIN lesson_exercises e ON e.id=t.exercise_id
JOIN lessons l ON l.id=e.lesson_id
SET t.options_json=JSON_OBJECT('Ahoj','नमस्ते (अनौपचारिक)','Děkuji','धन्यवाद','Prosím','कृपया')
WHERE l.slug='hello-and-polite-words' AND e.exercise_type='WORD_MATCHING' AND t.language_code='hi';

UPDATE lesson_exercise_translations t
JOIN lesson_exercises e ON e.id=t.exercise_id
JOIN lessons l ON l.id=e.lesson_id
SET t.options_json=JSON_ARRAY('नमस्ते','कृपया','अलविदा'),
    t.expected_answers_json=JSON_ARRAY('कृपया')
WHERE l.slug='hello-and-polite-words' AND e.exercise_type='VOCABULARY_RECALL' AND t.language_code='hi';
