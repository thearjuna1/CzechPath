INSERT INTO courses (slug, cefr_code, sort_order, published) VALUES
('a0-first-steps','A0',0,TRUE),
('a1-everyday-czech','A1',1,TRUE),
('a2-growing-confidence','A2',2,TRUE),
('b1-independent-czech','B1',3,TRUE),
('b2-confident-czech','B2',4,TRUE);

INSERT INTO course_translations (course_id, language_code, title, description) VALUES
((SELECT id FROM courses WHERE slug='a0-first-steps'),'en','A0 - First Steps','Learn essential greetings, polite phrases and the Czech alphabet at an introductory level.'),
((SELECT id FROM courses WHERE slug='a0-first-steps'),'hi','A0 - पहली बातें','साधारण अभिवादन, विनम्र वाक्यांश और चेक वर्णमाला सीखें।'),
((SELECT id FROM courses WHERE slug='a1-everyday-czech'),'en','A1 - Everyday Czech','Build basic sentences for introductions, shopping and simple daily situations.'),
((SELECT id FROM courses WHERE slug='a1-everyday-czech'),'hi','A1 - रोज़मर्रा की चेक','परिचय, खरीदारी और रोज़मर्रा की सरल परिस्थितियों के लिए वाक्य बनाना सीखें।'),
((SELECT id FROM courses WHERE slug='a2-growing-confidence'),'en','A2 - Growing Confidence','Develop practical language for travel, plans and routine conversations.'),
((SELECT id FROM courses WHERE slug='a2-growing-confidence'),'hi','A2 - बढ़ता आत्मविश्वास','यात्रा, योजनाओं और सामान्य बातचीत के लिए उपयोगी भाषा सीखें।'),
((SELECT id FROM courses WHERE slug='b1-independent-czech'),'en','B1 - Independent Czech','Use Czech independently in familiar work, study and social situations.'),
((SELECT id FROM courses WHERE slug='b1-independent-czech'),'hi','B1 - स्वतंत्र चेक','काम, पढ़ाई और सामाजिक परिस्थितियों में स्वतंत्र रूप से चेक बोलें।'),
((SELECT id FROM courses WHERE slug='b2-confident-czech'),'en','B2 - Confident Czech','Understand detailed arguments and communicate clearly in complex situations.'),
((SELECT id FROM courses WHERE slug='b2-confident-czech'),'hi','B2 - आत्मविश्वासी चेक','जटिल विषयों को समझें और विस्तृत रूप से स्पष्ट चेक संवाद करें।');

INSERT INTO units (course_id, slug, sort_order, published)
SELECT id, 'foundations', 0, TRUE FROM courses WHERE slug='a0-first-steps';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'en','Foundations','Your first useful Czech words and phrases.'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a0-first-steps';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'hi','आधार','आपके पहले उपयोगी चेक शब्द और वाक्य।'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a0-first-steps';

INSERT INTO units (course_id, slug, sort_order, published)
SELECT id, 'daily-life', 0, TRUE FROM courses WHERE slug='a1-everyday-czech';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'en','Daily Life','Meet people and handle everyday situations.'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a1-everyday-czech';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'hi','दैनिक जीवन','लोगों से मिलें और रोज़मर्रा की स्थितियों को समझें।'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a1-everyday-czech';

INSERT INTO units (course_id, slug, sort_order, published)
SELECT id, 'practical-travel', 0, TRUE FROM courses WHERE slug='a2-growing-confidence';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'en','Practical Travel','Ask for directions and make simple plans.'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a2-growing-confidence';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'hi','व्यावहारिक यात्रा','दिशा पूछें और सरल योजनाएँ बनाएँ।'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a2-growing-confidence';

INSERT INTO units (course_id, slug, sort_order, published)
SELECT id, 'work-and-study', 0, TRUE FROM courses WHERE slug='b1-independent-czech';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'en','Work and Study','Communicate in familiar professional and academic situations.'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b1-independent-czech';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'hi','काम और पढ़ाई','परिचित पेशेवर और शैक्षणिक स्थितियों में संवाद करें।'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b1-independent-czech';

