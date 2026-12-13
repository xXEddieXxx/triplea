package games.strategy.engine.lobby.client.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.client.ui.CardList.Filter;
import games.strategy.engine.lobby.client.ui.LobbyCard.LobbyCardBuilder;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.swing.JLabel;
import javax.swing.JToggleButton;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CardListTest {
  private static final List<String> SECTIONS = List.of("Open games", "Running");

  private static final LobbyCard OPEN = card("open", 0).title("Big World").build();
  private static final LobbyCard LOCKED =
      card("locked", 0).title("Classic").passworded(true).comments("friends only").build();
  private static final LobbyCard RUNNING = card("running", 1).title("Big World 2").build();

  @DisplayName("The entries come section by section, in their order within a section")
  @Test
  void sectionBySection() {
    assertThat(new Filter("", Set.of(), false).apply(List.of(RUNNING, OPEN, LOCKED)))
        .as("the headings stand above the first entry of a section")
        .containsExactly(OPEN, LOCKED, RUNNING);
  }

  @DisplayName("The search finds what an entry shows, whatever the case")
  @Test
  void search() {
    final List<LobbyCard> cards = List.of(OPEN, LOCKED, RUNNING);

    assertThat(
            List.of(
                new Filter(" big WORLD ", Set.of(), false).apply(cards),
                new Filter("friends", Set.of(), false).apply(cards)))
        .as("the title and the comments are searched")
        .containsExactly(List.of(OPEN, RUNNING), List.of(LOCKED));
  }

  @DisplayName("A section switched off and games with a password are hidden")
  @Test
  void filters() {
    final List<LobbyCard> cards = List.of(OPEN, LOCKED, RUNNING);

    assertThat(
            List.of(
                new Filter("", Set.of(1), false).apply(cards),
                new Filter("", Set.of(), true).apply(cards)))
        .as("first without the running games, then without the game that needs a password")
        .containsExactly(List.of(OPEN, LOCKED), List.of(OPEN, RUNNING));
  }

  @DisplayName("The selected entry stays selected when the entries change and it moves")
  @Test
  void selectionSurvivesUpdates() {
    final CardList list = CardList.newPlain(SECTIONS, "");
    list.setCards(List.of(OPEN, RUNNING));
    list.getList().setSelectedIndex(1);

    // the running game is open again and now comes first
    list.setCards(List.of(OPEN, card("running", 0).title("Big World 2").build()));

    assertThat(list.getSelected().map(LobbyCard::id))
        .as("lobbies update their games all the time, the player's choice must stay")
        .contains("running");
  }

  @DisplayName("When the selected entry is gone, nothing is selected and the listeners hear it")
  @Test
  void selectionOfGoneEntryIsCleared() {
    final CardList list = CardList.newPlain(SECTIONS, "");
    list.setCards(List.of(OPEN, RUNNING));
    list.getList().setSelectedIndex(1);
    final List<Optional<LobbyCard>> heard = new ArrayList<>();
    list.addSelectionListener(heard::add);

    list.setCards(List.of(OPEN));

    assertThat(List.of(list.getSelected(), heard.getLast()))
        .as("Join game must not join another game")
        .containsExactly(Optional.empty(), Optional.empty());
  }

  @DisplayName("Entries that did not change are not shown again")
  @Test
  void unchangedEntriesStay() {
    final CardList list = CardList.newPlain(SECTIONS, "");
    list.setCards(List.of(OPEN, RUNNING));
    final List<Optional<LobbyCard>> heard = new ArrayList<>();
    list.addSelectionListener(heard::add);

    list.setCards(List.of(OPEN, RUNNING));

    assertThat(heard).as("a lobby that reads its games again must not flicker").isEmpty();
  }

  @DisplayName("A point on the heading of a section is on no entry, a point below it is")
  @Test
  void headingIsNoEntry() {
    final CardList list = CardList.newPlain(SECTIONS, "");
    list.setCards(List.of(OPEN, RUNNING));
    list.getList().setSize(list.getList().getPreferredSize());
    final Rectangle first = list.getList().getCellBounds(0, 0);

    assertThat(
            List.of(
                list.cardAt(new Point(first.x + 5, first.y + 2)),
                list.cardAt(new Point(first.x + 5, first.y + first.height - 2)),
                list.cardAt(new Point(first.x + 5, list.getList().getHeight() + 50))))
        .as("a double click on \"OPEN GAMES\" must not join the first game")
        .containsExactly(Optional.empty(), Optional.of(OPEN), Optional.empty());
  }

  @DisplayName("The filter for password games shows only while a game has a password")
  @Test
  void passwordFilterOnlyWhenNeeded() {
    final CardList list = CardList.newPlain(SECTIONS, "");
    final List<Boolean> shown = new ArrayList<>();

    list.setCards(List.of(OPEN, RUNNING));
    shown.add(passwordFilter(list).isVisible());
    list.setCards(List.of(OPEN, LOCKED));
    shown.add(passwordFilter(list).isVisible());

    assertThat(shown)
        .as("the lists of the mobile server's friends and nations never need it")
        .containsExactly(false, true);
  }

  private static JToggleButton passwordFilter(final CardList list) {
    return all(list, JToggleButton.class)
        .filter(button -> "Hide password games".equals(button.getText()))
        .findFirst()
        .orElseThrow();
  }

  @DisplayName("A card shows the texts of a server as they are, under the heading of its section")
  @Test
  void serverTextsAreNoHtml() {
    final String html = "<html><img src='http://example.org/x.png'>";
    final LobbyCard fromServer =
        card("html", 0)
            .title(html)
            .status(html)
            .tag(html)
            .details(html)
            .comments(html)
            .side(html)
            .build();
    final CardList list = CardList.newPlain(SECTIONS, "");
    list.setCards(List.of(fromServer));

    final Component cell =
        list.getList()
            .getCellRenderer()
            .getListCellRendererComponent(list.getList(), fromServer, 0, false, false);

    assertThat(all((Container) cell, JLabel.class))
        .as("a player's name or comment must not load a picture or change the card")
        .allMatch(label -> label.getClientProperty(BasicHTML.propertyKey) == null)
        .extracting(JLabel::getText)
        .contains("OPEN GAMES  ·  1", html);
  }

  private static <T> Stream<T> all(final Container container, final Class<T> type) {
    return Stream.of(container.getComponents())
        .flatMap(
            child ->
                Stream.concat(
                    Stream.of(child).filter(type::isInstance).map(type::cast),
                    child instanceof Container inner ? all(inner, type) : Stream.empty()));
  }

  private static LobbyCardBuilder card(final String id, final int section) {
    return LobbyCard.builder().id(id).section(section);
  }
}
