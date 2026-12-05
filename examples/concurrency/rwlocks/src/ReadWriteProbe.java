import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.StampedLock;
// Theory (repository root): knowledge/03-concurrency/read-write-locks.md
public final class ReadWriteProbe {
  private ReadWriteProbe() {}
  private static void check(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }
  @FunctionalInterface
  private interface Action {
    void run();
  }
  private static <T extends Throwable> void expectThrows(
  Class<T> expected, Action action, String message) {
    try {
      action.run();
    } catch (Throwable actual) {
      if (expected.isInstance(actual)) {
        return;
      }
      throw new AssertionError(message + ": unexpected " + actual.getClass().getSimpleName(), actual);
    }
    throw new AssertionError(message + ": expected " + expected.getSimpleName());
  }
  private static final class LockLease implements AutoCloseable {
    private final Lock lock;
    private boolean held = true;
    LockLease(Lock lock) {
      this.lock = lock;
    }
    boolean held() {
      return held;
    }
    void release() {
      if (held) {
        held = false;
        lock.unlock();
      }
    }
    @Override
    public void close() {
      release();
    }
  }
  private static LockLease acquire(Lock lock) {
    lock.lock();
    return new LockLease(lock);
  }
  private static void r01ReentrantModesAndDowngrade() {
    ReentrantReadWriteLock nonFair = new ReentrantReadWriteLock();
    ReentrantReadWriteLock fair = new ReentrantReadWriteLock(true);
    check(!nonFair.isFair() && fair.isFair(), "fairness constructor flag");
    ReentrantReadWriteLock guard = new ReentrantReadWriteLock();
    Lock read = guard.readLock();
    Lock write = guard.writeLock();
    try (LockLease firstRead = acquire(read)) {
      check(firstRead.held() && guard.getReadHoldCount() == 1 && guard.getReadLockCount() == 1,
      "first read hold");
      boolean readReentered = read.tryLock();
      if (readReentered) {
        try (LockLease secondRead = new LockLease(read)) {
          check(secondRead.held() && guard.getReadHoldCount() == 2 && guard.getReadLockCount() == 2,
          "read reentry increments both current/global counts");
        }
      }
      check(readReentered && guard.getReadHoldCount() == 1 && guard.getReadLockCount() == 1,
      "one read unlock leaves one hold");
      boolean writeAcquired = write.tryLock();
      if (writeAcquired) {
        try (LockLease unexpectedWrite = new LockLease(write)) {
          check(unexpectedWrite.held(), "unexpected write acquisition is tracked for cleanup");
        }
      }
      check(!writeAcquired && guard.getReadHoldCount() == 1,
      "read-to-write try upgrade fails without consuming read hold");
      boolean timedWriteAcquired = false;
      try {
        timedWriteAcquired = write.tryLock(0, TimeUnit.NANOSECONDS);
      } catch (InterruptedException interrupted) {
        throw new AssertionError("unexpected interruption in clear thread", interrupted);
      }
      if (timedWriteAcquired) {
        try (LockLease unexpectedWrite = new LockLease(write)) {
          check(unexpectedWrite.held(), "unexpected timed write acquisition is tracked for cleanup");
        }
      }
      check(!timedWriteAcquired && guard.getReadHoldCount() == 1,
      "zero-time write attempt does not upgrade or consume read hold");
    }
    check(guard.getReadLockCount() == 0 && guard.getReadHoldCount() == 0,
    "all read holds released");
    int payload = 0;
    try (LockLease outerWrite = acquire(write)) {
      try (LockLease innerWrite = acquire(write)) {
        check(innerWrite.held() && guard.getWriteHoldCount() == 2
        && guard.isWriteLockedByCurrentThread(),
        "write reentry depth two");
      }
      check(guard.getWriteHoldCount() == 1, "inner write release leaves outer hold");
      payload = 67;
      try (LockLease downgradedRead = acquire(read)) {
        check(downgradedRead.held(), "read acquired before releasing write");
        outerWrite.release();
        check(!guard.isWriteLocked() && guard.getWriteHoldCount() == 0,
        "write mode released after downgrade");
        check(guard.getReadHoldCount() == 1 && guard.getReadLockCount() == 1,
        "read mode remains held after downgrade");
        check(payload == 67, "payload remains protected during downgrade");
        boolean writerEntered = write.tryLock();
        if (writerEntered) {
          try (LockLease unexpectedWriter = new LockLease(write)) {
            check(unexpectedWriter.held(), "unexpected writer acquisition is tracked for cleanup");
          }
        }
        check(!writerEntered, "remaining read hold excludes writer");
      }
    }
    check(guard.getReadLockCount() == 0 && !guard.isWriteLocked(),
    "downgrade fixture fully released");
    ReentrantReadWriteLock exceptional = new ReentrantReadWriteLock();
    RuntimeException sentinel = new IllegalStateException("sentinel");
    RuntimeException observed = null;
    try (LockLease exceptionalWrite = acquire(exceptional.writeLock())) {
      check(exceptionalWrite.held(), "sentinel fixture owns its write hold");
      throw sentinel;
    } catch (RuntimeException actual) {
      observed = actual;
    }
    check(observed == sentinel && sentinel.getSuppressed().length == 0
      && exceptional.getWriteHoldCount() == 0 && !exceptional.isWriteLocked(),
    "try-with-resources releases own write hold and preserves protected exception identity");
  }
  private static void r01ReleaseReacquireAndConditions() {
    ReentrantReadWriteLock guard = new ReentrantReadWriteLock();
    Lock read = guard.readLock();
    Lock write = guard.writeLock();
    boolean valid = false;
    int value = 0;
    boolean observedInvalid;
    try (LockLease readHold = acquire(read)) {
      observedInvalid = !valid;
      check(readHold.held(), "predicate is read under R");
    }
    check(observedInvalid, "initial read-side predicate is false");
    try (LockLease writer = acquire(write)) {
      check(writer.held(), "logical writer B owns W");
      if (!valid) {
        value = 67;
        valid = true;
      }
    }
    try (LockLease writer = acquire(write)) {
      check(writer.held(), "logical reader A owns W after reacquisition");
      if (!valid) {
        value = 68;
        valid = true;
      }
      check(valid && value == 67, "recheck observes intervening logical writer; no duplicate mutation");
    }
    Condition changed = write.newCondition();
    try (LockLease writer = acquire(write)) {
      check(writer.held(), "Condition signal is performed under W");
      changed.signal(); // A signal with no waiter is valid while holding W.
    }
    expectThrows(IllegalMonitorStateException.class, changed::signal,
    "write condition signal requires write ownership");
    expectThrows(UnsupportedOperationException.class, read::newCondition,
    "read lock does not support Condition");
    try (LockLease readHold = acquire(read)) {
      check(readHold.held(), "wrong-mode unlock control owns only R");
      expectThrows(IllegalMonitorStateException.class, write::unlock,
      "write unlock rejected while only read mode is held");
    }
    expectThrows(IllegalMonitorStateException.class, read::unlock,
    "unowned read unlock rejected");
    expectThrows(IllegalMonitorStateException.class, write::unlock,
    "unowned write unlock rejected");
    check(guard.getReadLockCount() == 0 && guard.getWriteHoldCount() == 0,
    "condition and wrong-mode controls leave guard clear");
  }
  private static void r01PreInterruptedAcquisition() {
    Thread current = Thread.currentThread();
    check(!current.isInterrupted(), "runner starts with clear interrupt status");
    ReentrantReadWriteLock guard = new ReentrantReadWriteLock();
    Lock read = guard.readLock();
    Lock write = guard.writeLock();
    try (LockLease readHold = acquire(read)) {
      check(readHold.held() && guard.getReadHoldCount() == 1 && guard.getReadLockCount() == 1
        && guard.getWriteHoldCount() == 0, "initial read hold");
      current.interrupt();
      try {
        boolean rejected = false;
        try {
          read.lockInterruptibly();
        } catch (InterruptedException expected) {
          check(!current.isInterrupted(), "read lockInterruptibly clears interrupt status");
          check(readHold.held() && guard.getReadHoldCount() == 1 && guard.getReadLockCount() == 1
            && guard.getWriteHoldCount() == 0, "read rejection preserves original hold");
          rejected = true;
        }
        if (!rejected) {
          try (LockLease extraRead = new LockLease(read)) {
            check(extraRead.held(), "unexpected read reentry is tracked");
          }
          throw new AssertionError("pre-interrupted reentrant read lockInterruptibly returned normally");
        }
      } finally {
        // Only our deliberate flag; a retained flag in the catch has already failed the check.
        if (current.isInterrupted()) {
          Thread.interrupted();
        }
      }
    }
    check(!current.isInterrupted() && guard.getReadHoldCount() == 0
      && guard.getReadLockCount() == 0 && guard.getWriteHoldCount() == 0 && !guard.isWriteLocked(),
      "read interruption control leaves guard clear");
    try (LockLease writeHold = acquire(write)) {
      check(writeHold.held() && guard.getWriteHoldCount() == 1 && guard.isWriteLockedByCurrentThread()
        && guard.getReadHoldCount() == 0 && guard.getReadLockCount() == 0, "initial write hold");
      current.interrupt();
      try {
        boolean rejected = false;
        boolean acquired = false;
        try {
          acquired = write.tryLock(0, TimeUnit.NANOSECONDS);
        } catch (InterruptedException expected) {
          check(!current.isInterrupted(), "timed write tryLock clears interrupt status");
          check(writeHold.held() && guard.getWriteHoldCount() == 1 && guard.isWriteLockedByCurrentThread()
            && guard.getReadHoldCount() == 0 && guard.getReadLockCount() == 0,
            "timed write rejection preserves original hold");
          rejected = true;
        }
        if (!rejected) {
          if (acquired) {
            try (LockLease extraWrite = new LockLease(write)) {
              check(extraWrite.held(), "unexpected timed write reentry is tracked");
            }
          }
          throw new AssertionError("pre-interrupted reentrant timed write tryLock returned normally");
        }
      } finally {
        // Cleanup cannot turn a failed immediate status check into success.
        if (current.isInterrupted()) {
          Thread.interrupted();
        }
      }
    }
    check(!current.isInterrupted() && guard.getReadHoldCount() == 0
      && guard.getReadLockCount() == 0 && guard.getWriteHoldCount() == 0 && !guard.isWriteLocked(),
      "write interruption control leaves guard clear");
  }
  private static void r01() {
    r01ReentrantModesAndDowngrade();
    r01ReleaseReacquireAndConditions();
    r01PreInterruptedAcquisition();
    System.out.println("R01 RRWL: reentrancy, no-upgrade, downgrade, release/recheck, Condition and interruption; OK");
  }
  private record Snapshot(int x, int y) {}
  private enum ReadRoute { OPTIMISTIC, LOCKED }
  private static final class PairStore {
    private final StampedLock guard = new StampedLock();
    private int x = 67;
    private int y;
    // Single-thread fixture observations only, never touched while copying speculative locals.
    private ReadRoute route;
    private int readHoldObserved;
    ReadRoute route() { return route; }
    int readHoldObserved() { return readHoldObserved; }
    Snapshot snapshot() {
      long stamp = guard.tryOptimisticRead();
      int copiedX = 0;
      int copiedY = 0;
      if (stamp != 0L) {
        copiedX = x;
        copiedY = y;
      }
      return finishOptimistic(stamp, copiedX, copiedY);
    }
    Snapshot finishOptimistic(long stamp, int copiedX, int copiedY) {
      if (stamp != 0L && guard.validate(stamp)) {
        route = ReadRoute.OPTIMISTIC; // after successful validation
        readHoldObserved = guard.getReadLockCount();
        return new Snapshot(copiedX, copiedY);
      }
      return readUnderLock();
    }
    Snapshot readUnderLock() {
      long readStamp = guard.readLock();
      try {
        int currentX = x;
        int currentY = y;
        route = ReadRoute.LOCKED;
        readHoldObserved = guard.getReadLockCount();
        return new Snapshot(currentX, currentY);
      } finally {
        guard.unlockRead(readStamp);
      }
    }
    long beginOptimisticRead() {
      return guard.tryOptimisticRead();
    }
    int copyX() {
      return x;
    }
    int copyY() {
      return y;
    }
    void updatePair(int nextX, int nextY) {
      long writeStamp = guard.writeLock();
      try {
        x = nextX;
        y = nextY;
      } finally {
        guard.unlockWrite(writeStamp);
      }
    }
    void acquireAndReleaseWriteWithoutChange() {
      long writeStamp = guard.writeLock();
      try {
      } finally {
        guard.unlockWrite(writeStamp);
      }
    }
    long readLock() {
      return guard.readLock();
    }
    boolean validate(long stamp) {
      return guard.validate(stamp);
    }
    long tryOptimisticRead() {
      return guard.tryOptimisticRead();
    }
    long tryReadLock() {
      return guard.tryReadLock();
    }
    long tryWriteLock() {
      return guard.tryWriteLock();
    }
    void unlockWrite(long stamp) {
      guard.unlockWrite(stamp);
    }
    void unlockRead(long stamp) {
      guard.unlockRead(stamp);
    }
    int readLockCount() {
      return guard.getReadLockCount();
    }
  }
  private static void r02() {
    PairStore store = new PairStore();
    Snapshot valid = store.snapshot();
    check(valid.equals(new Snapshot(67, 0)), "valid optimistic snapshot returns copied pair");
    check(store.route() == ReadRoute.OPTIMISTIC && store.readHoldObserved() == 0
      && store.readLockCount() == 0, "valid optimistic path is not a real read acquisition");
    long oldStamp = store.beginOptimisticRead();
    check(oldStamp != 0L, "optimistic stamp available without writer");
    int oldX = store.copyX();
    int oldY = store.copyY();
    check(oldX == 67 && oldY == 0, "both old fields copied before validation");
    store.updatePair(66, 1);
    check(!store.validate(oldStamp), "write acquisition invalidates prior optimistic stamp");
    Snapshot fallback = store.finishOptimistic(oldStamp, oldX, oldY);
    check(fallback.equals(new Snapshot(66, 1)), "fallback rereads both fields under a real read lock");
    check(store.route() == ReadRoute.LOCKED && store.readHoldObserved() == 1
      && store.readLockCount() == 0, "fallback observes actual read hold and releases it");
    store.updatePair(65, 2);
    long zeroStamp;
    long zeroWriteStamp = store.tryWriteLock();
    check(zeroWriteStamp != 0L, "write hold available for zero-stamp branch");
    try {
      zeroStamp = store.tryOptimisticRead();
      check(zeroStamp == 0L, "optimistic read returns zero while W is held");
    } finally {
      store.unlockWrite(zeroWriteStamp);
    }
    Snapshot zeroFallback = store.finishOptimistic(zeroStamp, oldX, oldY);
    check(zeroFallback.equals(new Snapshot(65, 2)),
      "zero-stamp fallback after W release rereads both fields under a real read lock");
    check(store.route() == ReadRoute.LOCKED && store.readHoldObserved() == 1 && store.readLockCount() == 0,
      "zero-stamp fallback observes actual read hold and releases it");
    long unchangedStamp = store.tryOptimisticRead();
    check(unchangedStamp != 0L, "second optimistic stamp available");
    store.acquireAndReleaseWriteWithoutChange();
    check(!store.validate(unchangedStamp), "write acquisition invalidates even without payload change");
    StampedLock guarded = new StampedLock();
    try (StampLease ownedWrite = writeLease(guarded)) {
      check(StampedLock.isWriteLockStamp(ownedWrite.stamp()), "actual original W");
      check(guarded.tryOptimisticRead() == 0L && !guarded.validate(0L),
      "optimistic attempt while W held yields zero and zero is invalid");
      expectZeroStamp(guarded, guarded.tryReadLock(), StampMode.READ, "try read fails while W held");
      expectZeroStamp(guarded, guarded.tryWriteLock(), StampMode.WRITE, "try write fails while W held");
    }
    long readStamp = guarded.readLock();
    try {
      check(guarded.validate(readStamp), "matching real read stamp validates while held");
    } finally {
      guarded.unlockRead(readStamp);
    }
    check(!guarded.isReadLocked() && !guarded.isWriteLocked(),
    "read and write modes fully released");
    System.out.println("R02 StampedLock: optimistic copy/validate/fallback, zero-stamp fallback after W release and write invalidation; OK");
  }
  private enum StampMode {
    READ,
    WRITE,
    OPTIMISTIC,
    NONE
  }
  private static final class StampLease implements AutoCloseable {
    private final StampedLock lock;
    private long stamp;
    private StampMode mode;
    StampLease(StampedLock lock, long stamp, StampMode mode) {
      check(stamp != 0L, "a live stamp must be nonzero");
      check(mode != StampMode.NONE, "a new lease needs a mode");
      this.lock = lock;
      this.stamp = stamp;
      this.mode = mode;
    }
    long stamp() {
      check(mode != StampMode.NONE, "lease is already released");
      return stamp;
    }
    void replace(long nextStamp, StampMode nextMode) {
      check(nextStamp != 0L && nextMode != StampMode.NONE,
      "successful conversion must return a live nonzero stamp");
      stamp = nextStamp;
      mode = nextMode;
    }
    void release() {
      // Retire the attempted capability before calling unlock. If unlock fails,
      // propagate that error; automatic close must not retry the same capability.
      // Retirement is not proof the underlying lock was released.
      long current = stamp;
      StampMode currentMode = mode;
      stamp = 0L;
      mode = StampMode.NONE;
      switch (currentMode) {
        case READ -> lock.unlockRead(current);
        case WRITE -> lock.unlockWrite(current);
        case OPTIMISTIC, NONE -> { }
      }
    }
    @Override
    public void close() {
      release();
    }
  }
  // Analytic failure path: a nonzero returned capability is accounted for before
  // failing the expectation. No invalid-capability or blocking upgrade experiment.
  private static void expectZeroStamp(StampedLock lock, long returned, StampMode mode, String message) {
    if (returned == 0L) return;
    try (StampLease unexpected = new StampLease(lock, returned, mode)) {
      check(unexpected.stamp() == returned, "actual returned capability tracked");
      throw new AssertionError(message);
    }
  }
  private static void clear(StampedLock lock, String message) {
    check(!lock.isWriteLocked() && !lock.isReadLocked() && lock.getReadLockCount() == 0, message);
  }
  private static StampLease readLease(StampedLock lock) {
    return new StampLease(lock, lock.readLock(), StampMode.READ);
  }
  private static StampLease writeLease(StampedLock lock) {
    return new StampLease(lock, lock.writeLock(), StampMode.WRITE);
  }
  private static StampLease optimisticLease(StampedLock lock) {
    return new StampLease(lock, lock.tryOptimisticRead(), StampMode.OPTIMISTIC);
  }
  private static long convertToWrite(StampedLock lock, StampLease lease) {
    long converted = lock.tryConvertToWriteLock(lease.stamp());
    if (converted != 0L) {
      lease.replace(converted, StampMode.WRITE);
    }
    return converted;
  }
  private static long convertToRead(StampedLock lock, StampLease lease) {
    long converted = lock.tryConvertToReadLock(lease.stamp());
    if (converted != 0L) {
      lease.replace(converted, StampMode.READ);
    }
    return converted;
  }
  private static long convertToOptimistic(StampedLock lock, StampLease lease) {
    long converted = lock.tryConvertToOptimisticRead(lease.stamp());
    if (converted != 0L) {
      lease.replace(converted, StampMode.OPTIMISTIC);
    }
    return converted;
  }
  private static void r03SameModeAndWriteConversions() {
    StampedLock writeSameLock = new StampedLock();
    try (StampLease lease = writeLease(writeSameLock)) {
      long converted = convertToWrite(writeSameLock, lease);
      check(converted != 0L && StampedLock.isWriteLockStamp(converted),
      "W-to-W returns a live write stamp");
      long read = convertToRead(writeSameLock, lease);
      check(read != 0L && StampedLock.isReadLockStamp(read), "W-to-R atomically downgrades");
      check(!writeSameLock.isWriteLocked() && writeSameLock.getReadLockCount() == 1,
      "W-to-R leaves one read hold");
    }
    clear(writeSameLock, "W-to-W-to-R fixture fully released");
    StampedLock readSameLock = new StampedLock();
    try (StampLease lease = readLease(readSameLock)) {
      long converted = convertToRead(readSameLock, lease);
      check(converted != 0L && StampedLock.isReadLockStamp(converted),
      "R-to-R returns a live read stamp");
      check(readSameLock.getReadLockCount() == 1, "R-to-R does not add another read hold");
      long write = convertToWrite(readSameLock, lease);
      check(write != 0L && StampedLock.isWriteLockStamp(write),
      "sole R converts to W");
      check(readSameLock.isWriteLocked() && readSameLock.getReadLockCount() == 0,
      "R-to-W consumes the read hold");
    }
    clear(readSameLock, "R-to-R-to-W fixture fully released");
    StampedLock optimisticToWrite = new StampedLock();
    try (StampLease lease = optimisticLease(optimisticToWrite)) {
      check(StampedLock.isOptimisticReadStamp(lease.stamp()), "valid O classifier");
      long write = convertToWrite(optimisticToWrite, lease);
      check(write != 0L && StampedLock.isWriteLockStamp(write)
        && optimisticToWrite.isWriteLocked() && optimisticToWrite.getReadLockCount() == 0,
        "O-to-W succeeds and actual W held");
    }
    clear(optimisticToWrite, "O-to-W fixture fully released");
    StampedLock optimisticToRead = new StampedLock();
    try (StampLease lease = optimisticLease(optimisticToRead)) {
      long read = convertToRead(optimisticToRead, lease);
      check(read != 0L && StampedLock.isReadLockStamp(read)
        && !optimisticToRead.isWriteLocked() && optimisticToRead.getReadLockCount() == 1,
        "O-to-R succeeds and actual R held");
      long unexpectedWrite = optimisticToRead.tryWriteLock();
      if (unexpectedWrite != 0L) {
        optimisticToRead.unlockWrite(unexpectedWrite);
      }
      check(unexpectedWrite == 0L, "converted read hold excludes writer");
    }
    clear(optimisticToRead, "O-to-R fixture fully released");
    StampedLock optimisticSame = new StampedLock();
    try (StampLease lease = optimisticLease(optimisticSame)) {
      long converted = convertToOptimistic(optimisticSame, lease);
      check(converted != 0L && optimisticSame.validate(converted), "O-to-O returns a valid observation");
      clear(optimisticSame, "O-to-O owns no R/W");
    }
    clear(optimisticSame, "O-to-O fixture fully clear");
  }
  private static void r03ReadToOptimisticAndInvalidation() {
    StampedLock readToOptimistic = new StampedLock();
    try (StampLease lease = readLease(readToOptimistic)) {
      long optimistic = convertToOptimistic(readToOptimistic, lease);
      check(optimistic != 0L && readToOptimistic.validate(optimistic), "R-to-O releases read hold");
      long write = readToOptimistic.tryWriteLock();
      check(write != 0L, "no residual read hold after R-to-O");
      readToOptimistic.unlockWrite(write);
    }
    clear(readToOptimistic, "R-to-O fixture fully released");
    StampedLock writeToOptimistic = new StampedLock();
    try (StampLease lease = writeLease(writeToOptimistic)) {
      long optimistic = convertToOptimistic(writeToOptimistic, lease);
      check(optimistic != 0L && writeToOptimistic.validate(optimistic), "W-to-O releases write hold");
      long write = writeToOptimistic.tryWriteLock();
      check(write != 0L, "no residual write hold after W-to-O");
      writeToOptimistic.unlockWrite(write);
    }
    clear(writeToOptimistic, "W-to-O fixture fully released");
    StampedLock invalidLock = new StampedLock();
    long stale = invalidLock.tryOptimisticRead();
    check(stale != 0L, "initial stale-test optimistic stamp exists");
    long writer = invalidLock.writeLock();
    invalidLock.unlockWrite(writer);
    check(!invalidLock.validate(stale), "intervening write invalidates O");
    expectZeroStamp(invalidLock, invalidLock.tryConvertToWriteLock(stale), StampMode.WRITE,
      "write conversion rejects invalid optimistic stamp");
    expectZeroStamp(invalidLock, invalidLock.tryConvertToReadLock(stale), StampMode.READ,
      "read conversion rejects invalid optimistic stamp");
    expectZeroStamp(invalidLock, invalidLock.tryConvertToOptimisticRead(stale), StampMode.OPTIMISTIC,
      "optimistic conversion rejects invalid optimistic stamp");
    clear(invalidLock, "invalid O fixture fully clear");
  }
  private static void r03FailedConversionAndFallback() {
    StampedLock lock = new StampedLock();
    try (StampLease firstRead = readLease(lock);
    StampLease secondRead = new StampLease(lock, lock.tryReadLock(), StampMode.READ)) {
      long failed = convertToWrite(lock, firstRead);
      check(failed == 0L && lock.validate(firstRead.stamp()) && lock.getReadLockCount() == 2,
      "failed R-to-W retains first live read hold while second remains");
      secondRead.release();
      long converted = convertToWrite(lock, firstRead);
      check(converted != 0L && StampedLock.isWriteLockStamp(converted),
      "retained R converts after the other independent read hold is released");
      check(lock.isWriteLocked() && lock.getReadLockCount() == 0,
      "successful retry consumes only remaining R");
    }
    clear(lock, "failed conversion and successful retry fixture fully released");
    StampedLock fallbackLock = new StampedLock();
    boolean[] ready = {false};
    int[] value = {0};
    try (StampLease originalRead = readLease(fallbackLock);
    StampLease otherRead = new StampLease(fallbackLock, fallbackLock.tryReadLock(), StampMode.READ)) {
      long failed = convertToWrite(fallbackLock, originalRead);
      check(failed == 0L,
      "scripted fallback begins with failed conversion");
      otherRead.release();
      originalRead.release();
      try (StampLease interveningWriter = writeLease(fallbackLock)) {
        check(StampedLock.isWriteLockStamp(interveningWriter.stamp()), "intervening logical writer owns W");
        if (!ready[0]) {
          value[0] = 67;
          ready[0] = true;
        }
      }
      try (StampLease retryWriter = writeLease(fallbackLock)) {
        check(StampedLock.isWriteLockStamp(retryWriter.stamp()), "retry role owns W after reacquisition");
        if (!ready[0]) {
          value[0] = 68;
          ready[0] = true;
        }
        check(ready[0] && value[0] == 67,
        "release/reacquire fallback rechecks and skips redundant mutation");
      }
    }
    clear(fallbackLock, "release/reacquire fixture fully released");
  }
  private static void r03MismatchAndViews() {
    StampedLock mismatch = new StampedLock();
    long write = mismatch.writeLock();
    try {
      expectThrows(IllegalMonitorStateException.class,
      () -> mismatch.unlockRead(write), "write stamp rejected by unlockRead");
      check(mismatch.isWriteLocked(), "mismatched unlock does not release actual write hold");
    } finally {
      mismatch.unlockWrite(write);
    }
    check(!mismatch.isWriteLocked(), "matching write unlock releases hold");
    StampedLock viewLock = new StampedLock();
    ReadWriteLock view = viewLock.asReadWriteLock();
    Lock readView = view.readLock();
    Lock writeView = view.writeLock();
    expectThrows(UnsupportedOperationException.class, readView::newCondition,
    "StampedLock read view does not support Condition");
    expectThrows(UnsupportedOperationException.class, writeView::newCondition,
    "StampedLock write view does not support Condition");
    check(readView.tryLock(), "read view acquires in clear state");
    try {
      check(viewLock.isReadLocked() && viewLock.getReadLockCount() == 1,
      "read view delegates to same guard");
    } finally {
      readView.unlock();
    }
    check(writeView.tryLock(), "write view acquires after read view release");
    try {
      check(viewLock.isWriteLocked(), "write view delegates to same guard");
    } finally {
      writeView.unlock();
    }
    check(!viewLock.isReadLocked() && !viewLock.isWriteLocked(),
    "view-only fixture balances both holds");
  }
  private static void r03() {
    r03SameModeAndWriteConversions();
    r03ReadToOptimisticAndInvalidation();
    r03FailedConversionAndFallback();
    r03MismatchAndViews();
    System.out.println("R03 StampedLock: 3x3 conversions, failed-conversion retention, stamp lifecycle and views; OK");
  }
  public static void main(String[] args) {
    r01();
    r02();
    r03();
  }
}