INSERT INTO units (course_id, slug, sort_order, published)
SELECT id, 'complex-conversation', 0, TRUE FROM courses WHERE slug='b2-confident-czech';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'en','Complex Conversation','Discuss opinions, reasons and detailed experiences.'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b2-confident-czech';
INSERT INTO unit_translations (unit_id,language_code,title,description)
SELECT u.id,'hi','जटिल संवाद','राय, कारण और विस्तृत अनुभवों पर चर्चा करें।'
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b2-confident-czech';

INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'hello-and-polite-words',0,TRUE,TRUE,8
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a0-first-steps';
INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'introducing-yourself',1,FALSE,TRUE,10
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a0-first-steps';

INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'meeting-a-person',0,FALSE,TRUE,10
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a1-everyday-czech';
INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'asking-for-a-price',1,FALSE,TRUE,12
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a1-everyday-czech';

INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'finding-the-way',0,FALSE,TRUE,12
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a2-growing-confidence';
INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'making-a-plan',1,FALSE,TRUE,12
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='a2-growing-confidence';

INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'talking-about-work',0,FALSE,TRUE,15
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b1-independent-czech';
INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'giving-a-clear-opinion',1,FALSE,TRUE,15
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b1-independent-czech';

INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'expressing-arguments',0,FALSE,TRUE,18
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b2-confident-czech';
INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes)
SELECT u.id,'structured-presentation',1,FALSE,TRUE,20
FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug='b2-confident-czech';

INSERT INTO lesson_translations (lesson_id,language_code,title,objective,summary)
SELECT l.id,'en','Hello and polite words','Recognise and use three basic greetings and one polite phrase.',
'Learn Ahoj, Dobrý den, Nashledanou and Prosím with accurate Czech diacritics.'
FROM lessons l WHERE l.slug='hello-and-polite-words';
INSERT INTO lesson_translations (lesson_id,language_code,title,objective,summary)
SELECT l.id,'hi','नमस्कार और विनम्र शब्द','तीन मूल अभिवादन और एक विनम्र वाक्यांश पहचानें और उपयोग करें।',
'सही चेक डायाक्रिटिक्स के साथ Ahoj, Dobrý den, Nashledanou और Prosím सीखें।'
FROM lessons l WHERE l.slug='hello-and-polite-words';

INSERT INTO lesson_translations (lesson_id,language_code,title,objective,summary)
SELECT l.id,'en','Introducing yourself','Give your name and ask someone for theirs.',
'Practice basic present-tense self-introduction with Jmenuji se.'
FROM lessons l WHERE l.slug='introducing-yourself';
INSERT INTO lesson_translations (lesson_id,language_code,title,objective,summary)
SELECT l.id,'hi','अपना परिचय दें','अपना नाम बताएं और दूसरे व्यक्ति से उसका नाम पूछें।',
'Jmenuji se के साथ सरल वर्तमान काल में अपना परिचय अभ्यास करें।'
FROM lessons l WHERE l.slug='introducing-yourself';

