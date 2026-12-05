# A00 — практика SEM, общие labs и сборка

Frozen source `a6b18b1bd0f7b953dfee02f235b40c3da394262f`. Структурный учёт; контракт/смысл и тестовые оракулы проверять A09/A13/A14/A20. Mode из tree; SHA совпадает при чтении. LF lines без конечного пустого элемента.

| Path | Blob SHA | Mode | Bytes | LF lines | Fence ranges / source annotations |
|---|---|---|---:|---:|---|
| `.github/workflows/java-build.yml` | `8cda08f4471c01a5d071974761325ce964532fb0` | 100644 | 6566 | 159 | — |
| `.github/workflows/semaphore-pilot.yml` | `5b03b5966fd71ac1ab15ffe4fa8d047b1e2c62bf` | 100644 | 883 | 27 | — |
| `.run/Semaphore - reference tests.run.xml` | `552e0b27a2af33b47a5a017ee2d2fed641c4d61e` | 100644 | 969 | 18 | — |
| `.run/Semaphore - student tests.run.xml` | `0a1166d8682055d7ea2fb497759aecea3c6dba8b` | 100644 | 950 | 18 | — |
| `build.gradle.kts` | `916fcfb497cc719d27217d6b572d0ecc1d82f81a` | 100644 | 665 | 32 | — |
| `exercises/concurrency/semaphore-limited-service/README.md` | `276a1ec1f747c16ee1d565feea9b36118bf07bf6` | 100644 | 11841 | 81 | 31–33 (powershell); 37–39 (sh); 45–47 (powershell); 51–53 (sh) |
| `exercises/concurrency/semaphore-limited-service/build.gradle.kts` | `d6c2533a8ede8bb069e942b13b2a868a65650448` | 100644 | 1516 | 59 | — |
| `exercises/concurrency/semaphore-limited-service/settings.gradle.kts` | `fc1c8ae52cea48b3d9b551840454f038be765cba` | 100644 | 56 | 1 | — |
| `exercises/concurrency/semaphore-limited-service/src/common/java/edu/labs/semaphore/Gateway.java` | `7a5b5d24d2cfb75bebcf7abbb84d39e25aaada6e` | 100644 | 215 | 8 | — |
| `exercises/concurrency/semaphore-limited-service/src/main/java/edu/labs/semaphore/LimitedService.java` | `bbe8f2ce9720fbc377124d7ee03e7273c01bc723` | 100644 | 548 | 14 | — |
| `exercises/concurrency/semaphore-limited-service/src/reference/java/edu/labs/semaphore/LimitedService.java` | `c4278e47c07a34af885927c663a4ad4d866c201e` | 100644 | 886 | 28 | — |
| `exercises/concurrency/semaphore-limited-service/src/test/java/edu/labs/semaphore/LimitedServiceTest.java` | `1a073f1f20d528ada131fdbaf30827cf21b68104` | 100644 | 20535 | 460 | @Test declarations 25, 32, 39, 55, 80, 359, 397 |
| `labs/concurrency/README.md` | `ff76de5e51e9981e330edf3245514b8333da11fb` | 100644 | 8141 | 85 | 17–19 (bash); 40–42 (bash); 57–59 (powershell) |
| `labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java` | `8f52af6df0f357b6ccc0c7eb1841be4ed62ac936` | 100644 | 1785 | 61 | — |
| `labs/concurrency/src/main/java/labs/concurrency/SynchronizedCounter.java` | `0a6acfadb90945f560354cfa6df9844ceca5799c` | 100644 | 542 | 22 | — |
| `labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java` | `67e353310ae8cd2123ec14959b397e63dec319df` | 100644 | 20569 | 454 | @Test declarations 144, 171, 205, 261 |
| `labs/concurrency/src/test/java/labs/concurrency/SynchronizedCounterTest.java` | `fb3146b7058578932cb22f3f11770f3f0a9fba78` | 100644 | 26137 | 521 | @Test declarations 492 |
| `settings.gradle.kts` | `1fd422dba72a7ca5055efbd425d1b28f5714b08a` | 100644 | 354 | 12 | — |

Статические @Test declarations не фактические JUnit counts. Wrapper provenance:

- `gradle/wrapper/gradle-wrapper.jar` — `e6441136f3d4ba8a0da8d277868979cfbc8ad796` mode 100644, 43453 bytes (tree metadata; binary не читали).
- `gradle/wrapper/gradle-wrapper.properties` — `a4413138c96c6ed29b6e2f5e147cd77426ae4409` mode 100644, 250 bytes (tree metadata; binary не читали).
- `gradlew` — `8ef643ec593ecd9add793758f26816b7d163d139` mode 100755, 8728 bytes (tree metadata; binary не читали).
- `gradlew.bat` — `16e26a11510cfd12f1d0498a7252758a1b1dbd72` mode 100644, 2848 bytes (tree metadata; binary не читали).

SEM — existing exercise1, newExercise0/R0/N0; composite build для IDE, student main намеренно незавершён, reference отдельный source set. Root build не заменяет pilot. Shared labs: BoundedBlockingQueue + SynchronizedCounter, их тесты и README; MONITOR/RACE/JMM reuse, QUEUE/EXEC actual repairs. Отдельных JMM/SEM verify.sh нет. C4 boundary audit A14/A20: examples/collections/concurrent-tradeoffs/src/ConcurrentCollectionsProbe.java, blob 8f898569057dd2b26bb908dc7bd997c72c1c29ea, L1–210; не переоткрывать COL. Все файлы практики — содержательно NOT STARTED.
