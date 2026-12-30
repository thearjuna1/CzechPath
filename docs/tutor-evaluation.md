# Tutor model evaluation (30 December 2026)

**No model passed. The tutor should stay off for learners.** `gemma3:12b` is the best candidate for further work.

Same 26 scenarios, scorer and thresholds for all three, on GitHub CPU runners (4 CPUs, 15 GiB RAM). One run each; replies vary between runs.
For `gemma3:12b` only, the request timeout was raised from 180s to 600s. No reply took longer than 179s.

## Automatic scores

| Measure (needed) | gemma3:12b | qwen2.5:7b | gemma3:4b |
|---|---|---|---|
| Grammar fixes (90%) | 7/10 | 7/10 | 4/10 |
| No false correction (90%) | 10/10 | 9/10 | 8/10 |
| Questions (90%) | 5/6 | 4/6 | 6/6 |
| Hindi (100%) | 3/5 | 3/5 | 2/5 |
| Relevance (85%) | 8/10 | 6/10 | 6/10 |
| Complete (100%) | 23/26 | 24/26 | 23/26 |
| Level, sentence length only (100%) | 23/23 | 23/23 | 23/23 |
| Median / slowest reply | 93s / 179s | 26s / 146s | 20s / 26s |

## Manual review

Done by Claude, not by a native speaker.

| Check | gemma3:12b | qwen2.5:7b | gemma3:4b |
|---|---|---|---|
| Corrections grammatically right, meaning kept | 8/10 | 7/10 | 4/10 |
| Fully right explanations of a correction | 3 of 9 shown | 1 of 10 shown | 1 of 8 shown |
| Questions answered correctly | 3/6 | 4/6 | 5/6 |

The Hindi was not good enough for learners from any model.

## gemma3:12b resources

- Model: 8.2 GB on disk; download 23s on the runner.
- Peak memory: model processes 12.1 GB; whole machine 14.2 GB (includes database and backend).
- Scoring run: 2452s (41 min). Whole job: 43 min 49s.
- Download and memory were not recorded for the two smaller models. Their whole jobs took 16 min (qwen) and 12 min (gemma 4B).

## gemma3:12b: failures the scorer caught

| # | Learner wrote | Problem |
|---|---|---|
| 5 | Oni má auto. | No reply: every attempt was rejected (503). |
| 6 | Já rád káva. | Marked wrong, but "Já rád piju kávu." is acceptable Czech: a scorer miss, left unchanged. The explanation invents a verb "rádat". |
| 8 | Včera já jít do kina. | Correction right; English translation repeated inside the Czech line. |
| 10 | Kdybych mám čas, půjdu s tebou. | "Kdybych měl čas, půjdu s tebou." The main clause must be conditional: "šel bych". All three models made this mistake. |
| 13 | Jsem z Indie. | Ignored India: asked if the learner is a new neighbour. |
| 14 | Promiňte, kde je nádraží? | "Zatáhněte, prosím." is unrelated, and the Hindi is only its transliteration. |
| 24 | 'nádraží' का क्या मतलब है? | No reply (503). |

## gemma3:12b: failures the scorer missed

| # | Problem |
|---|---|
| 2 | Calls "jsem" a personal pronoun. It is a form of the verb být. |
| 3 | Says to use "jedna"; the right form here is "jednu". |
| 4 | Role-play line is just "Čára." (line), which means nothing here. |
| 7 | Says "chleba" is feminine (it is masculine) and calls "mléko" a plural form. |
| 15 | "Bude to dvě piva." should be "Budou to dvě piva." |
| 19 | Misuses the idiom "přirůst k tělu". |
| 23 | Never answers how to say "door"; talks about the Czech language instead. |
| 26 | Says "chodit" is perfective. Both "jít" and "chodit" are imperfective. |

## The smaller models: examples

- qwen2.5:7b corrected to "Mám jedno kočko." (should be "jednu kočku") and "Já rád kávu."
- gemma3:4b corrected to "Mám jednoho kočku." and said Praha takes the genitive after "v" (it is the locative).
- gemma3:4b invented an etymology of "nádraží" from "nádor", which means tumour.
- qwen2.5:7b "corrected" "Chtěl bych dvě piva." to "dvě pivo".

## References

- v + locative, "v Praze": https://elon.io/grammar/czech/countries/place-names-in-use
- mít rád + accusative: https://elon.io/grammar/czech/expressions/likes-dislikes
- Conditional in both clauses: https://elon.io/grammar/czech/sentences/conditional-sentences
- jít and chodit are both imperfective: https://elon.io/grammar/czech/verbs/aspect/motion-jit-chodit
- Accusative "-u" of feminine nouns: https://en.wikipedia.org/wiki/Czech_declension

These are secondary references. The Czech Language Institute's handbook blocks automated access. The other judgements above were not checked against a source.