INSERT INTO lesson_translations (lesson_id,language_code,title,objective,summary)
SELECT l.id, t.language_code, t.title, t.objective, t.summary
FROM (SELECT 'meeting-a-person' slug,'en' language_code,'Meeting a person' title,'Use basic questions and answers when meeting a person.' objective,'Practice Jak se máš and familiar greetings.' summary
      UNION ALL SELECT 'meeting-a-person','hi','किसी व्यक्ति से मिलना','किसी व्यक्ति से मिलने पर सरल प्रश्न और उत्तर दें।','Jak se máš और परिचित अभिवादनों का अभ्यास करें।'
      UNION ALL SELECT 'asking-for-a-price','en','Asking for a price','Ask how much something costs.' ,'Use Kolik stojí with practical shopping nouns.'
      UNION ALL SELECT 'asking-for-a-price','hi','कीमत पूछना','किसी वस्तु की कीमत पूछें।','खरीदारी के शब्दों के साथ Kolik stojí का अभ्यास करें।'
      UNION ALL SELECT 'finding-the-way','en','Finding the way','Ask for and understand a simple direction.' ,'Use left, right and straightforward Czech phrases.'
      UNION ALL SELECT 'finding-the-way','hi','रास्ता पता करना','सरल दिशा पूछें और समझें।','बाएँ, दाएँ और सीधे जाने वाले चेक वाक्य सीखें।'
      UNION ALL SELECT 'making-a-plan','en','Making a plan','Arrange a simple meeting time.' ,'Use Jdeme and time expressions in a short plan.'
      UNION ALL SELECT 'making-a-plan','hi','योजना बनाना','सरल मुलाक़ात का समय तय करें।','संक्षिप्त योजना में Jdeme और समय के शब्द इस्तेमाल करें।'
      UNION ALL SELECT 'talking-about-work','en','Talking about work','Describe a job and ask about someone’s occupation.' ,'Talk about work in familiar professional situations.'
      UNION ALL SELECT 'talking-about-work','hi','काम के बारे में','अपना काम बताएँ और दूसरे का पेशा पूछें।','परिचित पेशेवर स्थितियों में काम की बात करें।'
      UNION ALL SELECT 'giving-a-clear-opinion','en','Giving a clear opinion','State an opinion and provide one reason.' ,'Use Myslím si and Protože in a short argument.'
      UNION ALL SELECT 'giving-a-clear-opinion','hi','स्पष्ट राय देना','राय बताएँ और एक कारण दें।','संक्षिप्त तर्क में Myslím si और Protože उपयोग करें।'
      UNION ALL SELECT 'expressing-arguments','en','Expressing arguments','Present support and a counterpoint.' ,'Organise reasons and contrast points explicitly.'
      UNION ALL SELECT 'expressing-arguments','hi','तर्क व्यक्त करना','समर्थन और विरोधी बात प्रस्तुत करें।','कारणों और विपरीत बिंदुओं को स्पष्ट रूप से व्यवस्थित करें।'
      UNION ALL SELECT 'structured-presentation','en','Structured presentation','Organise a detailed topic into an introduction, main part and conclusion.' ,'Build a clear B2-style spoken or written presentation.'
      UNION ALL SELECT 'structured-presentation','hi','संरचित प्रस्तुति','विषय को भूमिका, मुख्य भाग और निष्कर्ष में व्यवस्थित करें।','स्पष्ट B2 स्तर की मौखिक या लिखित प्रस्तुति बनाएँ।') t
JOIN lessons l ON l.slug=t.slug;

INSERT INTO vocabulary (lesson_id,czech_text,pronunciation,czech_example,sort_order)
SELECT l.id,v.czech_text,v.pronunciation,v.czech_example,v.sort_order
FROM lessons l JOIN (
 SELECT 'hello-and-polite-words' slug,'Ahoj' czech_text,'AH-hoy' pronunciation,'Ahoj, Petře!' czech_example,0 sort_order
 UNION ALL SELECT 'hello-and-polite-words','Dobrý den','DOH-bree den','Dobrý den, paní Nováková!','1'
 UNION ALL SELECT 'hello-and-polite-words','Děkuji','DYEH-koo-yee','Děkuji za pomoc.','2'
 UNION ALL SELECT 'hello-and-polite-words','Prosím','PRO-seem','Prosím, pomozte mi.','3'
) v ON v.slug=l.slug;

INSERT INTO vocabulary_translations (vocabulary_id,language_code,primary_text,secondary_text)
SELECT v.id,t.language_code,t.primary_text,t.secondary_text
FROM vocabulary v JOIN (
 SELECT 'Ahoj' czech_text,'en' language_code,'Hello / Hi' primary_text,'Informal greeting' secondary_text
 UNION ALL SELECT 'Ahoj','hi','नमस्ते','अनौपचारिक अभिवादन'
 UNION ALL SELECT 'Dobrý den','en','Good day','Formal greeting'
 UNION ALL SELECT 'Dobrý den','hi','नमस्कार','औपचारिक अभिवादन'
 UNION ALL SELECT 'Děkuji','en','Thank you','Use for thanks'
 UNION ALL SELECT 'Děkuji','hi','धन्यवाद','धन्यवाद देने के लिए'
 UNION ALL SELECT 'Prosím','en','Please / You are welcome','Polite response'
 UNION ALL SELECT 'Prosím','hi','कृपया / आपका स्वागत है','विनम्र उत्तर'
) t ON t.czech_text=v.czech_text;

