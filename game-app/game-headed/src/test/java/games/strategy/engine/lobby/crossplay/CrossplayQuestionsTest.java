package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which of the server's questions a board answers, and when an answer must not go out. */
final class CrossplayQuestionsTest {
  private final CrossplayQuestions questions = new CrossplayQuestions();

  @DisplayName("An answer goes out once, while its question is open")
  @Test
  void answerOnce() {
    questions.open(7);

    assertThat(questions.answer(7)).as("the open question").isTrue();
    assertThat(questions.answer(7)).as("answered already").isFalse();
    assertThat(questions.wasAnswered(7)).as("a refusal of it is the board's to show").isTrue();
    assertThat(questions.wasAnswered(6)).as("a refusal of another device's answer").isFalse();
  }

  @DisplayName("The answer to a replaced question does not close the new one")
  @Test
  void replacedQuestion() {
    questions.open(7);
    questions.cancel();
    questions.open(8);

    assertThat(questions.answer(7)).as("the old question's answer is dropped").isFalse();
    assertThat(questions.isOpen(8)).as("the new question stays open").isTrue();
    assertThat(questions.answer(8)).as("and is answered").isTrue();
  }

  @DisplayName("Without an open question nothing is answered, eg an undo after a newer save")
  @Test
  void nothingOpen() {
    questions.open(7);
    questions.cancel();

    assertThat(questions.answer(questions.openId())).as("nothing to answer").isFalse();
    assertThat(questions.isOpen(questions.openId())).as("no placement to ask about").isFalse();
  }

  @DisplayName("A question from before the board's save was answered meanwhile")
  @Test
  void questionVersions() {
    assertThat(CrossplayQuestions.isCurrent(5, 5)).as("asked at the board's save").isTrue();
    assertThat(CrossplayQuestions.isCurrent(4, 5)).as("answered elsewhere since").isFalse();
  }
}
