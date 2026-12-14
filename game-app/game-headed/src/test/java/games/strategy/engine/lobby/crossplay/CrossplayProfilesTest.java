package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Profile;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Stats;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayProfilesTest {
  private static final String AUTHORIZATION = "Authorization";
  private static final Duration SOON = Duration.ofSeconds(10);
  private static final String BOB =
      "{\"username\":\"bob\",\"icon\":\"flag:Germans\",\"status\":\"Tanks first\","
          + "\"stats\":{\"played\":12,\"won\":6,\"lost\":3,\"resigned\":1,\"winRate\":0.6,"
          + "\"mostPlayedMap\":\"big_world\",\"mostPlayedNation\":\"Germans\",\"draws\":2},"
          + "\"recentGames\":[{\"id\":\"g1\",\"mapName\":\"big_world\","
          + "\"gameName\":\"Big World : 1942\",\"nations\":[\"Germans\"],\"result\":\"won\","
          + "\"endedAt\":1700000000000,\"replay\":true,\"ratingChange\":12}],"
          + "\"rating\":1312,\"ratedGames\":7,"
          + "\"achievements\":[{\"id\":\"first_victory\",\"unlockedAt\":1700000000000}],"
          + "\"winsByNation\":{\"Germans\":6},"
          + "\"maps\":[{\"key\":\"bigworld:1942\",\"wins\":6,\"wonWith\":[\"Germans\"]}]}";

  private final WireMockServer server = new WireMockServer(0);
  private final AtomicInteger changes = new AtomicInteger();
  private final List<String> reported = new ArrayList<>();
  private final List<String> picturesAskedFor = new ArrayList<>();
  private final Map<String, JComponent> pages = new LinkedHashMap<>();
  private CrossplaySession session;
  private CrossplayPlayerIcons icons;
  private CrossplayProfiles profiles;

  @BeforeEach
  void givenServerAndAliceSignedIn() {
    server.start();
    session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null));
    icons = new CrossplayPlayerIcons(session, () -> {});
    // known, so that showing alice asks the server for nothing
    icons.learn("alice", CrossplayIcons.DEFAULT);
    profiles =
        new CrossplayProfiles(
            pages::put,
            session,
            icons,
            changes::incrementAndGet,
            () -> {},
            reported::add,
            game -> {
              picturesAskedFor.add(game.mapName());
              return "";
            });
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("A profile shows the status, the rating and the games of the player")
  @Test
  void profileShowsThePlayer() throws Exception {
    givenProfileOfBob();

    final CrossplayProfileView view = onEventThread(() -> profiles.newProfileView("bob"));

    await()
        .atMost(SOON)
        .untilAsserted(
            () ->
                assertThat(labelTexts(view))
                    .as("name and status, rating and tiles, the other outcomes, badge and game")
                    .contains(
                        "bob",
                        "Tanks first",
                        "1312",
                        "The rating is provisional: 7 of 20 rated games",
                        "12",
                        "60 %",
                        "3 lost",
                        "2 draws",
                        "1 resigned",
                        "Big World  ·  Germans",
                        "First Victory",
                        "6 wins  ·  won with Germans  ·  1 of 6 nations",
                        "Big World : 1942"));
    assertThat(buttonTexts(view))
        .as("another player's profile cannot be edited")
        .containsExactly("Add friend", "Block", "Report");
  }

  @DisplayName("Recent games are the board's table: map picture, name, nations, result, rating")
  @Test
  void recentGamesAreTableRows() throws Exception {
    givenProfileOfBob();

    final CrossplayProfileView view = onEventThread(() -> profiles.newProfileView("bob"));

    await().atMost(SOON).until(() -> labelTexts(view).contains("Big World : 1942"));
    final List<String> texts = labelTexts(view);
    final List<String> history = texts.subList(texts.indexOf("RECENT GAMES"), texts.size());
    assertThat(history)
        .as("below its heading the columns, then the game's name, its result and rating change")
        .containsSubsequence("GAME", "RESULT", "RATING", "Big World : 1942", "Won", "+12");
    assertThat(history)
        .as("under the name the player's nations and the map; the day in the player's language")
        .anyMatch(text -> text.startsWith("Germans  ·  Big World  ·  "));
    assertThat(picturesAskedFor)
        .as("the picture of the game's map, if it is installed")
        .containsExactly("big_world");
  }

  @DisplayName("A profile is one column of sections, so a narrow page keeps the statistics whole")
  @Test
  void sectionsAreOneColumn() throws Exception {
    givenProfileOfBob();

    final CrossplayProfileView view = onEventThread(() -> profiles.newProfileView("bob"));

    await().atMost(SOON).until(() -> labelTexts(view).contains("RECENT GAMES"));
    assertThat(
            componentsOf(view, JLabel.class)
                .filter(
                    label ->
                        List.of("VERSUS PLAYERS", "ACHIEVEMENTS (1 / 10)", "RECENT GAMES", "MAPS")
                            .contains(String.valueOf(label.getText())))
                .map(Component::getParent)
                .distinct()
                .count())
        .as("statistics, badges, games and maps one under the other, not side by side")
        .isEqualTo(1);
  }

  @DisplayName("Profiles and the top players open as pages of the screen, not as windows")
  @Test
  void profilesArePages() throws Exception {
    givenProfileOfBob();

    SwingUtilities.invokeAndWait(
        () -> {
          profiles.showProfile("bob");
          profiles.showProfile("alice");
          profiles.showLeaderboard();
        });

    assertThat(pages.keySet())
        .as("each by its title, the player's own as hers")
        .containsExactly("bob", "My profile", "Top players");
  }

  @DisplayName("Another player can be reported and asked to be a friend from the profile")
  @Test
  void reportAndAddFriend() throws Exception {
    givenProfileOfBob();
    server.stubFor(post(urlEqualTo("/friends/requests")).willReturn(aResponse().withStatus(204)));
    final CrossplayProfileView view = onEventThread(() -> profiles.newProfileView("bob"));
    await().atMost(SOON).until(() -> buttonTexts(view).contains("Report"));

    click(view, button -> "Report".equals(button.getText()));
    click(view, button -> "Add friend".equals(button.getText()));

    await()
        .atMost(SOON)
        .untilAsserted(() -> assertThat(changes).as("the friends are read again").hasValue(1));
    server.verify(
        postRequestedFor(urlEqualTo("/friends/requests"))
            .withRequestBody(equalToJson("{\"username\":\"bob\"}")));
    assertThat(labelTexts(view)).as("the server took the request").contains("Request sent.");
    assertThat(reported).as("the report dialog is someone else's").containsExactly("bob");
  }

  @DisplayName("Picking an icon on the player's own profile sends it and shows it everywhere")
  @Test
  void pickingAnIconSendsIt() throws Exception {
    server.stubFor(
        get(urlEqualTo("/users/alice/profile"))
            .willReturn(okJson(profileOfAlice(CrossplayIcons.DEFAULT))));
    server.stubFor(
        put(urlEqualTo("/account/profile")).willReturn(okJson(profileOfAlice("flag:Japanese"))));
    final CrossplayProfileView view = onEventThread(() -> profiles.newProfileView("alice"));
    await().atMost(SOON).until(() -> buttonTexts(view).contains("Change icon"));

    click(view, button -> "Change icon".equals(button.getText()));
    click(view, button -> "flag:Japanese".equals(button.getName()));

    await()
        .atMost(SOON)
        .untilAsserted(() -> assertThat(changes).as("the lists show the player again").hasValue(1));
    server.verify(
        putRequestedFor(urlEqualTo("/account/profile"))
            .withHeader(AUTHORIZATION, equalTo("Bearer a1"))
            .withRequestBody(equalToJson("{\"icon\":\"flag:Japanese\"}")));
    assertThat(onEventThread(() -> icons.of("alice")))
        .as("every place that shows alice has the new icon")
        .contains("flag:Japanese");
    assertThat(buttonTexts(view))
        .as("back on the profile, which is the player's own")
        .containsExactly("Edit status", "Change icon", "Save", "Cancel");
  }

  @DisplayName("A locked icon says what it needs and is not picked")
  @Test
  void lockedIconSaysWhatItNeeds() {
    final Profile beginner = profile().winsByNation(Map.of()).build();
    final List<String> picked = new ArrayList<>();
    final List<String> said = new ArrayList<>();
    final JPanel picker =
        CrossplayIconPicker.newPicker(
            beginner,
            List.of("flag:Germans", "unit:Germans/infantry", "unit:Germans/bomber"),
            picked::add,
            said::add);

    componentsOf(picker, JButton.class).forEach(JButton::doClick);

    assertThat(picked)
        .as("the nation's units come first; infantry and flags need no games")
        .containsExactly("unit:Germans/infantry", "flag:Germans");
    assertThat(said)
        .as("the bomber, without a game against players")
        .containsExactly("Locked: 5 games against players");
    assertThat(labelTexts(picker))
        .as("the group says what unlocks next")
        .contains("Bomber: 5 games against players");
  }

  @DisplayName("Nothing is locked for the icon the player has, nor on a server without counts")
  @Test
  void whatIsNeverLocked() {
    assertThat(
            List.of(
                CrossplayIconPicker.lock(
                    "unit:Germans/bomber", profile().winsByNation(Map.of()).build()),
                CrossplayIconPicker.lock(
                    "unit:Germans/bomber",
                    profile().icon("unit:Germans/bomber").winsByNation(Map.of()).build()),
                CrossplayIconPicker.lock("unit:Germans/bomber", profile().build())))
        .as("locked for a beginner; kept by who has it; an older server decides alone")
        .extracting(OptionalInt::isPresent)
        .containsExactly(true, false, false);
  }

  @DisplayName("The icons are grouped as in the app: nations first, then flags and neutral units")
  @Test
  void iconGroups() {
    final List<String> iconIds = CrossplayIconPicker.iconIds();

    assertThat(iconIds).as("the list of the app").hasSize(130);
    assertThat(CrossplayIconPicker.groups(iconIds).keySet())
        .as("the default icon has a group of its own")
        .containsExactly(
            "",
            "Americans",
            "British",
            "Chinese",
            "French",
            "Germans",
            "Italians",
            "Japanese",
            "Russians",
            "Flags",
            "Units");
  }

  @DisplayName("The top players are listed by rank, and a chosen one's profile opens")
  @Test
  void leaderboard() throws Exception {
    server.stubFor(
        get(urlEqualTo("/leaderboard"))
            .willReturn(
                okJson(
                    "{\"entries\":[{\"username\":\"carol\",\"icon\":\"flag:British\","
                        + "\"rating\":1510,\"ratedGames\":31},{\"username\":\"bob\","
                        + "\"icon\":\"emblem:default\",\"rating\":1312,\"ratedGames\":7}]}")));
    final List<String> opened = new ArrayList<>();
    final CrossplayLeaderboard board =
        onEventThread(() -> new CrossplayLeaderboard(session, opened::add));
    await().atMost(SOON).until(() -> board.getRows().getModel().getSize() == 2);

    SwingUtilities.invokeAndWait(
        () -> {
          board.getRows().setSelectedIndex(1);
          board.openSelected();
        });

    assertThat(opened).as("the second of the server's list").containsExactly("bob");
  }

  @DisplayName("A new password keeps the player signed in, with the tokens the server answers")
  @Test
  void changingThePassword() throws Exception {
    givenAccountOfAlice();
    server.stubFor(
        post(urlEqualTo("/account/password"))
            .withRequestBody(
                equalToJson("{\"oldPassword\":\"old secret\",\"newPassword\":\"new secret\"}"))
            .willReturn(
                okJson(
                    "{\"accessToken\":\"a2\",\"refreshToken\":\"r2\",\"expiresInSeconds\":900,"
                        + "\"username\":\"alice\"}")));
    final CrossplayAccount account =
        onEventThread(() -> new CrossplayAccount(session, icons, () -> {}));
    await().atMost(SOON).until(() -> buttonTexts(account).contains("Change password"));

    SwingUtilities.invokeAndWait(
        () -> {
          final List<JPasswordField> passwords =
              componentsOf(account, JPasswordField.class).toList();
          passwords.get(0).setText("old secret");
          passwords.get(1).setText("new secret");
        });
    click(account, button -> "Change password".equals(button.getText()));

    await()
        .atMost(SOON)
        .untilAsserted(
            () ->
                assertThat(session.accessToken())
                    .as("every older token stopped working with the change")
                    .isEqualTo("a2"));
    assertThat(labelTexts(account))
        .as("a server that sends no mail offers no e-mail address")
        .contains("PASSWORD")
        .doesNotContain("E-MAIL");
  }

  @DisplayName("Deleting the account sends the password and ends the sign-in")
  @Test
  void deletingTheAccount() throws Exception {
    givenAccountOfAlice();
    server.stubFor(
        delete(urlEqualTo("/account"))
            .withRequestBody(equalToJson("{\"password\":\"secret\"}"))
            .willReturn(aResponse().withStatus(204)));
    final AtomicInteger deleted = new AtomicInteger();
    final CrossplayAccount account =
        onEventThread(() -> new CrossplayAccount(session, icons, deleted::incrementAndGet));
    await().atMost(SOON).until(() -> buttonTexts(account).contains("Delete account..."));

    SwingUtilities.invokeAndWait(() -> account.delete("secret"));

    await()
        .atMost(SOON)
        .untilAsserted(
            () -> assertThat(deleted).as("the page shows the sign-in again").hasValue(1));
  }

  private void givenProfileOfBob() {
    server.stubFor(
        get(urlEqualTo("/users/bob/profile"))
            .withHeader(AUTHORIZATION, equalTo("Bearer a1"))
            .willReturn(okJson(BOB)));
  }

  /** As a server without mail answers. */
  private void givenAccountOfAlice() {
    server.stubFor(get(urlEqualTo("/server/features")).willReturn(okJson("{\"email\":false}")));
    server.stubFor(get(urlEqualTo("/account")).willReturn(okJson("{\"username\":\"alice\"}")));
  }

  /** As a server that leaves out what has its default: no games, and nothing about locks. */
  private static String profileOfAlice(final String icon) {
    return "{\"username\":\"alice\",\"icon\":\"" + icon + "\",\"status\":\"\",\"stats\":{}}";
  }

  /** Alice without a game. */
  private static Profile.ProfileBuilder profile() {
    return Profile.builder()
        .username("alice")
        .icon(CrossplayIcons.DEFAULT)
        .status("")
        .stats(Stats.builder().build());
  }

  private static <T> T onEventThread(final Supplier<T> action) throws Exception {
    final AtomicReference<T> result = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> result.set(action.get()));
    return result.get();
  }

  private static void click(final Container container, final Predicate<JButton> which)
      throws Exception {
    SwingUtilities.invokeAndWait(
        () ->
            componentsOf(container, JButton.class)
                .filter(which)
                .findFirst()
                .orElseThrow()
                .doClick());
  }

  private static List<String> labelTexts(final Container container) {
    return componentsOf(container, JLabel.class).map(JLabel::getText).toList();
  }

  /** The buttons with a title: not the icons of the picker nor the arrows of a scroll bar. */
  private static List<String> buttonTexts(final Container container) {
    return componentsOf(container, JButton.class)
        .map(JButton::getText)
        .filter(text -> text != null && !text.isEmpty())
        .toList();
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