INSERT INTO lesson_sections (lesson_id,section_type,sort_order)
SELECT l.id,'OVERVIEW',0 FROM lessons l WHERE l.slug='hello-and-polite-words';
INSERT INTO lesson_sections (lesson_id,section_type,sort_order)
SELECT l.id,'VOCABULARY',1 FROM lessons l WHERE l.slug='hello-and-polite-words';
INSERT INTO lesson_sections (lesson_id,section_type,sort_order)
SELECT l.id,'GRAMMAR',2 FROM lessons l WHERE l.slug='hello-and-polite-words';
INSERT INTO lesson_section_translations (section_id,language_code,title,body)
SELECT s.id,'en','Lesson overview','Use Czech greetings with the right level of formality: Ahoj is informal, while Dobrý den is formal.'
FROM lesson_sections s JOIN lessons l ON l.id=s.lesson_id WHERE l.slug='hello-and-polite-words' AND s.sort_order=0;
INSERT INTO lesson_section_translations (section_id,language_code,title,body)
SELECT s.id,'hi','पाठ सारांश','औपचारिकता के अनुसार अभिवादन चुनें: Ahoj अनौपचारिक है, जबकि Dobrý den औपचारिक है।'
FROM lesson_sections s JOIN lessons l ON l.id=s.lesson_id WHERE l.slug='hello-and-polite-words' AND s.sort_order=0;
INSERT INTO lesson_section_translations (section_id,language_code,title,body)
SELECT s.id,'en','Useful words','Děkuji means thank you. Prosím can mean please, and it is also used to answer thanks.'
FROM lesson_sections s JOIN lessons l ON l.id=s.lesson_id WHERE l.slug='hello-and-polite-words' AND s.sort_order=1;
INSERT INTO lesson_section_translations (section_id,language_code,title,body)
SELECT s.id,'hi','उपयोगी शब्द','Děkuji का अर्थ है धन्यवाद। Prosím का अर्थ कृपया हो सकता है और धन्यवाद के उत्तर में भी प्रयुक्त होता है।'
FROM lesson_sections s JOIN lessons l ON l.id=s.lesson_id WHERE l.slug='hello-and-polite-words' AND s.sort_order=1;
INSERT INTO lesson_section_translations (section_id,language_code,title,body)
SELECT s.id,'en','Politeness pattern','A complete short exchange is: Dobrý den. — Dobrý den. Děkuji. — Prosím.'
FROM lesson_sections s JOIN lessons l ON l.id=s.lesson_id WHERE l.slug='hello-and-polite-words' AND s.sort_order=2;
INSERT INTO lesson_section_translations (section_id,language_code,title,body)
SELECT s.id,'hi','विनम्रता का ढाँचा','छोटा संवाद: Dobrý den. — Dobrý den. Děkuji. — Prosím.'
FROM lesson_sections s JOIN lessons l ON l.id=s.lesson_id WHERE l.slug='hello-and-polite-words' AND s.sort_order=2;

INSERT INTO lesson_exercises (lesson_id,exercise_type,sort_order,prompt_czech,answer_czech,options_json)
SELECT l.id,'MULTIPLE_CHOICE',0,'Choose the formal Czech greeting.','Dobrý den',
JSON_ARRAY('Ahoj','Dobrý den','Nashledanou') FROM lessons l WHERE l.slug='hello-and-polite-words';
INSERT INTO lesson_exercise_translations (exercise_id,language_code,prompt_text,feedback_text)
SELECT e.id,'en','Which is the formal greeting?','Dobrý den is used in formal or unfamiliar situations.'
FROM lesson_exercises e JOIN lessons l ON l.id=e.lesson_id WHERE l.slug='hello-and-polite-words';
INSERT INTO lesson_exercise_translations (exercise_id,language_code,prompt_text,feedback_text)
SELECT e.id,'hi','औपचारिक अभिवादन कौन सा है?','Dobrý den औपचारिक या अपरिचित परिस्थितियों में प्रयोग होता है।'
FROM lesson_exercises e JOIN lessons l ON l.id=e.lesson_id WHERE l.slug='hello-and-polite-words';
