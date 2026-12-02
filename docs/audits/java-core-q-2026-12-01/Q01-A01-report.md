# Q01 — A01 / CORE-TYPES: независимый предметный аудит

**Вердикт Q01:** PASS_WITH_NONBLOCKING_COMMENTS. Блокирующих дефектов не обнаружено; четыре низкоприоритетных уточнения сохранены отдельно. Это вердикт только по A01, не GO по всему Java Core.

## 1. Зафиксированный scope и происхождение

- Frozen source BASE: cba4f3e190f224b614d7f74136b153cbbde1ec44. На момент проверки main указывает на тот же SHA.
- Audit PR #413: branch audit/java-core-q-412, HEAD 6fed500fe2cffb0db700e3ead3ee3027c7dead64; PR OPEN/DRAFT.
- Exact-HEAD CI: [run 46677459664](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46677459664), job 142749177874, completed/success, 34/34 шагов. Run head совпадает с audit HEAD.
- Предмет: knowledge/01-java-core/types.md, 387 содержательных строк (GitHub API split даёт 388 элементов из-за завершающей пустой строки), L1–387. Article blob SHA 506c271a2ad006c88ef3a7fb4eb4a84979473231.
- Practice: TypesAndVariablesDemo.java blob 8b608d2725bae8aedf255eeaf4d6beb99ec3d11f; ValuesAndReferencesDemo.java blob 66502911896d6801fccbdda7ab0b5f49e93316e7.
- Frozen primary: A01-CORE-TYPES.md SHA 3ab0886b8a0d52a0210807a27c9bc2aa6a3b6714; CORE-TYPES.md SHA 6ee7a6ac45a98e8960c2e0abae937c35b7381a79; findings-A01.md SHA 0319a8d659f05faba989472972c51dbc62c46280; requirements-A01.md SHA 8194f898ddba0a674dc9e72af74a1d79e2b161f5.
- Scope mapping and ownership read: Q00b.1-A01-A03, Q00b.4a-A01-A06, Q00c.13-D-A01, D-WAVE-01, R0-11a fidelity, R0-12b owner map. All 9 historical findings, all 12 original requirement rows, and both mandatory rows were independently reassessed. Frozen ledgers were not edited.

Historical final00 #7203540084 accepted the D-A01 package's 9 findings and 3 rows (2 mandatory). Q00c.13 records initial G4 CHANGES on R1/N03, a bounded correction and targeted repeat PASS. The same GitHub login and zero formal review submissions/threads mean this is process-level historical acceptance, not proof of distinct reviewer identity or formal GitHub APPROVE. Q01 does not reuse that acceptance as a subject verdict.

## 2. Normative and cross-topic review

The article was checked against Java SE 21 JLS and API contracts, not interview blogs:

- Types and values: JLS §§4.1–4.3, 4.2.1–4.2.5, 4.12.3–4.12.5.
- Numeric literals and floating point: JLS §§3.10.1, 4.2.3, 15.4; Float.toString and Double.toString API.
- Boxing/unboxing and equality: JLS §§5.1.7–5.1.8, 15.21.1–15.21.3.
- Scope, shadowing and DA: JLS §§6.3–6.4 and 16.
- var and lambda forms: JLS §§14.4.1, 14.14.2, 14.20.3 and 15.27.1.
- void, Unicode and API boundary: JLS §8.4.5; String.codePointCount and Void API.

The current article correctly distinguishes:
1. decimal-to-binary-to-decimal recovery at 6/15 significant decimal digits under normal-range and rounding assumptions from binary-to-decimal-to-binary recovery at 9/17 digits; it states p=24/53, explains subnormal/overflow boundaries and does not promise universal floating-point accuracy;
2. Java binary floating-point rounding from integer overflow and decimal formatting;
3. primitive-value copying from copying a reference value, alias mutation and local-reference reassignment;
4. default initialization of fields/array elements from definite assignment of local variables;
5. lexical scope from object lifetime and GC;
6. final-variable assignment from mutability of the referenced object, constant variables and effectively-final capture;
7. reference equality compatibility, null references, unboxing NPE, the JLS constant-expression boxing guarantee for 127 and the absence of a language guarantee at 128;
8. the special null type, array/reference types, type variables, void and Void;
9. UTF-16 code units, supplementary code points and the fact that codePointCount does not validate UTF-16 or count grapheme clusters.

The cross-topic destinations were read, not only link-existence checked: CORE-NUMBERS (NaN/signed zero), CORE-CONVERSIONS (Integer.valueOf cache and String Pool/intern), CORE-EQUALITY (equals contract and reference equality), CORE-FUNCTIONS (target typing), CORE-SYNTAX (var/scope/DA), CORE-CLASSES (static access), CORE-INHERITANCE (override vs hide), CORE-IMMUTABLE (final vs immutable), CORE-PARAMETERS (pass-by-value), CORE-PATTERNS (pattern variables), CORE-ARRAYS and CORE-GENERICS. Their current content supports the article's boundaries.

## 3. Practice and actual execution

