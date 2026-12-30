"""Turns content_*.py into the V16 Flyway migration. Run: python3 build.py > V16.sql, or python3 build.py content_c > V21.sql"""
import importlib
import json
import sys

second_set = len(sys.argv) > 1
module = importlib.import_module(sys.argv[1] if second_set else 'content_b')
L = module.L
# Draft sets bring their own courses and stay hidden until an administrator publishes them.
COURSES = getattr(module, 'COURSES', [])
PUBLISHED = 'TRUE' if getattr(module, 'PUBLISHED', True) else 'FALSE'

HI = {'Four':'चार','Ten':'दस','Cheap':'सस्ता','Fresh':'ताज़ा','Never':'कभी नहीं','Maybe later':'शायद बाद में',
      'Appointment':'मुलाक़ात का समय','Medicine':'दवा','Advantage':'लाभ','Reason':'कारण','Evidence':'प्रमाण',
      'Solution':'समाधान','Receipt':'रसीद','Discount':'छूट',
      'Tea':'चाय','Sugar':'चीनी','Monday':'सोमवार','Sunday':'रविवार','To cook':'खाना पकाना','To return':'लौटना',
      'Ticket':'टिकट','Platform':'प्लेटफ़ॉर्म','Yesterday':'बीता हुआ कल','Weekend':'सप्ताहांत','Signature':'हस्ताक्षर',
      'Form':'फ़ॉर्म',
      'Salary':'वेतन','Experience':'अनुभव','Compromise':'समझौता','Reasonable':'समझदारी भरा','Opinion':'राय','Critic':'आलोचक',
      'Landlord':'मकान-मालिक','Obliged':'बाध्य','To describe':'वर्णन करना','To rewrite':'दोबारा लिखना','Miracle':'चमत्कार','Reportedly, they say':'सुना है',
      'Time limit':'समय-सीमा','Application, request':'आवेदन','Publication':'प्रकाशन','Municipal assembly':'नगर परिषद',
      'So to speak':'यूँ कहें कि','Judging by':'के आधार पर अनुमान से','Nevertheless':'फिर भी','At the very least':'कम से कम','Rest':'आराम','Stress':'तनाव','Source':'स्रोत','Claim':'दावा','Meeting':'बैठक','Kind regards':'सादर'}
TYPES = dict(MC='MULTIPLE_CHOICE', TR='TRANSLATION', FB='FILL_IN_THE_BLANKS', WM='WORD_MATCHING',
             SO='SENTENCE_ORDERING', SC='SENTENCE_CONSTRUCTION', LC='LISTENING_COMPREHENSION',
             CS='CORRECT_SPELLING', VR='VOCABULARY_RECALL', GC='GRAMMAR_CORRECTION',
             RC='READING_COMPREHENSION', WR='WRITING', SP='SPEAKING')

def q(v):
    if v is None: return 'NULL'
    return "'" + str(v).replace('\\', '\\\\').replace("'", "''") + "'"
def j(v): return 'NULL' if v is None else q(json.dumps(v, ensure_ascii=False))

