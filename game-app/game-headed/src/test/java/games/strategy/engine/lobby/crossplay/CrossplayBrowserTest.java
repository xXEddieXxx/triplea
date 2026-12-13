package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.client.ui.CardList;
import games.strategy.engine.lobby.client.ui.LobbyCard;
import games.strategy.engine.lobby.crossplay.CrossplayBrowser.Lists;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Turn;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import javax.swing.ListModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayBrowserTest {
  private static final Seat ALICE =
      new Seat("Russians", "HUMAN", "alice", true, false, null, false);
  private static final Seat FREE = new Seat("Germans", "OPEN", null, false, false, null, false);

  private final CrossplayBrowser browser = new CrossplayBrowser(Map::of);

  @DisplayName("The tabs count the games waiting for the player and the new friend requests")
  @Test
  void tabsCount() {
    browser.show(
        new Lists(
            List.of(game(List.of(ALICE), new Turn("Russians", "alice", false))),
            List.of(),
            List.of(new Friend("bob", "incoming", false, 0, null, null))),
        "alice");

    assertThat(IntStream.range(0, 3).mapToObj(browser.getTabs()::getTitleAt))
        .as("as the mobile app counts on its tabs")
        .containsExactly("Games  ·  1", "Lobby", "Friends  ·  1");
  }

  @DisplayName("The selected game shows its nations, also after the server sent them changed")
  @Test
  void selectedGameShowsItsNations() {
    browser.show(
        new Lists(List.of(game(List.of(ALICE, FREE), null)), List.of(), List.of()), "alice");
    ((CardList) browser.getTabs().getComponentAt(0)).getList().setSelectedIndex(0);
    final List<String> before = shownSeats();

    // bob took the free seat
    final Seat bob = new Seat("Germans", "HUMAN", "bob", false, false, null, false);
    browser.show(
        new Lists(List.of(game(List.of(ALICE, bob), null)), List.of(), List.of()), "alice");

    assertThat(List.of(before, shownSeats()))
        .as("the game's card says the same before and after only by chance; its nations changed")
        .containsExactly(
            List.of("alice (you)", "Anyone can take it"), List.of("alice (you)", "bob"));
  }

  private List<String> shownSeats() {
    final ListModel<LobbyCard> seatCards = browser.getSeats().getList().getModel();
    return IntStream.range(0, seatCards.getSize())
        .mapToObj(seatCards::getElementAt)
        .map(LobbyCard::details)
        .toList();
  }

  private static Game game(final List<Seat> seats, @Nullable final Turn turn) {
    return new Game(
        "g1",
        "big_world",
        "Big World",
        turn == null ? "lobby" : "running",
        seats,
        1,
        "public",
        "alice",
        null,
        turn,
        false,
        null,
        null);
  }
}
