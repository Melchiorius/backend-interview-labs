# C07c — adapted queue/interrupt local probe

Actual Linux x86_64 Debian13 (trixie), OpenJDK 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. /tmp/c07c/C07c.java, no repository source modification. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C07c.java >compile.out 2>compile.err
timeout 35 java C07c >actual.stdout 2>run.err
wc -l -c actual.stdout compile.out compile.err run.err
sha256sum C07c.java actual.stdout
git hash-object C07c.java actual.stdout
```
Actual compile=0, run=0; 55 lines/1528 bytes; compile.out/compile.err/run.err all0 bytes. Source 126 lines/7694 bytes SHA256 94b8067a103c3d2050ff846eb430702f4666f86c05698b4ace1e99b81a449ecc Git blob9864f3ad4e86d8c798b21c722d371d7c7952dccd. stdout SHA256 cb1cae48c4cc0fbb8c6348cdfba5599fe58fc1e7fa6e83c3c3b298e363adb8e1 Git blob2cf2a1e28d6ce1bb668aee8a8a9a2cfed3a11b64.
```text
clq-empty=null
clq-null=NullPointerException
clq-stable-size=2
clq-fifo=[67, 1]
cld-empty=null
cld-null=NullPointerException
cld-stable-size=3
cld-ends=[2, 1, 67]
clq-iterator-observed=[67, 1]
clq-current=[1]
abq-empty-peek=null
abq-empty-poll=null
abq-empty-element=NoSuchElementException
abq-empty-remove=NoSuchElementException
abq-null=NullPointerException
abq-add=true
abq-full-offer=false
abq-full-add=IllegalStateException
abq-full-timed-zero=false
abq-full-timed-positive=false
abq-element=67
abq-take=67
abq-empty-timed-zero=null
abq-empty-timed-positive=null
abq-put-remove=67
abq-space-timed-zero=true
abq-item-timed-zero=67
lbq-default-capacity=2147483647
lbq-full-offer=false
lbq-full-capacity=0
lbq-take=67
abq-fair-element-fifo=[67, 1]
interrupt-take=InterruptResult[caught=true, cleared=true, restored=true]
interrupt-put=InterruptResult[caught=true, cleared=true, restored=true]
interrupt-timed-offer=InterruptResult[caught=true, cleared=true, restored=true]
interrupted-put-no-insert=[67]
interrupt-timed-poll=InterruptResult[caught=true, cleared=true, restored=true]
interrupted-poll-empty=true
consumeOne-restored=true
sq-capacity=0
sq-size=0
sq-no-receiver=false
sq-no-sender=null
pbq-capacity=2147483647
pbq-priority=[1, 2, 67]
pbq-null=NullPointerException
pbq-put-interrupt-flag=true
pbq-put-result=67
pbq-interrupt-take=InterruptResult[caught=true, cleared=true, restored=true]
sq-handoff-sent=true
sq-handoff-received=67
sq-after-handoff=0
abq-handoff-first=67
abq-handoff-put=true
abq-handoff-second=1
```
Reproduction outline: own Objects.equals checks independent of -ea, expected RuntimeException class helper. CLQ empty/null, offer67/1, stable size, FIFO poll; CLD empty/null, addFirst67/addLast1/addFirst2, pollFirst/pollLast/poll; sequential CLQ offer67, iterator, offer1/poll, print iterator output only, final list [1] assert. ABQ capacity1 all empty/full/null families, zero and 1ms positive timeout while full/empty, successful immediate put/take and timed zero with available space/item. No elapsed time asserted. LBQ default remainingCapacity MAX_VALUE and explicit capacity1/full. Fair ABQ(2,true) element FIFO only, not waiter order.
Methods receive and consumeOne copied from article L148–158. interruptCase uses CountDownLatch(1), AtomicReference<InterruptResult> and AtomicReference<Throwable>, daemon Thread counts down immediately before invoking checked operation; main await(3s), interrupt, join(3000ms), assert terminated, no unexpected error, result caught/cleared/restored all true; finally interrupt/join again. Five cases: empty ABQ receive, full ABQ put1, full timed offer1/20s, empty timed poll/20s, empty PBQ take; no concurrent producer/consumer can satisfy them before interrupt; latch is not evidence that wait has been entered. Check full queue [67] unchanged and empty poll unchanged. Own main preinterrupt before consumeOne(empty) and assert restored, clear intentional test flag in finally. SQ capacity/size0, offer without receiver false, poll without sender null. PBQ initial capacity1 put67/1/2, drain priority1/2/67, remainingCapacity MAX_VALUE, null NPE; preinterrupted main put67 returns with flag preserved, finally clear test flag, take67. Two-worker fixed pool: SQ timed poll/offer3s, both futures get4s, true/67/size0; ABQ capacity1 initially67, putter put1 and taker timed poll3s, get4s, first67 then1; cleanup shutdownNow+awaitTermination3s, outer timeout35s. Actual scheduling not asserted, no guaranteed wait-state or elapsed time measurement. No real race stress, fairness test, full local clone/Gradle/JUnit, local compiler-negative, exact shared C4 runner, benchmark/private layout or GUI/HTTP/anchor. Full temporary source not archived; recorded digest/outline and exact observed transcript. 55 observations not 55 JUnit tests.