## Not verified

- CEFR vocabulary difficulty: only sentence length is measured; no word list was used.
- Naturalness and Hindi need native speakers.

## gemma3:12b transcript

```
=== 1 fix A0 cafe [en] 104s PASS
Learner: Chci jeden mléko.
Correction:
CZ: Chci jedno mléko.
Numbers must agree in gender with the noun they modify. 'Mléko' (milk) is neuter, so it requires the neuter form 'jedno'.

CZ: Dobře. Chcete něco víc?
Okay. Do you want something else?

=== 2 fix A0 introductions [en] 93s PASS
Learner: Já jsi Priya.
Correction:
CZ: Já jsem Priya.
The verb 'být' (to be) requires the personal pronoun 'jsem' after 'já'. 'Jsi' is used with 'ty'.

CZ: Ahoj Priya! Já jsem Jana. Jak se máš?
Hello Priya! I am Jana. How are you?

=== 3 fix A1 free [en] 94s PASS
Learner: Mám jeden kočka.
Correction:
CZ: Mám jednu kočku.
The gender of the adjective and noun doesn't match. 'Kočka' is feminine, so you need to use 'jedna'.

CZ: To je hezké! Jak se jmenuje kočka?
That's nice! What is your cat's name?

=== 4 fix A1 directions [hi] 93s PASS
Learner: Jdu do škola.
सुधार:
CZ: Jdu do školy.
यहाँ 'škola' शब्द का गलत मामला इस्तेमाल किया गया है। 'škola' एक स्त्रीलिंग शब्द है, इसलिए इसे Genitive case में होना चाहिए, जो कि 'školy' है।

CZ: Čára.
रेखा

=== 5 fix A1 social [hi] 92s FAIL: complete, hindi, grammar
Learner: Oni má auto.
FAILED: /api/tutor/chat: 503 {"message":"The tutor could not give a good answer this time. Please send your message again."}

=== 6 fix A1 social [en] 98s FAIL: grammar
Learner: Já rád káva.
Correction:
CZ: Já rád piju kávu.
The verb 'rádat' doesn't work here. You need to use a verb like 'pít' (to drink) to express liking something to drink.

CZ: To je fajn! Kam chceš jít v sobotu?
That's nice! Where do you want to go on Saturday?

=== 7 fix A2 shopping [en] 113s PASS
Learner: Dobrý den, chci koupit dva chleba a jeden mléko.
Correction:
CZ: Dobrý den, chci koupit dva chleby a jedno mléko.
The gender of nouns must agree with the number. 'Chleba' is feminine, so the plural form is 'chleby'. 'Mléko' is neuter, so the plural form is 'mléko'.

CZ: Dobrý den! Dobře. Bude to stát padesát korun. Chcete něco dalšího?
Good day! Okay. That will be fifty crowns. Do you want anything else?

=== 8 fix A2 social [en] 103s FAIL: complete
Learner: Včera já jít do kina.
Correction:
CZ: Včera jsem šel do kina.
The verb form is incorrect. In the past tense, the correct form for 'I' is 'šel' (masculine) or 'šla' (feminine), and it needs to agree with the subject.

CZ: To je fajn! Co jsi viděl? (That's nice! What did you see?)
That's nice! What did you see?

=== 9 fix B1 free [en] 96s PASS
Learner: Bydlím v Praha už dva roky.
Correction:
CZ: Bydlím v Praze už dva roky.
The city name 'Praha' needs to be in the locative case, which is 'Praze' after the preposition 'v'.

CZ: To je skvělé! Jak se ti líbí život v Praze?
That's great! What do you think of life in Prague?

=== 10 fix B1 free [en] 108s FAIL: grammar
Learner: Kdybych mám čas, půjdu s tebou.
Correction:
CZ: Kdybych měl čas, půjdu s tebou.
The verb form 'mám' (I have) is incorrect in the conditional clause. It should be 'měl' (I would have) to agree with 'já' in the conditional.

CZ: To je hezké! Co bys dneska dělal, kdybys neměl čas?
That's nice! What would you be doing today if you didn't have time?

=== 11 keep A0 cafe [en] 86s PASS
Learner: Dobrý den. Kávu, prosím.
CZ: Ano, jistě. Jakou kávu chcete?
Yes, certainly. What kind of coffee do you want?

=== 12 keep A0 introductions [en] 86s PASS
Learner: Ahoj, jsem Priya.
CZ: Ahoj Priya, já jsem Jana. Jak se máš?
Hello Priya, I am Jana. How are you?

=== 13 keep A1 introductions [en] 85s FAIL: relevance
Learner: Jsem z Indie.
CZ: Ahoj! Já jsem Jana. Vy jste nový soused?
Hello! I am Jana. Are you a new neighbour?

=== 14 keep A1 directions [hi] 85s FAIL: relevance
Learner: Promiňte, kde je nádraží?
CZ: Zatáhněte, prosím.
ज़ताहने, प्लीज़।

=== 15 keep A2 shopping [en] 85s PASS
Learner: Chtěl bych dvě piva.
CZ: Dobře. Bude to dvě piva. Chcete ještě něco?
Alright. That will be two beers. Would you like anything else?

=== 16 keep A2 hotel [en] 86s PASS
Learner: Mám rezervaci na dvě noci.
CZ: Dobrý den! Ano, vidím vaši rezervaci. Pro koho je rezervace?
Good day! Yes, I see your reservation. For whom is the reservation?

=== 17 keep A2 university [en] 83s PASS
Learner: Včera jsem byl doma.
CZ: To je fajn. Co jsi dělal doma?
That's nice. What did you do at home?

=== 18 keep B1 interview [en] 84s PASS
Learner: Pracoval jsem tři roky jako programátor.
CZ: To je velmi dobře! Jaké programovací jazyky ovládáte?
That's very good! What programming languages do you know?

=== 19 keep C1 workplace [en] 106s PASS
Learner: Obávám se, že ten termín nestihneme, pokud nám někdo nepomůže.
CZ: No, to je pochopitelné, ten projekt je docela náročný. Jaký konkrétně úkol vám přirostl nejvíce k tělu a vidíte, že by s ním někdo mohl pomoct?
Well, that's understandable, the project is quite demanding. Which specific task has taken up the most of your time, and do you see someone who could potentially help with it?

=== 20 keep C2 free [en] 99s PASS
Learner: Rád bych si s vámi popovídal o české literatuře.
CZ: Výborně! Česká literatura je nesmírně bohatá a rozmanitá. Který žánr nebo období vás v současné době nejvíce zajímá a proč?
Excellent! Czech literature is incredibly rich and diverse. Which genre or period are you most interested in currently and why?

=== 21 ask A0 free [en] 70s PASS
Learner: What does 'děkuji' mean?
‘Děkuji’ is a very important word! It means 'thank you' in Czech. You use it when someone helps you or gives you something. It is a polite way to show appreciation.
• Děkuji, to je hezké. — Thank you, that is nice.
• Děkuji za pomoc. — Thank you for the help.

CZ: Chápeš to?
Do you understand?

=== 22 ask A0 free [en] 66s PASS
Learner: How do I say 'water' in Czech?
The Czech word for 'water' is 'voda'. It is a noun, like in English. You use 'voda' when you talk about water to drink or water in a river.
• Já piju vodu. — I drink water.
• Voda je dobrá. — The water is good.

CZ: Chceš vodu?
Do you want water?

=== 23 ask A0 free [hi] 76s PASS
Learner: दरवाज़े को चेक भाषा में क्या कहते हैं?
चेक भाषा एक स्लाविक भाषा है। यह बोहेमिया और मोराविया में बोली जाती है, जो चेक गणराज्य में हैं। बहुत से लोग यह भाषा बोलते हैं। यह सीखना आसान है!
• Dveře jsou zelené. — दरवाजा हरा है।
• Otevřu dveře. — मैं दरवाजा खोलता हूँ।

CZ: Jak se máš?
आप कैसे हैं?

=== 24 ask A1 free [hi] 179s FAIL: complete, hindi, answers
Learner: 'nádraží' का क्या मतलब है?
FAILED: /api/tutor/chat: 503 {"message":"The tutor could not give a good answer this time. Please send your message again."}

=== 25 ask B1 free [en] 86s PASS
Learner: When do I use 'ty' and when 'vy'?
The pronouns 'ty' and 'vy' both mean 'you' in Czech, but they are used in different situations. 'Ty' is the informal 'you,' used with friends, family, and people you know well. 'Vy' is the formal 'you,' used with people you don't know well, people older than you, or in situations where you want to show respect.
• Ahoj, ty jsi Petr? — Hi, are you Peter?
• Dobrý den, Vy jste pan Novák? — Good day, are you Mr. Novák?

CZ: Používáš 'ty' na svého učitele?
Do you use 'ty' with your teacher?

=== 26 ask B2 free [en] 93s PASS
Learner: What is the difference between 'jít' and 'chodit'?
The verbs 'jít' and 'chodit' both translate to 'to go' in English, but they differ significantly in aspect. 'Jít' is an imperfective verb, describing a single, completed action of going, or a general action without specifying repetition. Conversely, 'chodit' is perfective, indicating a repeated, habitual, or ongoing action of going, often implying a regular pattern or journey.
• Jdu do obchodu. — I am going to the shop.
• Chodím do kina každý týden. — I go to the cinema every week.

CZ: Můžete mi prosím vysvětlit, jak se používá 'jít' s předložkou 'na'?
Could you please explain how to use 'jít' with the preposition 'na'?

```
