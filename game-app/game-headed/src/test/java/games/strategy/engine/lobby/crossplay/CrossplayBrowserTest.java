package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayBrowser.Lists;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ActivePlayer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ActivePlayers;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Turn;
import games.strategy.engine.lobby.ui.WarRoom.Area;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayBrowserTest {
  private static final Seat ALICE =
      Seat.builder().nation("Russians").kind("HUMAN").username("alice").ready(true).build();
  private static final Seat FREE = Seat.builder().nation("Germans").kind("OPEN").build();
  private static final ActivePlayers NOBODY = new ActivePlayers(0, List.of());

  private final WireMockServer server = new WireMockServer(0);
  private final AtomicInteger refreshes = new AtomicInteger();
  private final TestMemory memory = TestMemory.newEmpty();
  private CrossplayBrowser browser;

  @BeforeEach
  void givenBrowserOfAlice() throws Exception {
    server.start();
    server.stubFor(get(urlPathMatching("/chat/.*")).willReturn(okJson("[]")));
    server.stubFor(get(urlPathEqualTo("/players/icons")).willReturn(okJson("{}")));
    final URI uri = URI.create(server.baseUrl());
    final CrossplaySession session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(uri), new Tokens("a1", "r1", "alice", false, null));
    SwingUtilities.invokeAndWait(
        () ->
            browser =
                new CrossplayBrowser(
                    // a socket that is never opened: no live messages in these tests
                    session,
                    new CrossplaySocket(uri, session),
                    Map::of,
                    memory,
                    refreshes::incrementAndGet,
                    () -> {},
                    save -> {}));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("Games counts the games waiting for the player, the right column the requests")
  @Test
  void areasCount() throws Exception {
    whenShown(
        new Lists(
            List.of(game(List.of(ALICE), new Turn("Russians", "alice", false))),
            List.of(),
            List.of(
                Friend.builder().username("bob").status("incoming").build(),
                Friend.builder().username("carol").status("accepted").unread(2).build(),
                Friend.builder().username("dave").status("accepted").build()),
            new ActivePlayers(7, List.of(new ActivePlayer("bob", null, true))),
            List.of()));

    assertThat(
            onEventThread(() -> Stream.of(Area.values()).map(browser.getAreas()::titleOf).toList()))
        .as("as the mobile app counts: alice's turn waits for her, the lobby has nothing for her")
        .containsExactly("Games · 1", "Lobby");
    assertThat(labelTexts())
        .as("bob's request on top of the right column; carol's 2 unread messages on her row")
        .contains("REQUESTS · 1", "2");
  }

  @DisplayName("The right column: requests, friends online and offline, who was active")
  @Test
  void whoIsAround() throws Exception {
    whenShown(
        new Lists(
            List.of(game(List.of(ALICE), new Turn("Russians", "alice", false))),
            List.of(),
            List.of(
                Friend.builder().username("bob").status("accepted").online(true).build(),
                Friend.builder().username("carol").status("incoming").online(true).build()),
            new ActivePlayers(7, List.of(new ActivePlayer("dave", null, true))),
            List.of()));

    assertThat(labelTexts())
        .as("carol only asked to be a friend; the server counted 7 active, of whom it named dave")
        .contains("REQUESTS · 1", "FRIENDS · 1 ONLINE", "RECENTLY ACTIVE · 7", "bob", "dave");
  }

  @DisplayName("The lobby's chat reads its messages from the start, before it is opened")
  @Test
  void lobbyChat() {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> server.verify(getRequestedFor(urlEqualTo("/chat/lobby"))));
  }

  @DisplayName("A game opens as a page with its chat for who holds a seat")
  @Test
  void openGame() throws Exception {
    whenShown(
        new Lists(
            List.of(game(List.of(ALICE, FREE), null)), List.of(), List.of(), NOBODY, List.of()));

    SwingUtilities.invokeAndWait(
        () ->
            componentsOf(browser, JComponent.class)
                .filter(
                    card ->
                        "Open Big World".equals(card.getAccessibleContext().getAccessibleName()))
                .findFirst()
                .orElseThrow()
                .getActionMap()
                .get("open")
                .actionPerformed(null));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> server.verify(getRequestedFor(urlPathMatching("/chat/game(:|%3A)g1"))));
    assertThat(tabsShown()).as("the game's page is shown instead").isFalse();

    // Escape on the page
    SwingUtilities.invokeAndWait(
        () ->
            componentsOf(browser, JComponent.class)
                .filter(page -> page.isVisible() && page.getActionMap().get("back") != null)
                .findFirst()
                .orElseThrow()
                .getActionMap()
                .get("back")
                .actionPerformed(null));

    assertThat(tabsShown()).as("Escape goes back to the tabs, not out of the screen").isTrue();
  }

  @DisplayName("Escape in a field with text stays with the field")
  @Test
  void escapeWhileTyping() {
    final JTextField typed = new JTextField("attack in the east?");

    assertThat(
            List.of(
                CrossplayBrowser.escapeGoesBack(typed),
                CrossplayBrowser.escapeGoesBack(new JTextField()),
                CrossplayBrowser.escapeGoesBack(null)))
        .as("the text must not be lost; an empty field or no focus goes back")
        .containsExactly(false, true, true);
  }

  @DisplayName("Every section of cards has a heading with its size, as in the app")
  @Test
  void sectionHeadings() throws Exception {
    final Game open = game(List.of(ALICE, FREE), null).toBuilder().creator("bob").build();
    whenShown(new Lists(List.of(), List.of(open), List.of(), NOBODY, List.of("mallory")));

    assertThat(labelTexts())
        .as("the headings, as in the app, in capitals")
        .contains("OPEN GAMES · 1", "BLOCKED · 1");
  }

  @DisplayName("A friend request goes to the server, and the lists are read again")
  @Test
  void addFriendByName() throws Exception {
    server.stubFor(post(urlEqualTo("/friends/requests")).willReturn(aResponse().withStatus(204)));

    SwingUtilities.invokeAndWait(() -> browser.addFriend(" carol "));

    await().atMost(Duration.ofSeconds(10)).until(() -> refreshes.get() == 1);
    server.verify(
        postRequestedFor(urlEqualTo("/friends/requests"))
            .withRequestBody(equalToJson("{\"username\":\"carol\"}")));
    assertThat(labelTexts()).as("what happened").contains("Request sent to carol.");
  }

  @DisplayName(
      "An archived game moves to the Archive and stays there until it is the player's turn")
  @Test
  void archive() throws Exception {
    final Game running =
        game(List.of(ALICE), new Turn("Germans", "bob", false)).toBuilder().turnSince(5L).build();
    whenShown(new Lists(List.of(running), List.of(), List.of(), NOBODY, List.of()));

    SwingUtilities.invokeAndWait(() -> browser.toggleArchive(running));

    assertThat(labelTexts())
        .as("folded under its own heading")
        .contains("ARCHIVE · 1")
        .doesNotContain("WAITING · 1");
    assertThat(memory.archive("alice")).as("kept on this computer").containsEntry("g1", 0L);

    whenShown(
        new Lists(
            List.of(running.toBuilder().turn(new Turn("Russians", "alice", false)).build()),
            List.of(),
            List.of(),
            NOBODY,
            List.of()));

    assertThat(labelTexts())
        .as("alice's turn brings it back, as in the app")
        .contains("YOUR TURN · 1")
        .doesNotContain("ARCHIVE · 1");
    assertThat(memory.archive("alice")).as("no longer archived").isEmpty();
  }

  @DisplayName("A running game of the player has Play on its card, one without a seat of hers none")
  @Test
  void playOnTheCard() throws Exception {
    final Game running = game(List.of(ALICE), new Turn("Russians", "alice", false));
    final Seat bob = Seat.builder().nation("Germans").kind("HUMAN").username("bob").build();
    whenShown(
        new Lists(
            List.of(running, running.toBuilder().id("g2").seats(List.of(bob)).build()),
            List.of(),
            List.of(),
            NOBODY,
            List.of()));

    assertThat(
            onEventThread(
                () -> componentsOf(browser, JButton.class).map(JButton::getText).toList()))
        .as("straight onto the board, without the game's page; only where alice has a nation")
        .containsOnlyOnce("Play");
  }

  private boolean tabsShown() throws Exception {
    return onEventThread(browser::areasShown);
  }

  private void whenShown(final Lists lists) throws Exception {
    SwingUtilities.invokeAndWait(() -> browser.show(lists));
  }

  private List<String> labelTexts() throws Exception {
    return onEventThread(() -> componentsOf(browser, JLabel.class).map(JLabel::getText).toList());
  }

  /** The lists are built again when the map pictures come: read them where they are built. */
  private static <T> T onEventThread(final Supplier<T> read) throws Exception {
    final AtomicReference<T> result = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> result.set(read.get()));
    return result.get();
  }

  private static Game game(final List<Seat> seats, @Nullable final Turn turn) {
    return Game.builder()
        .id("g1")
        .mapName("big_world")
        .gameName("Big World")
        .status(turn == null ? "lobby" : "running")
        .seats(seats)
        .round(1)
        .visibility("public")
        .creator("alice")
        .turn(turn)
        .build();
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