**Published CI:** exact audit HEAD 6fed500fe2cffb0db700e3ead3ee3027c7dead64; run 46677459664/job 142749177874 completed/success 34/34. Timestamp-stripped 1-based raw log locators: ValuesAndReferencesDemo stdout lines 339–345; TypesAndVariablesDemo stdout lines 346–349. Both commands ran in the same successful step. The output was compared with local execution.

**Fresh local verification:** OpenJDK 21.0.12.1. Both practice source files were recreated byte-for-byte from BASE and their local Git blob IDs exactly match the GitHub blob SHAs above. Both compile with javac --release 21 -Xlint:all and run successfully in source-file mode. Focused positive probes also passed for:
- var local, enhanced-for, try-with-resources, lambda parameters using var, target typing via explicit cast;
- local-class shadowing exception, final reference to mutable StringBuilder, Integer 127 boxing identity;
- decimal and binary floating-point examples, tie at 2^24/2^53, NaN and signed zero;
- non-decimal literal values, Long.MIN_VALUE, supplementary and unpaired surrogate handling;
- null unboxing throws NullPointerException.

31 isolated negative javac probes were rejected: the 27 categories from the original A01 probe matrix plus four additional lambda-parameter/target-typing forms. These include the decimal minimum-int special case, invalid octal/underscores, uninitialized/out-of-scope locals, var restrictions, non-comparable String/Integer references, boolean/int cast, same-value final reassignment, and inconsistent/targetless lambda forms. A separate static-final hiding probe was also rejected as expected.

**Limits:** this is not an automatic extractor/compile of every Markdown fence. The article's fenced fragments are not all standalone compilation units; no claim is made that every one of them was compiled. No Obsidian/GUI navigation test, cross-JDK matrix, GC/JIT experiment or heap-layout measurement was run. Those limits do not invalidate the reviewed A01 criteria.

## 4. Requirement verdicts

- 12/12 original requirement rows received a current Q01 verdict.
- 11 rows PASS; TYPES-12 is BOUND_ACCEPTED exactly as the original scope requires.
- Both mandatory P0 DEPTH rows pass: TYPES-03 and TYPES-08.
- The additional P1 DEPTH row TYPES-11 also passes with the explicit cross-topic boundary.
- All 9 historical findings JC-A01-N01–N09 are RESOLVED_PASS.
- Full per-row rationale and evidence locators: [Q01-A01-verdicts.tsv](Q01-A01-verdicts.tsv).

TYPES-12 is not counted as full content coverage: runtime layout, GC and JIT remain explicitly deferred to JVM-MEMORY/JVM-JIT. No unearned GO is inferred from this one article.

## 5. Non-blocking precision notes

Four notes are recorded in [Q01-A01-comments.tsv](Q01-A01-comments.tsv). They do not change any current result or block Q02:

- Q01-C01, L56: explicitly scope roundTiesToEven to Java float/double operations. Formatter API explicitly specifies round-half-up for Float/Double %e and %f when precision requires rounding (lines 371 and 379); %g has a precision-after-rounding rule (lines 374-375), and a local exact-tie %.2g probe with 1.25 produced 1.3. The current arithmetic examples and conclusions remain correct.
- Q01-C02, L223: phrase the boxing guarantee as two conversions of the same value p produced by a qualifying constant expression, rather than the same source expression node. The 127 example is correct.
- Q01-C03, L146: state explicitly that a non-decimal int/long literal must fit its 32/64-bit width; excess bits are a compile-time error, not truncation or automatic widening. Existing examples are correct.
- Q01-C04, L333: qualify final instance-method overriding versus static-method hiding. CORE-INHERITANCE already distinguishes these concepts; this is local wording precision.

## 6. Interview-question evidence (C, not normative)

The current source sample was cross-checked against teamlead/java-interview-questions (primitive/reference, equals/hashCode, final, String Pool, TWR, GC and memory questions), Hruday-Boppa/Core-Java-Interview-Questions-List (variables/data types, shadowing/hiding, literals, boolean/int, overflow, Unicode, equality, wrappers, final and var), ViacheslavChernyshov/java-interview-questions-and-answers (500+ question bank with String, immutability, equals/hashCode, memory/GC and generics), and Baeldung's Java Interview Questions (pass-by-value, modifiers, stack/heap, void/Void, dynamic binding, String immutability and JIT). These sources support topical relevance only. Self-reported interview frequency is not treated as independently validated statistics; simplified blog claims are not used to establish Java semantics.

## 7. Conclusion and next cursor

**Q01 A01 COMPLETE — PASS_WITH_NONBLOCKING_COMMENTS.** No blocking finding, no main/source/teaching/test/old-ledger modification. Q01 is complete after the exact-HEAD CI and local evidence above. Continue with **Q02 — A02 / CORE-CONVERSIONS, conversions.md L1–661**, 10 findings, 11 requirements, 4 mandatory, ConversionsDemo.java. Do not skip its original row map, owners, historical findings, cross-topic links or exact-HEAD CI gate. Overall Java Core remains NO-GO until the full Q program is complete.