def exercise(lesson, spec):
    kind, a = spec[0], spec[1:]
    e = dict(type=TYPES[kind], cz='', answer='', expected=None, options=[], config=None, lax=False,
             hi_options=None, hi_expected=None)
    if kind == 'MC':
        cz, en, hi, choices, ans, fe, fh = a
        e.update(cz=cz, answer=ans, expected=[ans], options=sorted(choices))
    elif kind == 'TR':
        src_en, src_hi, answers, fe, fh = a
        en, hi = f'Translate into Czech: “{src_en}”', f'चेक में अनुवाद करें: “{src_hi}”'
        e.update(answer=answers[0], expected=answers)
    elif kind == 'FB':
        cz, ans, options, fe, fh = a
        en, hi = 'Fill in the blank.', 'खाली जगह भरें।'
        e.update(cz=cz, answer=ans, expected=[ans], options=options)
    elif kind == 'WM':
        words = [lesson['vocab'][i] for i in a[0]]
        en, hi = 'Match each Czech word with its meaning.', 'हर चेक शब्द को उसके अर्थ से मिलाएँ।'
        fe, fh = 'Review the vocabulary list above.', 'ऊपर की शब्दावली दोहराएँ।'
        pairs = {w[0]: w[3] for w in words}
        e.update(config={'pairs': pairs}, options=pairs, hi_options={w[0]: w[4] for w in words})
    elif kind in ('SO', 'SC'):
        if kind == 'SO': ans, en, hi, fe, fh = a; extra = []
        else: ans, distractor, en, hi, fe, fh = a; extra = [distractor]
        e.update(answer=ans, expected=[ans], options=ans.split() + extra)
    elif kind == 'LC':
        spoken, choices, fe, fh = a
        en, hi = 'Listen and choose what you heard.', 'सुनें और जो सुना वह चुनें।'
        e.update(cz=spoken, answer=spoken, expected=[spoken], options=sorted(choices))
    elif kind == 'CS':
        wrong, men, mhi, right, fe, fh = a
        en, hi = f'Type the correct Czech spelling ({men}).', f'सही चेक वर्तनी लिखें ({mhi})।'
        e.update(cz=wrong, answer=right, expected=[right])
    elif kind == 'GC':
        wrong, right, fe, fh = a
        en, hi = 'Correct the mistake and type the whole sentence.', 'गलती सुधारकर पूरा वाक्य लिखें।'
        e.update(cz=wrong, answer=right, expected=[right])
    elif kind == 'RC':
        passage, en, hi, en_c, hi_c, idx, fe, fh = a
        e.update(answer=en_c[idx], expected=[en_c[idx]], options=sorted(en_c),
                 config={'passage': passage}, hi_options=sorted(hi_c), hi_expected=[hi_c[idx]])
    elif kind == 'VR':
        word = lesson['vocab'][a[0]]
        en, hi = f'What does “{word[0]}” mean?', f'“{word[0]}” का अर्थ क्या है?'
        fe, fh = f'{word[0]} means “{word[3]}”.', f'{word[0]} का अर्थ है “{word[4]}”।'
        e.update(answer=word[3], expected=[word[3]], options=sorted([word[3], *a[1]]),
                 hi_options=sorted([word[4], *[HI[d] for d in a[1]]]), hi_expected=[word[4]])
    elif kind == 'WR':
        en, hi, answers, fe, fh = a
        e.update(answer=answers[0], expected=answers)
    elif kind == 'SP':
        phrase, en, hi = a
        fe = 'This compares the recognised text only. It does not score your accent.'
        fh = 'यह केवल पहचाने गए पाठ की तुलना करता है; उच्चारण का अंक नहीं देता।'
        e.update(cz=phrase, answer=phrase, expected=[phrase], lax=True)
    else:
        raise ValueError(kind)
    # authoring checks: every choice exercise must be answerable
    if kind in ('MC', 'FB', 'LC', 'RC', 'VR'):
        assert e['answer'] in e['options'], (lesson['slug'], spec)
    if e['hi_expected']:
        assert e['hi_expected'][0] in e['hi_options'], (lesson['slug'], spec)
    if kind == 'GC': assert a[0] != a[1], (lesson['slug'], spec)
    e['text'] = {'en': (en, fe, None, None), 'hi': (hi, fh, e['hi_options'], e['hi_expected'])}
    return e

out = ['-- Generated by tools/curriculum/build.py.'] if second_set else []
if not second_set:
    out += ['-- Generated by tools/curriculum/build.py. Starter A0-B2 content.',
           "-- The preview lesson stored English instructions in the Czech prompt column.",
           "UPDATE lesson_exercises e JOIN lessons l ON l.id=e.lesson_id SET e.prompt_czech=CASE e.exercise_type "
           "WHEN 'CORRECT_SPELLING' THEN 'Dekuji' WHEN 'GRAMMAR_CORRECTION' THEN 'Děkuji za pomoz' ELSE '' END "
           "WHERE l.slug='hello-and-polite-words' AND e.exercise_type IN "
           "('MULTIPLE_CHOICE','TRANSLATION','CORRECT_SPELLING','GRAMMAR_CORRECTION','WORD_MATCHING','VOCABULARY_RECALL','READING_COMPREHENSION','WRITING','SENTENCE_CONSTRUCTION');"]
