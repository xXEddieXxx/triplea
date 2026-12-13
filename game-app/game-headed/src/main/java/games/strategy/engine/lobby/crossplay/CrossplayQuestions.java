package games.strategy.engine.lobby.crossplay;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Which question of the server a board has open and which it answered last. The board asks on a
 * thread of its own while new questions and saves arrive on others: an answer only goes out while
 * its question is still the open one.
 */
final class CrossplayQuestions {
  private static final long NONE = -1;

  private final AtomicLong open = new AtomicLong(NONE);
  private volatile long answered = NONE;

  /** A question of the server with its save's version is worth asking on a board at a version. */
  static boolean isCurrent(final long questionVersion, final long boardVersion) {
    // the server saves before each question: one older than the board was answered meanwhile
    return questionVersion >= boardVersion;
  }

  void open(final long questionId) {
    open.set(questionId);
  }

  /** The open question is over, eg answered elsewhere or replaced. */
  void cancel() {
    open.set(NONE);
  }

  /** The open question, if any, eg to undo a move in it. */
  long openId() {
    return open.get();
  }

  boolean isOpen(final long questionId) {
    return questionId != NONE && open.get() == questionId;
  }

  /**
   * Closes the question to answer it: false when it is no longer open, and the answer must not be
   * sent.
   */
  boolean answer(final long questionId) {
    if (questionId == NONE || !open.compareAndSet(questionId, NONE)) {
      return false;
    }
    answered = questionId;
    return true;
  }

  /** Whether a refusal of the server is about the board's own last answer. */
  boolean wasAnswered(final long questionId) {
    return questionId != NONE && answered == questionId;
  }
}
