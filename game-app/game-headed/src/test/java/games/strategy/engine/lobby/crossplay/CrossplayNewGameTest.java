package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import games.strategy.engine.lobby.crossplay.CrossplayNewGame.JoinByCodeForm;
import games.strategy.engine.lobby.crossplay.CrossplayNewGame.NewGameForm;
import games.strategy.engine.lobby.crossplay.CrossplayNewGame.SeatChoice;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayNewGameTest {
  private static final String MAPS =
      "[{\"mapName\":\"big_world\",\"gameName\":\"Big World\","
          + "\"nations\":[\"Russians\",\"Germans\",\"Japanese\"]},"
          + "{\"mapName\":\"world_war_ii_classic\",\"gameName\":\"Classic\","
          + "\"nations\":[\"Russians\",\"Germans\"]}]";
  private static final String GAME =
      "{\"id\":\"g9\",\"mapName\":\"big_world\",\"gameName\":\"Big World\",\"status\":\"lobby\","
          + "\"seats\":[{\"nation\":\"Russians\",\"kind\":\"HUMAN\",\"username\":\"alice\"},"
          + "{\"nation\":\"Japanese\",\"kind\":\"OPEN\"}],"
          + "\"version\":0,\"round\":0,\"creator\":\"alice\"}";

  private final WireMockServer server = new WireMockServer(0);
  private final AtomicReference<Game> answered = new AtomicReference<>();
  private final AtomicBoolean closed = new AtomicBoolean();
  private CrossplaySession session;
  private JPanel form;

  @BeforeEach
  void givenServerAndSignIn() {
    server.start();
    server.stubFor(get(urlEqualTo("/maps")).willReturn(okJson(MAPS)));
    server.stubFor(post(urlEqualTo("/games")).willReturn(okJson(GAME)));
    session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("A new game is sent with its seats, who can join and the pace as the form says")
  @Test
  void createsTheGameOfTheForm() throws Exception {
    givenNewGameFormWithItsGames();

    SwingUtilities.invokeAndWait(
        () -> {
          named("search", JTextField.class).setText("big");
          named("games", JList.class).setSelectedIndex(0);
          named("title", JTextField.class).setText("  Friday game ");
          named("visibility", JComboBox.class).setSelectedIndex(3);
          named("password", JTextField.class).setText("secret");
          named("pace", JComboBox.class).setSelectedIndex(2);
          named("seat:Germans", JComboBox.class).setSelectedItem(SeatChoice.FAST_AI);
          named("seat:Japanese", JComboBox.class).setSelectedItem(SeatChoice.FRIEND);
          named("friend:Japanese", JTextField.class).setText("carol");
          button("Create game").doClick();
        });

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(answered.get())
                    .as("the caller gets the game the server created")
                    .extracting(Game::id)
                    .isEqualTo("g9"));
    assertThat(closed).as("the dialog closes once the game exists").isTrue();
    server.verify(
        postRequestedFor(urlEqualTo("/games"))
            .withRequestBody(
                equalToJson(
                    "{\"mapName\":\"big_world\",\"gameName\":\"Big World\","
                        + "\"seats\":[{\"nation\":\"Russians\",\"kind\":\"HUMAN\","
                        + "\"username\":\"alice\"},"
                        + "{\"nation\":\"Germans\",\"kind\":\"FAST_AI\"},"
                        + "{\"nation\":\"Japanese\",\"kind\":\"HUMAN\",\"username\":\"carol\"}],"
                        + "\"visibility\":\"password\",\"timeControl\":{\"type\":\"hours\"},"
                        + "\"allowSpectators\":true,\"rated\":false,\"abandonAfterDays\":30,"
                        + "\"options\":{},\"autoCasualties\":true,\"editAutoAccept\":false,"
                        + "\"password\":\"secret\",\"title\":\"Friday game\"}",
                    false,
                    // a seat also says that nobody is ready yet
                    true)));
  }

  @DisplayName("With the form as it opens, the player takes the first nation of a public game")
  @Test
  void createsWithTheDefaultsOfTheApp() throws Exception {
    givenNewGameFormWithItsGames();

    SwingUtilities.invokeAndWait(
        () -> {
          named("games", JList.class).setSelectedIndex(1);
          button("Create game").doClick();
        });

    await().atMost(Duration.ofSeconds(10)).until(closed::get);
    server.verify(
        postRequestedFor(urlEqualTo("/games"))
            .withRequestBody(
                equalToJson(
                    "{\"mapName\":\"world_war_ii_classic\",\"gameName\":\"Classic\","
                        + "\"seats\":[{\"nation\":\"Russians\",\"kind\":\"HUMAN\","
                        + "\"username\":\"alice\"},{\"nation\":\"Germans\",\"kind\":\"OPEN\"}],"
                        + "\"visibility\":\"public\",\"allowSpectators\":true,\"rated\":false,"
                        + "\"abandonAfterDays\":30,\"options\":{},\"autoCasualties\":true,"
                        + "\"editAutoAccept\":false}",
                    false,
                    true)));
  }

  @DisplayName("A game in which the player has no nation is not sent")
  @Test
  void refusesAGameWithoutTheOwnSeat() throws Exception {
    givenNewGameFormWithItsGames();

    SwingUtilities.invokeAndWait(
        () -> {
          named("games", JList.class).setSelectedIndex(0);
          named("seat:Russians", JComboBox.class).setSelectedItem(SeatChoice.FREE);
          button("Create game").doClick();
        });

    assertThat(labelTexts())
        .as("what the server would answer, without asking it")
        .contains("You must play at least one nation.");
    server.verify(0, postRequestedFor(urlEqualTo("/games")));
  }

  @DisplayName("Join by code finds the game of the shared invite and joins it with the code")
  @Test
  void joinsByCode() throws Exception {
    server.stubFor(get(urlEqualTo("/games/by-code/abc123")).willReturn(okJson(GAME)));
    server.stubFor(post(urlEqualTo("/games/g9/join")).willReturn(okJson(GAME)));
    SwingUtilities.invokeAndWait(
        () -> form = new JoinByCodeForm(session, answered::set, () -> closed.set(true)));

    SwingUtilities.invokeAndWait(
        () -> {
          // as the app's copy button shares it: the game, then its code
          named("invite", JTextField.class).setText("g9: abc123");
          button("Find game").doClick();
        });
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(button("Join").isEnabled())
                    .as("the game has one open seat: nothing to choose")
                    .isTrue());
    assertThat(componentsOf(form, JRadioButton.class).map(JRadioButton::getText))
        .as("only the open seats are offered")
        .containsExactly("Japanese");
    assertThat(labelTexts()).as("which game the code leads to").contains("Big World by alice");

    SwingUtilities.invokeAndWait(() -> button("Join").doClick());

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> assertThat(answered.get()).as("the caller gets the game joined").isNotNull());
    server.verify(
        postRequestedFor(urlEqualTo("/games/g9/join"))
            .withRequestBody(equalToJson("{\"nation\":\"Japanese\",\"inviteCode\":\"abc123\"}")));
    assertThat(closed).as("the dialog closes once the seat is taken").isTrue();
  }

  private void givenNewGameFormWithItsGames() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> form = new NewGameForm(session, answered::set, () -> closed.set(true)));
    await()
        .atMost(Duration.ofSeconds(10))
        .until(() -> named("games", JList.class).getModel().getSize() == 2);
  }

  private <T extends Component> T named(final String name, final Class<T> type) {
    return componentsOf(form, type)
        .filter(component -> name.equals(component.getName()))
        .findFirst()
        .orElseThrow();
  }

  private JButton button(final String text) {
    return componentsOf(form, JButton.class)
        .filter(button -> text.equals(button.getText()))
        .findFirst()
        .orElseThrow();
  }

  private List<String> labelTexts() {
    return componentsOf(form, JLabel.class).map(JLabel::getText).toList();
  }

  private static <T extends Component> Stream<T> componentsOf(
      final Container container, final Class<T> type) {
    return Stream.of(container.getComponents())
        .flatMap(
            component ->
                Stream.concat(
                    type.isInstance(component) ? Stream.of(type.cast(component)) : Stream.empty(),
                    component instanceof Container inner
                        ? componentsOf(inner, type)
                        : Stream.<T>empty()));
  }
}