for slug, level, order, en_t, hi_t, en_d, hi_d in COURSES:
    out.append(f"INSERT INTO courses (slug,cefr_code,sort_order,published,language_id) VALUES ({q(slug)},{q(level)},{order},{PUBLISHED},1);")
    out.append("SET @course=LAST_INSERT_ID();")
    out.append(f"INSERT INTO course_translations (course_id,language_code,title,description) VALUES (@course,'en',{q(en_t)},{q(en_d)}),(@course,'hi',{q(hi_t)},{q(hi_d)});")
    out.append(f"INSERT INTO units (course_id,slug,sort_order,published) VALUES (@course,{q(slug + '-unit-1')},0,TRUE);")
    out.append("SET @unit=LAST_INSERT_ID();")
    out.append(f"INSERT INTO unit_translations (unit_id,language_code,title,description) VALUES (@unit,'en',{q(en_t)},{q(en_d)}),(@unit,'hi',{q(hi_t)},{q(hi_d)});")
for lesson in L:
    slug = lesson['slug']
    if lesson.get('new'):
        course, order, minutes, en_t, hi_t, en_o, hi_o = lesson['new']
        out.append(f"INSERT INTO lessons (unit_id,slug,sort_order,is_preview,published,estimated_minutes) "
                   f"SELECT u.id,{q(slug)},{order},FALSE,{PUBLISHED},{minutes} FROM units u JOIN courses c ON c.id=u.course_id WHERE c.slug={q(course)};")
        for lang, title, objective in (('en', en_t, en_o), ('hi', hi_t, hi_o)):
            out.append(f"INSERT INTO lesson_translations (lesson_id,language_code,title,objective,summary) "
                       f"SELECT id,'{lang}',{q(title)},{q(objective)},NULL FROM lessons WHERE slug={q(slug)};")
    out.append(f"SET @lesson=(SELECT id FROM lessons WHERE slug={q(slug)});")
    for i, (kind, en_title, hi_title, en_body, hi_body) in enumerate(lesson['sections']):
        out.append(f"INSERT INTO lesson_sections (lesson_id,section_type,sort_order) VALUES (@lesson,{q(kind)},{i});")
        out.append("SET @section=LAST_INSERT_ID();")
        out.append(f"INSERT INTO lesson_section_translations (section_id,language_code,title,body) VALUES "
                   f"(@section,'en',{q(en_title)},{q(en_body)}),(@section,'hi',{q(hi_title)},{q(hi_body)});")
    for i, (cz, pron, example, en, hi) in enumerate(lesson['vocab']):
        out.append(f"INSERT INTO vocabulary (lesson_id,czech_text,pronunciation,czech_example,sort_order) VALUES (@lesson,{q(cz)},{q(pron)},{q(example)},{i});")
        out.append("SET @word=LAST_INSERT_ID();")
        out.append(f"INSERT INTO vocabulary_translations (vocabulary_id,language_code,primary_text) VALUES (@word,'en',{q(en)}),(@word,'hi',{q(hi)});")
    for i, spec in enumerate(lesson['ex']):
        e = exercise(lesson, spec)
        out.append("INSERT INTO lesson_exercises (lesson_id,exercise_type,sort_order,prompt_czech,answer_czech,expected_answers_json,options_json,config_json,ignore_diacritics) VALUES "
                   f"(@lesson,{q(e['type'])},{i},{q(e['cz'])},{q(e['answer'])},{j(e['expected'])},{j(e['options'])},{j(e['config'])},{'TRUE' if e['lax'] else 'FALSE'});")
        out.append("SET @exercise=LAST_INSERT_ID();")
        for lang, (prompt, feedback, options, expected) in e['text'].items():
            out.append("INSERT INTO lesson_exercise_translations (exercise_id,language_code,prompt_text,feedback_text,options_json,expected_answers_json) VALUES "
                       f"(@exercise,'{lang}',{q(prompt)},{q(feedback)},{j(options)},{j(expected)});")
print('\n'.join(out))
