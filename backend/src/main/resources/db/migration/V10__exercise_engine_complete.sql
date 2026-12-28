ALTER TABLE lesson_exercises
    ADD COLUMN expected_answers_json JSON NULL AFTER answer_czech,
    ADD COLUMN config_json JSON NULL AFTER options_json,
    ADD COLUMN ignore_diacritics BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN pass_threshold TINYINT NOT NULL DEFAULT 100,
    ADD COLUMN retry_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN instruction_scope VARCHAR(16) NOT NULL DEFAULT 'BOTH';

CREATE TABLE exercise_answer_attempts (
    attempt_id BIGINT NOT NULL,
    exercise_id BIGINT NOT NULL,
    answer_index SMALLINT NOT NULL DEFAULT 0,
    submitted_answer TEXT NULL,
    correct_answer TEXT NULL,
    is_correct BOOLEAN NOT NULL,
    score_percent TINYINT NOT NULL,
    PRIMARY KEY (attempt_id, answer_index),
    CONSTRAINT fk_answer_attempt_attempt FOREIGN KEY (attempt_id) REFERENCES exercise_attempts (id) ON DELETE CASCADE,
    CONSTRAINT fk_answer_attempt_exercise FOREIGN KEY (exercise_id) REFERENCES lesson_exercises (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET @lesson_id = (SELECT id FROM lessons WHERE slug='hello-and-polite-words');

-- Remove duplicate starter multiple-choice seed; keep the original Phase 3 exercise.
DELETE FROM lesson_exercise_translations
WHERE exercise_id IN (
    SELECT id FROM lesson_exercises
    WHERE lesson_id=@lesson_id AND exercise_type='MULTIPLE_CHOICE' AND sort_order=1
);
DELETE FROM lesson_exercises
WHERE lesson_id=@lesson_id AND exercise_type='MULTIPLE_CHOICE' AND sort_order=1;

UPDATE lesson_exercises SET sort_order=0 WHERE lesson_id=@lesson_id AND exercise_type='MULTIPLE_CHOICE';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Dobrý den','Dobry den'),
    config_json=JSON_OBJECT('choices',JSON_ARRAY('Ahoj','Dobrý den','Nashledanou'),'ignoreDiacritics',FALSE),
    ignore_diacritics=FALSE,
    pass_threshold=100
WHERE lesson_id=@lesson_id AND exercise_type='MULTIPLE_CHOICE';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Děkuji','Dekuju','děkuji'),
    config_json=JSON_OBJECT('ignoreDiacritics',FALSE),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='TRANSLATION';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('pomozte'),
    config_json=JSON_OBJECT('blankCount',1,'options',JSON_ARRAY('pomozte','běž','děkuji')),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='FILL_IN_THE_BLANKS';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Ahoj=Hello','Děkuji=Thank you','Prosím=Please'),
    config_json=JSON_OBJECT('pairs',JSON_OBJECT('Ahoj','Hello','Děkuji','Thank you','Prosím','Please')),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='WORD_MATCHING';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Dobrý den'),
    config_json=JSON_OBJECT('words',JSON_ARRAY('Dobrý','den')),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='SENTENCE_ORDERING';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Ahoj'),
    config_json=JSON_OBJECT('choices',JSON_ARRAY('Ahoj','Dobrý den','Nashledanou'),'speechText','Ahoj','audioFallback',TRUE),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='LISTENING_COMPREHENSION';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Děkuji'),
    config_json=JSON_OBJECT('ignoreDiacritics',FALSE,'displayCorrection',TRUE),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='CORRECT_SPELLING';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Please','You are welcome'),
    config_json=JSON_OBJECT('choices',JSON_ARRAY('Hello','Please','Goodbye','You are welcome')),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='VOCABULARY_RECALL';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('pomoc','pomoc.'),
    config_json=JSON_OBJECT('incorrectText','Děkuji za pomoz.'),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='GRAMMAR_CORRECTION';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Dobrý den'),
    config_json=JSON_OBJECT('words',JSON_ARRAY('Dobrý','den','Ahoj')),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='SENTENCE_CONSTRUCTION';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Dobrý den'),
    config_json=JSON_OBJECT('choices',JSON_ARRAY('Ahoj','Dobrý den'),'passage','Dobrý den is a formal greeting.'),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='READING_COMPREHENSION';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Děkuji','Dekuji'),
    config_json=JSON_OBJECT('ignoreDiacritics',FALSE,'subjective',FALSE,'minimumLength',6),
    ignore_diacritics=FALSE
WHERE lesson_id=@lesson_id AND exercise_type='WRITING';

UPDATE lesson_exercises SET
    expected_answers_json=JSON_ARRAY('Dobrý den','Dobry den'),
    config_json=JSON_OBJECT('recognitionLocale','cs-CZ','ignoreDiacritics',TRUE,'typedFallback',TRUE),
    ignore_diacritics=TRUE
WHERE lesson_id=@lesson_id AND exercise_type='SPEAKING';

-- Explicitly repair Czech and Hindi text using the migration connection's
-- utf8mb4 character set. These updates also eliminate any mojibake from V8/V9.
UPDATE vocabulary SET czech_text='Děkuji' WHERE czech_text IN ('Děkuji','D?kuji','DÄkuji','DÄuji');
UPDATE vocabulary SET czech_text='Dobrý den' WHERE czech_text IN ('Dobrý den','DobrÃ½ den');
UPDATE vocabulary SET czech_text='Prosím' WHERE czech_text IN ('Prosím','ProsÃ­m');

UPDATE vocabulary_translations vt JOIN vocabulary v ON v.id=vt.vocabulary_id
SET vt.primary_text='Thank you', vt.secondary_text='Use for thanks'
WHERE v.czech_text='Děkuji' AND vt.language_code='en';
UPDATE vocabulary_translations vt JOIN vocabulary v ON v.id=vt.vocabulary_id
SET vt.primary_text='धन्यवाद', vt.secondary_text='धन्यवाद देने के लिए'
WHERE v.czech_text='Děkuji' AND vt.language_code='hi';

UPDATE vocabulary_translations vt JOIN vocabulary v ON v.id=vt.vocabulary_id
SET vt.primary_text='Good day', vt.secondary_text='Formal greeting'
WHERE v.czech_text='Dobrý den' AND vt.language_code='en';
UPDATE vocabulary_translations vt JOIN vocabulary v ON v.id=vt.vocabulary_id
SET vt.primary_text='नमस्कार', vt.secondary_text='औपचारिक अभिवादन'
WHERE v.czech_text='Dobrý den' AND vt.language_code='hi';

UPDATE vocabulary_translations vt JOIN vocabulary v ON v.id=vt.vocabulary_id
SET vt.primary_text='Please / You are welcome', vt.secondary_text='Polite response'
WHERE v.czech_text='Prosím' AND vt.language_code='en';
UPDATE vocabulary_translations vt JOIN vocabulary v ON v.id=vt.vocabulary_id
SET vt.primary_text='कृपया / आपका स्वागत है', vt.secondary_text='विनम्र उत्तर'
WHERE v.czech_text='Prosím' AND vt.language_code='hi';

UPDATE lesson_exercises SET answer_czech='Děkuji'
WHERE lesson_id=@lesson_id AND exercise_type IN ('TRANSLATION','CORRECT_SPELLING','WRITING');
UPDATE lesson_exercises SET answer_czech='Dobrý den'
WHERE lesson_id=@lesson_id AND exercise_type IN ('SENTENCE_ORDERING','SENTENCE_CONSTRUCTION','READING_COMPREHENSION');

UPDATE lesson_exercises SET prompt_czech='Ahoj'
WHERE lesson_id=@lesson_id AND exercise_type='LISTENING_COMPREHENSION';
UPDATE lesson_exercises SET prompt_czech='Dobrý den'
WHERE lesson_id=@lesson_id AND exercise_type='SPEAKING';

UPDATE lesson_exercise_translations t JOIN lesson_exercises e ON e.id=t.exercise_id
SET t.prompt_text=
  CASE e.exercise_type
    WHEN 'MULTIPLE_CHOICE' THEN 'Which is the formal greeting?'
    WHEN 'TRANSLATION' THEN 'Translate “Thank you” into Czech.'
    WHEN 'FILL_IN_THE_BLANKS' THEN 'Fill the blank: Prosím ___ mi.'
    WHEN 'WORD_MATCHING' THEN 'Match each Czech word with its English meaning.'
    WHEN 'SENTENCE_ORDERING' THEN 'Arrange the words into “Good day”.'
    WHEN 'LISTENING_COMPREHENSION' THEN 'Listen to the Czech greeting and choose it.'
    WHEN 'CORRECT_SPELLING' THEN 'Type the correctly diacritized spelling of “Thank you”.'
    WHEN 'VOCABULARY_RECALL' THEN 'Choose the meaning of Prosím.'
    WHEN 'GRAMMAR_CORRECTION' THEN 'Replace the incorrect final word in “Děkuji za pomoz.”'
    WHEN 'SENTENCE_CONSTRUCTION' THEN 'Construct “Good day”.'
    WHEN 'READING_COMPREHENSION' THEN 'Which greeting is formal in the passage?'
    WHEN 'WRITING' THEN 'Write “Thank you” in Czech.'
    WHEN 'SPEAKING' THEN 'Say “Dobrý den”.'
  END,
  t.feedback_text=
  CASE e.exercise_type
    WHEN 'MULTIPLE_CHOICE' THEN 'Dobrý den is formal; Ahoj is informal.'
    WHEN 'TRANSLATION' THEN 'The Czech word for thank you is Děkuji.'
    WHEN 'FILL_IN_THE_BLANKS' THEN 'Use pomozte to complete the request.'
    WHEN 'WORD_MATCHING' THEN 'Ahoj = Hello, Děkuji = Thank you, Prosím = Please.'
    WHEN 'SENTENCE_ORDERING' THEN 'Czech word order for this phrase is Dobrý den.'
    WHEN 'LISTENING_COMPREHENSION' THEN 'The Czech greeting is Ahoj.'
    WHEN 'CORRECT_SPELLING' THEN 'Děkuji uses ě and is different from Dekuji.'
    WHEN 'VOCABULARY_RECALL' THEN 'Prosím can mean Please or You are welcome.'
    WHEN 'GRAMMAR_CORRECTION' THEN 'The correct noun is pomoc: Děkuji za pomoc.'
    WHEN 'SENTENCE_CONSTRUCTION' THEN 'Use both words Dobrý den.'
    WHEN 'READING_COMPREHENSION' THEN 'Dobrý den is the formal greeting.'
    WHEN 'WRITING' THEN 'Use the exact Czech spelling Děkuji.'
    WHEN 'SPEAKING' THEN 'This is a text-match exercise only; no acoustic score is claimed.'
  END
WHERE e.lesson_id=@lesson_id AND t.language_code='en';

UPDATE lesson_exercise_translations t JOIN lesson_exercises e ON e.id=t.exercise_id
SET t.prompt_text=
  CASE e.exercise_type
    WHEN 'MULTIPLE_CHOICE' THEN 'औपचारिक अभिवादन कौन सा है?'
    WHEN 'TRANSLATION' THEN '“Thank you” का चेक अनुवाद करें।'
    WHEN 'FILL_IN_THE_BLANKS' THEN 'रिक्त स्थान भरें: Prosím ___ mi।'
    WHEN 'WORD_MATCHING' THEN 'हर चेक शब्द को अर्थ से मिलाएँ।'
    WHEN 'SENTENCE_ORDERING' THEN 'शब्दों को “Good day” के लिए व्यवस्थित करें।'
    WHEN 'LISTENING_COMPREHENSION' THEN 'चेक अभिवादन सुनें और उसे चुनें।'
    WHEN 'CORRECT_SPELLING' THEN '“Thank you” की सही डायाक्रिटिक वर्तनी लिखें।'
    WHEN 'VOCABULARY_RECALL' THEN 'Prosím का अर्थ चुनें।'
    WHEN 'GRAMMAR_CORRECTION' THEN '“Děkuji za pomoz.” में गलत अंतिम शब्द बदलें।'
    WHEN 'SENTENCE_CONSTRUCTION' THEN '“Good day” बनाएँ।'
    WHEN 'READING_COMPREHENSION' THEN 'कौन सा अभिवादन औपचारिक है?'
    WHEN 'WRITING' THEN 'चेक में “Thank you” लिखें।'
    WHEN 'SPEAKING' THEN '“Dobrý den” बोलें।'
  END,
  t.feedback_text=
  CASE e.exercise_type
    WHEN 'MULTIPLE_CHOICE' THEN 'Dobrý den औपचारिक है; Ahoj अनौपचारिक है।'
    WHEN 'TRANSLATION' THEN 'धन्यवाद के लिए चेक शब्द Děkuji है।'
    WHEN 'FILL_IN_THE_BLANKS' THEN 'अनुरोध पूरा करने के लिए pomozte लिखें।'
    WHEN 'WORD_MATCHING' THEN 'Ahoj = नमस्ते, Děkuji = धन्यवाद, Prosím = कृपया।'
    WHEN 'SENTENCE_ORDERING' THEN 'इस वाक्य का चेक क्रम Dobrý den है।'
    WHEN 'LISTENING_COMPREHENSION' THEN 'चेक अभिवादन Ahoj है।'
    WHEN 'CORRECT_SPELLING' THEN 'Děkuji में ě है, इसलिए Dekuji अलग है।'
    WHEN 'VOCABULARY_RECALL' THEN 'Prosím का अर्थ कृपया या आपका स्वागत है हो सकता है।'
    WHEN 'GRAMMAR_CORRECTION' THEN 'सही शब्द pomoc है: Děkuji za pomoc।'
    WHEN 'SENTENCE_CONSTRUCTION' THEN 'दोनों शब्द Dobrý den लिखें।'
    WHEN 'READING_COMPREHENSION' THEN 'Dobrý den औपचारिक अभिवादन है।'
    WHEN 'WRITING' THEN 'सही चेक वर्तनी Děkuji लिखें।'
    WHEN 'SPEAKING' THEN 'यह केवल पाठ मिलान है; कोई ध्वनि या उच्चारण स्कोर नहीं है।'
  END
WHERE e.lesson_id=@lesson_id AND t.language_code='hi';
