package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayChat.Row;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ChatMessage;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import games.strategy.engine.lobby.ui.ChatDock;
import games.strategy.engine.lobby.ui.ChatDock.Place;
import games.strategy.engine.lobby.ui.ChatTabs;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayChatTest {
  /** Feign may write the colons of a private channel as they are or encoded. */
  private static final String PRIVATE_CHANNEL_PATH = "/chat/dm(:|%3A)1(:|%3A)2";

  private final WireMockServer server = new WireMockServer(0);
  private CrossplaySocket socket;
  private CrossplayChat chat;

  @BeforeEach
  void givenChatOfAlice() throws Exception {
    server.start();
    server.stubFor(get(urlPathEqualTo("/players/icons")).willReturn(okJson("{}")));
    final CrossplaySession session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null));
    // never connected: the tests hand it what the server would send
    socket = new CrossplaySocket(URI.create(server.baseUrl()), session);
    SwingUtilities.invokeAndWait(
        () ->
            chat =
                CrossplayChat.newTab(
                    session,
                    socket,
                    new CrossplayPlayerIcons(session, () -> {}),
                    profile -> {},
                    new ChatTabs(),
                    "Lobby"));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("The history shows oldest first, and a later message of the socket once below it")
  @Test
  void historyThenLiveMessage() throws Exception {
    // the server answers with the newest first
    givenHistory(
        "/chat/lobby", message(2, "lobby", "bob", "second"), message(1, "lobby", "bob", "first"));
    whenOpened("lobby");
    awaitShown("second");

    whenReceived(live(message(3, "lobby", "carol", "third")));
    whenReceived(live(message(3, "lobby", "carol", "third")));

    assertThat(shownText())
        .as("by id, whatever the order of arrival; the same id is one message")
        .containsSubsequence("Today", "bob", "first", "second", "carol", "third")
        .containsOnlyOnce("third")
        .containsOnlyOnce("bob");
  }

  @DisplayName("A day starts with its name, a run of one writer with the writer's name")
  @Test
  void rowsOfDaysAndWriters() {
    final LocalDate today = LocalDate.now();
    final long yesterday =
        today.minusDays(1).atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    final long now = System.currentTimeMillis();

    final List<Row> rows =
        CrossplayChat.rowsOf(
            List.of(
                new ChatMessage(1, "lobby", "bob", "late", yesterday),
                new ChatMessage(2, "lobby", "bob", "morning", now),
                new ChatMessage(3, "lobby", "bob", "again", now),
                new ChatMessage(4, "lobby", "alice", "hi", now)),
            "alice",
            today);

    assertThat(rows)
        .as("bob's second message of today follows his first: no name again; alice's is her own")
        .extracting(Row::day, Row::first, Row::mine)
        .containsExactly(
            tuple("Yesterday", false, false),
            tuple("", true, false),
            tuple("Today", false, false),
            tuple("", true, false),
            tuple("", false, false),
            tuple("", true, true));
  }

  @DisplayName("A folded chat shows its newest message and counts what came since")
  @Test
  void foldedChatCountsNewMessages() throws Exception {
    givenHistory("/chat/lobby", message(1, "lobby", "bob", "old news"));
    final CrossplaySession session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null));
    final AtomicReference<CrossplayChat> folded = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          folded.set(
              CrossplayChat.newFolded(
                  session, socket, new CrossplayPlayerIcons(session, () -> {}), profile -> {}));
          folded.get().open("lobby");
        });
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(labelsOf(folded.get())).contains("bob: old news"));

    whenReceived(live(message(2, "lobby", "carol", "anyone?")));
    whenReceived(live(message(3, "lobby", "alice", "me")));

    assertThat(labelsOf(folded.get()))
        .as("the old message was there when the chat opened, alice's own is not news to her")
        .contains("alice: me", "1");
  }

  @DisplayName("The player's own messages show without the name, as in the app")
  @Test
  void ownMessageWithoutName() throws Exception {
    givenHistory("/chat/lobby", message(1, "lobby", "alice", "my words"));

    whenOpened("lobby");

    awaitShown("my words");
    assertThat(shownText()).as("alice is the signed-in player").doesNotContain("alice");
  }

  @DisplayName("What was typed for one channel does not stay in the input of the next")
  @Test
  void typedTextStaysWithItsChannel() throws Exception {
    givenHistory("/chat/lobby");
    whenOpened("game:g1");
    SwingUtilities.invokeAndWait(() -> input().setText("attack in the east?"));

    whenOpened("lobby");

    assertThat(input().getText())
        .as("the channel also changes without a click: Enter must not post it to everybody")
        .isEmpty();
  }

  @DisplayName("A message of another channel is not shown")
  @Test
  void messageOfOtherChannel() throws Exception {
    givenHistory("/chat/lobby");
    whenOpened("lobby");
    awaitShown("No messages yet");

    whenReceived(live(message(5, "game:g1", "bob", "elsewhere")));

    assertThat(shownText()).as("only the lobby is open").doesNotContain("elsewhere");
  }

  @DisplayName("A disposed chat no longer listens to the socket")
  @Test
  void disposedChat() throws Exception {
    givenHistory("/chat/lobby");
    whenOpened("lobby");
    awaitShown("No messages yet");

    SwingUtilities.invokeAndWait(chat::dispose);
    // only to look: a chat that still listened would now show what comes
    whenOpened("lobby");
    awaitShown("No messages yet");
    whenReceived(live(message(5, "lobby", "bob", "after the board closed")));

    assertThat(shownText())
        .as("the socket no longer reaches it, eg the chat of a closed board")
        .doesNotContain("after the board closed");
  }

  @DisplayName("A message the moderators deleted goes from the chat")
  @Test
  void deletedMessage() throws Exception {
    givenHistory(
        "/chat/lobby", message(2, "lobby", "bob", "rude"), message(1, "lobby", "bob", "fine"));
    whenOpened("lobby");
    awaitShown("rude");

    whenReceived("{\"type\":\"chat_deleted\",\"channel\":\"lobby\",\"id\":2}");

    assertThat(shownText()).as("message 1 stays").contains("fine").doesNotContain("rude");
  }

  @DisplayName("A private chat is marked read up to its newest message, the lobby is not")
  @Test
  void privateChatIsRead() throws Exception {
    server.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(204)));
    givenHistory("/chat/lobby", message(9, "lobby", "bob", "to all"));
    whenOpened("lobby");
    awaitShown("to all");
    server.stubFor(
        get(urlMatching(PRIVATE_CHANNEL_PATH))
            .willReturn(okJson("[" + message(7, "dm:1:2", "bob", "to alice") + "]")));

    whenOpened("dm:1:2");
    awaitShown("to alice");
    whenReceived(live(message(8, "dm:1:2", "bob", "and more")));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              // when it was shown, and again for the message that came while it was shown
              verifyRead(7);
              verifyRead(8);
            });
    server.verify(0, postRequestedFor(urlEqualTo("/chat/lobby/read")));
  }

  private void verifyRead(final long newestId) {
    server.verify(
        postRequestedFor(urlMatching(PRIVATE_CHANNEL_PATH + "/read"))
            .withRequestBody(equalToJson("{\"lastReadId\":" + newestId + "}")));
  }

  @DisplayName("Without a connection a message is not sent, and its text stays to send it again")
  @Test
  void sendWithoutConnection() throws Exception {
    givenHistory("/chat/lobby");
    whenOpened("lobby");

    SwingUtilities.invokeAndWait(
        () -> {
          input().setText("hello");
          sendButton().doClick();
        });

    assertThat(labelTexts())
        .as("the socket was never opened")
        .contains("Not connected to the chat");
    assertThat(input().getText()).as("nothing was sent").isEqualTo("hello");
  }

  @DisplayName("What the server refuses of the open channel shows near the input")
  @Test
  void refusedMessage() throws Exception {
    givenHistory("/chat/lobby");
    whenOpened("lobby");

    whenReceived("{\"type\":\"chat_error\",\"channel\":\"game:g1\",\"reason\":\"No such chat\"}");
    whenReceived(
        "{\"type\":\"chat_error\",\"channel\":\"lobby\","
            + "\"reason\":\"Too many messages, wait a moment\"}");

    assertThat(labelTexts())
        .as("the refusal of another channel is not this chat's")
        .contains("Too many messages, wait a moment")
        .doesNotContain("No such chat");

    whenReceived("{\"type\":\"chat_error\",\"channel\":\"lobby\"}");

    assertThat(labelTexts())
        .as("a refusal without a reason still says that the message did not go")
        .contains("The message was not sent");
  }

  @DisplayName("A mute switches the input off and says until when; its end switches it on again")
  @Test
  void muteSwitchesInputOff() throws Exception {
    givenHistory("/chat/lobby");
    whenOpened("lobby");
    final long inAnHour = System.currentTimeMillis() + 3_600_000;

    whenReceived("{\"type\":\"moderation_notice\",\"kind\":\"mute\",\"until\":" + inAnHour + "}");

    assertThat(input().isEnabled()).as("muted players cannot write").isFalse();
    assertThat(sendButton().isEnabled()).as("nor send").isFalse();
    assertThat(labelTexts())
        .as("the note says until when")
        .anyMatch(text -> text.startsWith("You are muted until "));

    // the server sends a mute without an end when a moderator lifts it
    whenReceived("{\"type\":\"moderation_notice\",\"kind\":\"mute\"}");

    assertThat(input().isEnabled()).as("the mute was lifted").isTrue();
  }

  @DisplayName("Without a channel the chat shows nothing and takes no input")
  @Test
  void closedChat() throws Exception {
    givenHistory("/chat/lobby", message(1, "lobby", "bob", "first"));
    whenOpened("lobby");
    awaitShown("first");

    SwingUtilities.invokeAndWait(chat::close);

    assertThat(shownText()).as("the messages of the channel are gone").doesNotContain("first");
    assertThat(input().isEnabled()).as("no channel to write to").isFalse();
  }

  @DisplayName("A chat whose messages could not be read reads them at the next look")
  @Test
  void failedHistoryIsReadAgain() throws Exception {
    server.stubFor(get(urlEqualTo("/chat/lobby")).willReturn(aResponse().withStatus(503)));
    whenOpened("lobby");
    // the failure takes the "Loading…" away
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(labelTexts()).doesNotContain("Loading…"));
    givenHistory("/chat/lobby", message(1, "lobby", "bob", "back again"));

    whenOpened("lobby");

    awaitShown("back again");
  }

  @DisplayName("The chat button counts new messages until the chat opens over the window")
  @Test
  void chatButtonCountsUntilOpened() throws Exception {
    givenHistory("/chat/lobby", message(1, "lobby", "bob", "old news"));
    final ChatTabs tabs = new ChatTabs();
    final CrossplayChat lobby = givenChatIn(tabs);
    final ChatDock<ChatTabs> dock = tabs.dock();
    SwingUtilities.invokeAndWait(() -> lobby.open("lobby"));
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(lobby.shownText()).contains("old news"));
    whenReceived(live(message(2, "lobby", "carol", "anyone?")));
    assertThat(dock.button().getToolTipText())
        .as("carol's message came while the chat was closed")
        .isEqualTo("Chat · 1 new");

    SwingUtilities.invokeAndWait(() -> dock.button().doClick());

    assertThat(dock.where())
        .as("a narrow screen has no dock: the chat floats")
        .isEqualTo(Place.FLOATING);
    assertThat(dock.button().getToolTipText()).as("the player sees it now").isEqualTo("Chat");
  }

  private CrossplayChat givenChatIn(final ChatTabs tabs) throws Exception {
    final CrossplaySession session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null));
    final AtomicReference<CrossplayChat> chat = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () ->
            chat.set(
                CrossplayChat.newTab(
                    session,
                    socket,
                    new CrossplayPlayerIcons(session, () -> {}),
                    profile -> {},
                    tabs,
                    "Lobby")));
    return chat.get();
  }

  private void givenHistory(final String path, final String... messages) {
    server.stubFor(
        get(urlEqualTo(path)).willReturn(okJson("[" + String.join(",", messages) + "]")));
  }

  /** A message as the history has it. */
  private static String message(
      final long id, final String channel, final String username, final String text) {
    return String.format(
        "{\"id\":%d,\"channel\":\"%s\",\"username\":\"%s\",\"text\":\"%s\",\"sentAt\":%d}",
        id, channel, username, text, System.currentTimeMillis());
  }

  /** The same message as the socket sends it. */
  private static String live(final String message) {
    return "{\"type\":\"chat_message\"," + message.substring(1);
  }

  private void whenOpened(final String channel) throws Exception {
    SwingUtilities.invokeAndWait(() -> chat.open(channel));
  }

  /** The socket tells its listeners on the event thread. */
  private void whenReceived(final String json) throws Exception {
    SwingUtilities.invokeAndWait(() -> socket.received(json));
  }

  private void awaitShown(final String text) {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(shownText()).contains(text));
  }

  private String shownText() throws Exception {
    final AtomicReference<String> text = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> text.set(chat.shownText()));
    return text.get();
  }

  private List<String> labelTexts() {
    return labelsOf(chat);
  }

  private static List<String> labelsOf(final CrossplayChat shown) {
    return componentsOf(shown, JLabel.class).map(JLabel::getText).toList();
  }

  private JTextField input() {
    return componentsOf(chat, JTextField.class).findFirst().orElseThrow();
  }

  /** The send button is an arrow: its tool tip names it. */
  private JButton sendButton() {
    return componentsOf(chat, JButton.class)
        .filter(button -> "Send".equals(button.getToolTipText()))
        .findFirst()
        .orElseThrow();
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
