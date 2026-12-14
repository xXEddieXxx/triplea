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
import games.strategy.engine.lobby.crossplay.CrossplayClient.EndOffer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game.GameBuilder;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat.SeatBuilder;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import games.strategy.engine.lobby.crossplay.CrossplayGamePanel.GameAction;
import games.strategy.engine.lobby.crossplay.CrossplayGamePanel.SeatAction;
import games.strategy.engine.lobby.ui.ChatDock;
import games.strategy.engine.lobby.ui.ChatTabs;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayGamePanelTest {
  private static final Seat ALICE = seat("Russians", "alice").ready(true).build();
  private static final Seat BOB = seat("Germans", "bob").build();
  private static final Seat FREE = Seat.builder().nation("Japanese").kind("OPEN").build();
  private static final String JOINED =
      "{\"id\":\"g1\",\"mapName\":\"big_world\",\"gameName\":\"Big World\",\"status\":\"lobby\","
          + "\"seats\":[{\"nation\":\"Russians\",\"kind\":\"HUMAN\",\"username\":\"alice\"},"
          + "{\"nation\":\"Germans\",\"kind\":\"HUMAN\",\"username\":\"bob\"},"
          + "{\"nation\":\"Japanese\",\"kind\":\"HUMAN\",\"username\":\"carol\"}],"
          + "\"version\":0,\"round\":0,\"visibility\":\"public\",\"creator\":\"alice\"}";

  private final WireMockServer server = new WireMockServer(0);
  private final AtomicInteger changes = new AtomicInteger();
  private final List<String> profiles = new ArrayList<>();
  private final AtomicReference<Path> viewed = new AtomicReference<>();
  private final List<Game> played = new ArrayList<>();
  private CrossplayGamePanel panel;
  private ChatDock<ChatTabs> chat;
  private String viewer = "";
  private Game shownGame;

  @BeforeEach
  void givenServer() {
    server.start();
    server.stubFor(get(urlPathEqualTo("/players/icons")).willReturn(okJson("{}")));
    server.stubFor(get(urlPathMatching("/chat/.*")).willReturn(okJson("[]")));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName(
      "While the players gather, the creator seats the nations and deletes, a seat holder leaves"
          + " and gets ready, anyone else takes an open seat")
  @Test
  void actionsOfAGameThatHasNotStarted() {
    final Game game = lobbyGame().build();

    assertThat(seatActions(game, "alice"))
        .as("the creator says who plays every nation, also the own and the taken ones")
        .containsExactly(
            Optional.of(SeatAction.ASSIGN),
            Optional.of(SeatAction.ASSIGN),
            Optional.of(SeatAction.ASSIGN));
    assertThat(CrossplayGamePanel.gameActions(game, "alice"))
        .as("the creator, ready already, takes it back or deletes the game")
        .containsExactly(GameAction.NOT_READY, GameAction.DELETE);
    assertThat(seatActions(game, "bob"))
        .as("a seat holder leaves the own seat and may take another open one")
        .containsExactly(
            Optional.empty(), Optional.of(SeatAction.LEAVE), Optional.of(SeatAction.TAKE));
    assertThat(CrossplayGamePanel.gameActions(game, "bob"))
        .as("a seat holder who is not ready yet; only the creator deletes")
        .containsExactly(GameAction.READY);
    assertThat(seatActions(game, "carol"))
        .as("a player without a seat takes the open one")
        .containsExactly(Optional.empty(), Optional.empty(), Optional.of(SeatAction.TAKE));
    assertThat(CrossplayGamePanel.gameActions(game, "carol"))
        .as("nothing to get ready for without a seat")
        .isEmpty();
  }

  @DisplayName(
      "A running game is given up or ended by agreement by who still plays it; an open offer is"
          + " answered, the own one taken back")
  @Test
  void actionsOfARunningGame() {
    final Game running = lobbyGame().status("running").seats(List.of(ALICE, BOB)).build();
    final Game offered =
        running.toBuilder().endOffer(new EndOffer(true, "alice", List.of(), 0)).build();
    final Game accepted =
        running.toBuilder().endOffer(new EndOffer(true, "alice", List.of("bob"), 0)).build();
    final Game resigned =
        running.toBuilder()
            .seats(List.of(ALICE, seat("Germans", "bob").resigned(true).build()))
            .build();

    assertThat(seatActions(running, "alice"))
        .as("the seats of a game that started stay as they are")
        .containsExactly(Optional.empty(), Optional.empty());
    assertThat(CrossplayGamePanel.gameActions(running, "bob"))
        .as("without an open offer a player makes one, or gives up")
        .containsExactly(GameAction.OFFER_DRAW, GameAction.OFFER_CANCEL, GameAction.RESIGN);
    assertThat(CrossplayGamePanel.gameActions(offered, "alice"))
        .as("the own offer can only be taken back")
        .containsExactly(GameAction.TAKE_BACK_OFFER, GameAction.RESIGN);
    assertThat(CrossplayGamePanel.gameActions(offered, "bob"))
        .as("another player's offer is accepted or declined")
        .containsExactly(GameAction.ACCEPT_OFFER, GameAction.DECLINE_OFFER, GameAction.RESIGN);
    assertThat(CrossplayGamePanel.gameActions(accepted, "bob"))
        .as("a yes is given once; it can still become a no")
        .containsExactly(GameAction.DECLINE_OFFER, GameAction.RESIGN);
    assertThat(CrossplayGamePanel.gameActions(resigned, "bob"))
        .as("who gave up has no say any more")
        .isEmpty();
    assertThat(CrossplayGamePanel.gameActions(running, "carol"))
        .as("a spectator only watches")
        .isEmpty();
    assertThat(CrossplayGamePanel.offerText(accepted.endOffer(), "bob"))
        .as("who offers what, and who said yes so far")
        .startsWith("alice offers a draw.")
        .endsWith("Accepted so far: you.");
  }

  @DisplayName("Giving up says what it does to the team, as the app does")
  @Test
  void resignConsequence() {
    final Seat alice = seat("Russians", "alice").team("Allies").build();
    final Seat carol = seat("British", "carol").team("Allies").build();
    final Seat bob = seat("Germans", "bob").team("Axis").build();
    final Game game = lobbyGame().status("running").seats(List.of(alice, carol, bob)).build();

    assertThat(CrossplayGamePanel.resignConsequence(game, "alice"))
        .as("carol still plays for the Allies")
        .isEqualTo("The AI plays your nations; your teammates play on.");
    assertThat(CrossplayGamePanel.resignConsequence(game, "bob"))
        .as("bob is the last of the Axis")
        .isEqualTo("Your team loses: the other side wins. It counts as resigned.");
  }

  @DisplayName("Taking a seat sends its nation, then the panel shows the game as the server has it")
  @Test
  void takingASeatSendsTheNation() throws Exception {
    server.stubFor(post(urlEqualTo("/games/g1/join")).willReturn(okJson(JOINED)));
    givenPanelOf("carol", lobbyGame().build());

    whenChosen(FREE, "Take seat");

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> assertThat(changes).as("the browser reads its lists again").hasValue(1));
    server.verify(
        postRequestedFor(urlEqualTo("/games/g1/join"))
            .withRequestBody(equalToJson("{\"nation\":\"Japanese\"}")));
    assertThat(labelTexts()).as("carol holds the last open seat now").contains("carol (you)");
    assertThat(buttonTexts())
        .as("she can leave the game or get ready")
        .contains("Leave game", "Ready");
  }

  @DisplayName("A nation offers what the player can do with it, and the profile of its player")
  @Test
  void seatMenus() throws Exception {
    givenPanelOf("carol", lobbyGame().build());

    assertThat(List.of(menuTexts(FREE), menuTexts(BOB)))
        .as("carol may take the free seat; bob's she can only look at")
        .containsExactly(List.of("Take seat"), List.of("Profile of bob"));
  }

  @DisplayName("The creator's Start waits until every seat is held and every other player ready")
  @Test
  void startWaitsForPlayers() {
    assertThat(
            List.of(
                CrossplayGamePanel.othersWaiting(lobbyGame().build(), "alice"),
                CrossplayGamePanel.othersWaiting(
                    lobbyGame()
                        .seats(List.of(ALICE, seat("Germans", "bob").ready(true).build()))
                        .build(),
                    "alice"),
                CrossplayGamePanel.othersWaiting(lobbyGame().build(), "bob")))
        .as("a free seat and bob not ready; then all are; bob is no creator")
        .containsExactly(true, false, false);
  }

  @DisplayName("The name of a game and the names of its players are text, never read as HTML")
  @Test
  void serverTextsAreNoHtml() throws Exception {
    final String html = "<html><img src='http://example.org/x.png'>";

    givenPanelOf(
        "carol",
        lobbyGame().gameName(html).seats(List.of(seat("Russians", html).build(), FREE)).build());

    assertThat(componentsOf(panel, JComponent.class))
        .as("a name must not load a picture or change the panel")
        .allMatch(component -> component.getClientProperty(BasicHTML.propertyKey) == null);
    assertThat(labelTexts()).as("the name as it is").anyMatch(text -> text.contains(html));
  }

  @DisplayName("A password game is unlocked with its password before the seat is taken")
  @Test
  void passwordUnlocksBeforeJoining() throws Exception {
    server.stubFor(post(urlEqualTo("/games/g1/unlock")).willReturn(aResponse().withStatus(204)));
    server.stubFor(post(urlEqualTo("/games/g1/join")).willReturn(okJson(JOINED)));
    final Game locked = lobbyGame().visibility("password").build();
    givenPanelOf("carol", locked);

    SwingUtilities.invokeAndWait(() -> panel.unlockAndJoin(locked, "Japanese", "open sesame"));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(changes).as("carol has the seat").hasValue(1));
    server.verify(
        postRequestedFor(urlEqualTo("/games/g1/unlock"))
            .withRequestBody(equalToJson("{\"password\":\"open sesame\"}")));
    // the newest request comes first
    assertThat(server.getAllServeEvents())
        .as("the server refuses to join a password game that is not unlocked")
        .extracting(event -> event.getRequest().getUrl())
        .containsSubsequence("/games/g1/join", "/games/g1/unlock");
  }

  @DisplayName("A wrong password shows what the server says, and no seat is asked for")
  @Test
  void wrongPasswordDoesNotJoin() throws Exception {
    server.stubFor(
        post(urlEqualTo("/games/g1/unlock"))
            .willReturn(aResponse().withStatus(403).withBody("{\"error\":\"Wrong password\"}")));
    final Game locked = lobbyGame().visibility("password").build();
    givenPanelOf("carol", locked);

    SwingUtilities.invokeAndWait(() -> panel.unlockAndJoin(locked, "Japanese", "guess"));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(noteTexts())
                    .as("the server's words")
                    .anyMatch(text -> text.contains("Wrong password")));
    server.verify(0, postRequestedFor(urlEqualTo("/games/g1/join")));
  }

  @DisplayName("Ready is sent, and what the server refuses it with shows in the panel")
  @Test
  void readyShowsTheRefusal() throws Exception {
    server.stubFor(
        post(urlEqualTo("/games/g1/ready"))
            .willReturn(
                aResponse()
                    .withStatus(409)
                    .withBody("{\"error\":\"Rated games need human players on two sides\"}")));
    givenPanelOf("bob", lobbyGame().build());

    whenClicked("Ready");

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(noteTexts())
                    .as("the server's own words")
                    .contains("Rated games need human players on two sides"));
    server.verify(
        postRequestedFor(urlEqualTo("/games/g1/ready"))
            .withRequestBody(equalToJson("{\"ready\":true}")));
    assertThat(changes).as("nothing changed").hasValue(0);
    assertThat(button("Ready").isEnabled()).as("the request is over, the next can go").isTrue();
  }

  @DisplayName("Join in the lobby takes the first free seat")
  @Test
  void joinTakesFirstFreeSeat() throws Exception {
    server.stubFor(post(urlEqualTo("/games/g1/join")).willReturn(okJson(JOINED)));
    final Game twoFree =
        lobbyGame()
            .seats(
                List.of(ALICE, BOB, FREE, Seat.builder().nation("Italians").kind("OPEN").build()))
            .build();
    givenPanelOf("carol", twoFree);

    SwingUtilities.invokeAndWait(() -> panel.takeFreeSeat(twoFree));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(changes).as("carol has a seat now").hasValue(1));
    server.verify(
        1,
        postRequestedFor(urlEqualTo("/games/g1/join"))
            .withRequestBody(equalToJson("{\"nation\":\"Japanese\"}")));
  }

  @DisplayName("Declining an invitation gives back every seat the friend gave")
  @Test
  void declineLeavesEveryInvitedSeat() throws Exception {
    server.stubFor(post(urlEqualTo("/games/g1/leave")).willReturn(aResponse().withStatus(204)));
    givenPanelOf("carol", lobbyGame().build());

    SwingUtilities.invokeAndWait(
        () -> panel.declineInvitation(lobbyGame().build(), List.of("Japanese", "Italians")));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(changes).as("the lists are read again").hasValue(1));
    server.verify(
        postRequestedFor(urlEqualTo("/games/g1/leave"))
            .withRequestBody(equalToJson("{\"nation\":\"Japanese\"}")));
    server.verify(
        postRequestedFor(urlEqualTo("/games/g1/leave"))
            .withRequestBody(equalToJson("{\"nation\":\"Italians\"}")));
  }

  @DisplayName("A running game is played on the board: Play opens it")
  @Test
  void playRunningGame() throws Exception {
    final Game running = lobbyGame().status("running").build();
    givenPanelOf("bob", running);

    whenClicked("Play");

    assertThat(played).as("bob holds a seat").containsExactly(running);
    assertThat(buttonTexts())
        .as("looking only is for games that ended")
        .doesNotContain("Open the board");
  }

  @DisplayName("An offer's answers stand under the offer, apart from Play")
  @Test
  void offerAnswersApartFromPlay() throws Exception {
    givenPanelOf(
        "bob",
        lobbyGame().status("running").endOffer(new EndOffer(true, "alice", List.of(), 0)).build());

    assertThat(buttonTexts()).as("each once").containsOnlyOnce("Play", "Accept", "Decline");
    assertThat(button("Accept").getParent())
        .as("Accept beside Play could read as accepting to play")
        .isSameAs(button("Decline").getParent())
        .isNotSameAs(button("Play").getParent());
  }

  @DisplayName("Open the board fetches a finished game's latest save and opens it to look at")
  @Test
  void openBoard() throws Exception {
    final byte[] save = {31, -117, 8, 0, 1, 2, 3};
    server.stubFor(
        get(urlEqualTo("/games/g1/save"))
            .willReturn(
                aResponse().withStatus(200).withHeader("X-Game-Version", "7").withBody(save)));
    final Game finished = lobbyGame().status("finished").build();
    givenPanelOf("bob", finished);

    whenClicked("Open the board");

    await().atMost(Duration.ofSeconds(10)).until(() -> viewed.get() != null);
    assertThat(Files.readAllBytes(viewed.get()))
        .as("the save as the server sent it, for TripleA's own loading")
        .isEqualTo(save);
  }

  @DisplayName("A save the server refuses says why, and nothing opens")
  @Test
  void boardRefused() throws Exception {
    server.stubFor(
        get(urlEqualTo("/games/g1/save"))
            .willReturn(
                aResponse()
                    .withStatus(404)
                    .withBody("{\"error\":\"No such game or no save yet\"}")));
    givenPanelOf("bob", lobbyGame().status("finished").build());

    whenClicked("Open the board");

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(noteTexts())
                    .as("the server's words")
                    .anyMatch(text -> text.contains("No such game or no save yet")));
    assertThat(viewed.get()).as("no board without a save").isNull();
  }

  @DisplayName("Only who holds a seat is in the game's chat")
  @Test
  void chatOfSeatHolders() throws Exception {
    givenPanelOf("bob", lobbyGame().build());

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> server.verify(getRequestedFor(urlPathMatching("/chat/game(:|%3A)g1"))));

    SwingUtilities.invokeAndWait(() -> panel.show(lobbyGame().seats(List.of(ALICE, FREE)).build()));

    assertThat(chat.button().isVisible())
        .as("bob left: the game's chat is closed and its button gone")
        .isFalse();
  }

  @DisplayName("A narrow page shows the nations one below the other, a wide one side by side")
  @Test
  void nationsSideBySideOnWidePages() {
    assertThat(CrossplayGamePanel.nationColumns(600)).as("narrow: the page as before").isEqualTo(1);
    assertThat(CrossplayGamePanel.nationColumns(832))
        .as("the widest column of the page")
        .isEqualTo(2);
    assertThat(CrossplayGamePanel.nationColumns(2000)).as("never more than three").isEqualTo(3);
  }

  @DisplayName("A game shown again unchanged stays as it is; a click on a name opens the profile")
  @Test
  void sameGameStaysAsItIs() throws Exception {
    givenPanelOf("carol", lobbyGame().build());
    final JLabel freeSeat = label("Anyone can take it");

    SwingUtilities.invokeAndWait(() -> panel.show(lobbyGame().build()));
    whenChosen(BOB, "Profile of bob");

    assertThat(label("Anyone can take it"))
        .as("the lists are read every few seconds: an open menu must not go with its row")
        .isSameAs(freeSeat);
    assertThat(profiles).as("bob's profile was asked for").containsExactly("bob");

    SwingUtilities.invokeAndWait(() -> panel.show(lobbyGame().seats(List.of(ALICE, BOB)).build()));

    assertThat(labelTexts()).as("the open seat is gone").doesNotContain("Anyone can take it");
  }

  private static SeatBuilder seat(final String nation, final String username) {
    return Seat.builder().nation(nation).kind("HUMAN").username(username);
  }

  /** A game alice created, with bob in it and a seat left. */
  private static GameBuilder lobbyGame() {
    return Game.builder()
        .id("g1")
        .mapName("big_world")
        .gameName("Big World")
        .status("lobby")
        .seats(List.of(ALICE, BOB, FREE))
        .visibility("public")
        .creator("alice");
  }

  private static List<Optional<SeatAction>> seatActions(final Game game, final String player) {
    return game.seats().stream()
        .map(seat -> CrossplayGamePanel.seatAction(game, seat, player))
        .toList();
  }

  private void givenPanelOf(final String player, final Game game) throws Exception {
    viewer = player;
    shownGame = game;
    final CrossplaySession session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", player, false, null));
    SwingUtilities.invokeAndWait(
        () -> {
          final CrossplayPlayerIcons icons = new CrossplayPlayerIcons(session, () -> {});
          final ChatTabs tabs = new ChatTabs();
          chat = tabs.dock();
          final CrossplayChat gameChat =
              CrossplayChat.newTab(
                  session,
                  // a socket that is never opened: no live messages in these tests
                  new CrossplaySocket(URI.create(server.baseUrl()), session),
                  icons,
                  profiles::add,
                  tabs,
                  "Game");
          panel =
              new CrossplayGamePanel(
                  session,
                  icons,
                  gameChat,
                  changes::incrementAndGet,
                  profiles::add,
                  () -> {},
                  shown -> "",
                  viewed::set,
                  played::add);
          panel.show(game);
        });
  }

  private void whenClicked(final String text) throws Exception {
    SwingUtilities.invokeAndWait(() -> button(text).doClick());
  }

  /** What a click on the row of a nation offers, then a click on one of its entries. */
  private void whenChosen(final Seat seat, final String entry) throws Exception {
    SwingUtilities.invokeAndWait(
        () ->
            Stream.of(panel.newSeatMenu(shownGame, seat, viewer).getComponents())
                .filter(JMenuItem.class::isInstance)
                .map(JMenuItem.class::cast)
                .filter(item -> entry.equals(item.getText()))
                .findFirst()
                .orElseThrow()
                .doClick());
  }

  private List<String> menuTexts(final Seat seat) throws Exception {
    final List<String> texts = new ArrayList<>();
    SwingUtilities.invokeAndWait(
        () ->
            Stream.of(panel.newSeatMenu(shownGame, seat, viewer).getComponents())
                .filter(JMenuItem.class::isInstance)
                .map(item -> ((JMenuItem) item).getText())
                .forEach(texts::add));
    return texts;
  }

  private JLabel label(final String text) {
    return componentsOf(panel, JLabel.class)
        .filter(label -> text.equals(label.getText()))
        .findFirst()
        .orElseThrow();
  }

  private List<String> labelTexts() {
    return componentsOf(panel, JLabel.class).map(JLabel::getText).toList();
  }

  private JButton button(final String text) {
    return componentsOf(panel, JButton.class)
        .filter(button -> text.equals(button.getText()))
        .findFirst()
        .orElseThrow();
  }

  /** The buttons with a text: the arrows of a scroll bar are buttons too. */
  private List<String> buttonTexts() {
    return componentsOf(panel, JButton.class)
        .map(JButton::getText)
        .filter(text -> text != null && !text.isBlank())
        .toList();
  }

  private List<String> noteTexts() {
    return componentsOf(panel, JTextArea.class).map(JTextArea::getText).toList();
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
