CREATE TABLE exercise_attempts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    exercise_id BIGINT NOT NULL,
    submitted_answer TEXT NOT NULL,
    is_correct BOOLEAN NOT NULL,
    score_percent TINYINT NOT NULL,
    mistake_count SMALLINT NOT NULL DEFAULT 0,
    attempted_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_exercise_attempt_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_exercise_attempt_exercise FOREIGN KEY (exercise_id) REFERENCES lesson_exercises (id) ON DELETE CASCADE,
    INDEX ix_exercise_attempt_user (user_id),
    INDEX ix_exercise_attempt_exercise (exercise_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE exercise_mistakes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    attempt_id BIGINT NOT NULL,
    submitted_value VARCHAR(500) NULL,
    expected_value VARCHAR(500) NULL,
    mistake_type VARCHAR(32) NOT NULL,
    explanation TEXT NULL,
    CONSTRAINT fk_exercise_mistake_attempt FOREIGN KEY (attempt_id) REFERENCES exercise_attempts (id) ON DELETE CASCADE,
    INDEX ix_exercise_mistake_attempt (attempt_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET @lesson_id = (SELECT id FROM lessons WHERE slug='hello-and-polite-words');

INSERT INTO lesson_exercises
(lesson_id, exercise_type, sort_order, prompt_czech, answer_czech, options_json)
VALUES
(@lesson_id,'MULTIPLE_CHOICE',1,'Choose the formal Czech greeting.','Dobrý den',
 JSON_ARRAY('Ahoj','Dobrý den','Nashledanou')),
(@lesson_id,'TRANSLATION',2,'Translate “Thank you” into Czech.','Děkuji',
 JSON_ARRAY()),
(@lesson_id,'FILL_IN_THE_BLANKS',3,'Prosím ___ mi.','pomozte',
 JSON_ARRAY('pomozte','běž','děkuji')),
(@lesson_id,'WORD_MATCHING',4,'Match the Czech word to its English meaning.','',
 JSON_OBJECT('Ahoj','Hello','Děkuji','Thank you','Prosím','Please')),
(@lesson_id,'SENTENCE_ORDERING',5,'Put the sentence in the correct order.','Dobrý den',
 JSON_ARRAY('Dobrý','den')),
(@lesson_id,'LISTENING_COMPREHENSION',6,'Listen and choose what you heard.','Ahoj',
 JSON_ARRAY('Ahoj','Dobrý den','Nashledanou')),
(@lesson_id,'CORRECT_SPELLING',7,'Correct the spelling: Dekuji','Děkuji',
 JSON_ARRAY()),
(@lesson_id,'VOCABULARY_RECALL',8,'What does “Prosím” mean?','Please',
 JSON_ARRAY('Hello','Please','Goodbye')),
(@lesson_id,'GRAMMAR_CORRECTION',9,'Correct the missing diacritic: Děkuji za pomoz.','pomoc',
 JSON_ARRAY()),
(@lesson_id,'SENTENCE_CONSTRUCTION',10,'Build “Good day” in Czech.','Dobrý den',
 JSON_ARRAY('Dobrý','den','Ahoj')),
(@lesson_id,'READING_COMPREHENSION',11,'What greeting is used in a formal situation?','Dobrý den',
 JSON_ARRAY('Ahoj','Dobrý den')),
(@lesson_id,'WRITING',12,'Write “Thank you” in Czech.','Děkuji',
 JSON_ARRAY()),
(@lesson_id,'SPEAKING',13,'Say “Dobrý den” aloud.','Dobrý den',
 JSON_ARRAY());

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='MULTIPLE_CHOICE' AND sort_order=1);
INSERT INTO lesson_exercise_translations (exercise_id,language_code,prompt_text,feedback_text)
VALUES (@exercise_id,'en','Which is the formal greeting?','Dobrý den is formal; Ahoj is informal.'),
       (@exercise_id,'hi','औपचारिक अभिवादन कौन सा है?','Dobrý den औपचारिक है; Ahoj अनौपचारिक है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='TRANSLATION' AND sort_order=2);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Translate “Thank you” into Czech.','The Czech word for thank you is Děkuji.'),(@exercise_id,'hi','“Thank you” का चेक अनुवाद करें।','धन्यवाद के लिए चेक शब्द Děkuji है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='FILL_IN_THE_BLANKS' AND sort_order=3);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Fill the blank: Prosím ___ mi.','Use pomozte to complete the request.'),(@exercise_id,'hi','रिक्त स्थान भरें: Prosím ___ mi।','अनुरोध पूरा करने के लिए pomozte लिखें।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='WORD_MATCHING' AND sort_order=4);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Match each Czech word with its English meaning.','Ahoj = Hello, Děkuji = Thank you, Prosím = Please.'),(@exercise_id,'hi','हर चेक शब्द को अर्थ से मिलाएँ।','Ahoj = नमस्ते, Děkuji = धन्यवाद, Prosím = कृपया।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='SENTENCE_ORDERING' AND sort_order=5);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Arrange the words into “Good day”.','Czech word order for this phrase is Dobrý den.'),(@exercise_id,'hi','शब्दों को “Good day” के लिए व्यवस्थित करें।','इस वाक्य का चेक क्रम Dobrý den है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='LISTENING_COMPREHENSION' AND sort_order=6);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Listen to the Czech greeting and choose it.','Use the browser audio control; the expected word is Ahoj.'),(@exercise_id,'hi','चेक अभिवादन सुनें और चुनें।','ब्राउज़र ऑडियो नियंत्रण इस्तेमाल करें; अपेक्षित शब्द Ahoj है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='CORRECT_SPELLING' AND sort_order=7);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Type the correctly diacritized spelling of “Thank you”.','Děkuji uses ě and therefore is different from Dekuji.'),(@exercise_id,'hi','“Thank you” की सही डायाक्रिटिक वर्तनी लिखें।','Děkuji में ě है, इसलिए Dekuji अलग है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='VOCABULARY_RECALL' AND sort_order=8);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Choose the meaning of Prosím.','Prosím can mean Please or You are welcome.'),(@exercise_id,'hi','Prosím का अर्थ चुनें।','Prosím का अर्थ कृपया या आपका स्वागत है हो सकता है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='GRAMMAR_CORRECTION' AND sort_order=9);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Replace the incorrect final word in “Děkuji za pomoz.”','The correct noun is pomoc: Děkuji za pomoc.'),(@exercise_id,'hi','“Děkuji za pomoz.” में गलत अंतिम शब्द बदलें।','सही शब्द pomoc है: Děkuji za pomoc।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='SENTENCE_CONSTRUCTION' AND sort_order=10);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Construct “Good day”.','Use both words Dobrý den.'),(@exercise_id,'hi','“Good day” बनाएँ।','दोनों शब्द Dobrý den लिखें।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='READING_COMPREHENSION' AND sort_order=11);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Read: “Dobrý den is formal.” Which greeting is formal?','Dobrý den is the formal greeting.'),(@exercise_id,'hi','पढ़ें: “Dobrý den औपचारिक है।” कौन सा अभिवादन औपचारिक है?','Dobrý den औपचारिक अभिवादन है।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='WRITING' AND sort_order=12);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Write “Thank you” in Czech.','Use the exact Czech spelling Děkuji.'),(@exercise_id,'hi','चेक में “Thank you” लिखें।','सही चेक वर्तनी Děkuji लिखें।');

SET @exercise_id = (SELECT id FROM lesson_exercises WHERE lesson_id=@lesson_id AND exercise_type='SPEAKING' AND sort_order=13);
INSERT INTO lesson_exercise_translations VALUES (@exercise_id,'en','Say “Dobrý den”.','Browser speech recognition provides text match only; no acoustic phoneme score is claimed.'),(@exercise_id,'hi','“Dobrý den” बोलें।','ब्राउज़र वाक् पहचान केवल पाठ मिलान करती है; किसी स्वर-ध्वनि स्कोर का दावा नहीं है।');
