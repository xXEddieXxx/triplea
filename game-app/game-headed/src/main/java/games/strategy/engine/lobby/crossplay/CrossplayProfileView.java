package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.framework.startup.ui.Pill;
import games.strategy.engine.lobby.crossplay.CrossplayAchievements.Badge;
import games.strategy.engine.lobby.crossplay.CrossplayAchievements.Scenario;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Achievement;
import games.strategy.engine.lobby.crossplay.CrossplayClient.MapProgress;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Profile;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ProfileUpdate;
import games.strategy.engine.lobby.crossplay.CrossplayClient.RecentGame;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Stats;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Username;
import games.strategy.engine.lobby.crossplay.CrossplayProfiles.Requests;
import games.strategy.engine.lobby.ui.GameBoard;
import games.strategy.engine.lobby.ui.GameBoard.Entry;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.io.Serial;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * The profile of a player of TripleA Mobile, as the app shows it: the picture, the name and the
 * status, the rating and the games against players, the games against the AI apart from them (so
 * that wins against the AI do not raise the win rate), the badges earned, the maps played and the
 * last games. Another player can be asked to be a friend, blocked and reported; on the player's own
 * profile the status and the icon ({@link CrossplayIconPicker}) can be changed. Reads the profile
 * when it is created.
 */
final class CrossplayProfileView extends JPanel {
  @Serial private static final long serialVersionUID = 5127744306918217643L;

  /** The longest status the server takes, in code points. */
  private static final int MAX_STATUS = 60;

  /** With fewer rated games a rating is still settling. */
  private static final int PROVISIONAL_GAMES = 20;

  private static final int AVATAR_SIZE = 88;
  private static final String SEPARATOR = "  ·  ";
  private static final List<String> GAME_COLUMNS = List.of("Game", "Result", "Rating");
  private static final Pattern ROMAN_NUMERAL = Pattern.compile("[ivx]+", Pattern.CASE_INSENSITIVE);
  private static final Pattern CAMEL_CASE_GAP = Pattern.compile("(?<=[a-z])(?=[A-Z])");

  private final transient CrossplaySession session;
  private final transient CrossplayPlayerIcons icons;
  private final transient Runnable changed;
  private final transient Consumer<String> report;
  private final transient Function<RecentGame, String> mapPicture;
  private final transient Requests requests = new Requests();
  private final transient MapPreviews previews = new MapPreviews(Size.ROW);
  private final JScrollPane scroll = SwingComponents.newJScrollPane(new JPanel());

  /**
   * @param changed Runs on the event thread after the player changed something others see.
   * @param report Opens the report dialog for a username.
   * @param mapPicture The picture of a game's map if it is installed, else empty.
   */
  CrossplayProfileView(
      final CrossplaySession session,
      final CrossplayPlayerIcons icons,
      final Runnable changed,
      final Consumer<String> report,
      final Function<RecentGame, String> mapPicture,
      final String username) {
    super(new BorderLayout());
    this.session = session;
    this.icons = icons;
    this.changed = changed;
    this.report = report;
    this.mapPicture = mapPicture;
    requests.message().setBorder(BorderFactory.createEmptyBorder(8, 20, 0, 20));
    add(requests.message(), BorderLayout.NORTH);
    add(scroll, BorderLayout.CENTER);
    requests.ask(
        () -> session.call((api, token) -> api.profile(token, username)), this::showProfile);
  }

  /**
   * As a page of the desktop: a band with picture, name, status, rating and what the player can do
   * at the top; below it, one section under the other, the statistics, the badges, the recent games
   * as a match history and the maps.
   */
  private void showProfile(final Profile profile) {
    // every other place that shows the player follows
    icons.learn(profile.username(), profile.icon());
    final Actions actions =
        profile.username().equalsIgnoreCase(session.getUsername())
            ? newOwnActions(profile)
            : new Actions(newActions(profile.username()), Box.createVerticalStrut(0));
    // one column of sections as in the app: side by side, a narrow page cut the statistics short
    final List<JComponent> rows = new ArrayList<>(List.of(newHeader(profile, actions)));
    rows.addAll(newStats(profile));
    rows.addAll(newAchievements(profile));
    rows.addAll(newRecentGames(profile));
    rows.addAll(newMaps(profile));
    showColumn(rows);
  }

  /**
   * What the player can do on a profile.
   *
   * @param buttons At the right of the band.
   * @param below Under the band's line, eg the status being edited.
   */
  private record Actions(JComponent buttons, Component below) {}

  private static JComponent newHeader(final Profile profile, final Actions actions) {
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 4));
    texts.setOpaque(false);
    texts.add(CrossplayProfiles.newTitle(profile.username(), 8));
    if (!profile.status().isBlank()) {
      texts.add(CrossplayProfiles.newNote(profile.status()));
    }
    texts.add(
        CrossplayProfiles.newLine(
            Pill.newAccented("Rating " + profile.ratingOrStart()),
            Pill.newQuiet(profile.ratedGames() + " rated games")));
    // beside the middle of the picture, not spread over its height
    final JPanel beside = new JPanel(new GridBagLayout());
    beside.setOpaque(false);
    beside.add(
        texts,
        new GridBagConstraintsBuilder(0, 0)
            .weightX(1)
            .fill(GridBagConstraintsFill.HORIZONTAL)
            .build());
    final JPanel line = new JPanel(new BorderLayout(20, 0));
    line.setOpaque(false);
    line.add(
        new JLabel(CrossplayIcons.avatar(profile.username(), profile.icon(), AVATAR_SIZE)),
        BorderLayout.WEST);
    line.add(beside, BorderLayout.CENTER);
    line.add(OnlineUi.centeredVertically(actions.buttons()), BorderLayout.EAST);
    final Surface band = new Surface(new BorderLayout(0, 8), OnlineUi.surface());
    band.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
    band.add(line, BorderLayout.CENTER);
    band.add(actions.below(), BorderLayout.SOUTH);
    return band;
  }

  /** The player's own profile: the status and the icon can be changed. */
  private Actions newOwnActions(final Profile profile) {
    final JTextField status = new JTextField(profile.status(), 26);
    status.addActionListener(e -> saveStatus(status.getText()));
    final JButton save = CrossplayProfiles.newButton("Save", () -> saveStatus(status.getText()));
    LookAndFeel.setPrimaryButtonStyle(save);
    final JPanel editor = new JPanel(new BorderLayout(0, 4));
    editor.setOpaque(false);
    editor.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    editor.add(
        CrossplayProfiles.newLine(
            status, save, CrossplayProfiles.newButton("Cancel", () -> editor.setVisible(false))),
        BorderLayout.NORTH);
    editor.add(
        CrossplayProfiles.newNote("Up to " + MAX_STATUS + " characters; empty for no status"),
        BorderLayout.SOUTH);
    editor.setVisible(false);
    return new Actions(
        CrossplayProfiles.newLine(
            CrossplayProfiles.newButton(
                "Edit status",
                () -> {
                  editor.setVisible(true);
                  status.requestFocusInWindow();
                }),
            CrossplayProfiles.newButton("Change icon", () -> showIconPicker(profile))),
        editor);
  }

  private void saveStatus(final String text) {
    final String status = text.strip();
    if (status.codePointCount(0, status.length()) > MAX_STATUS) {
      requests.say("A status has at most " + MAX_STATUS + " characters");
      return;
    }
    update(new ProfileUpdate(null, status));
  }

  private void update(final ProfileUpdate update) {
    requests.ask(
        () -> session.call((api, token) -> api.updateProfile(token, update)),
        saved -> {
          showProfile(saved);
          requests.say("Profile saved");
          changed.run();
        });
  }

  /** In place of the profile, with the way back to it; a picked icon is sent at once. */
  private void showIconPicker(final Profile profile) {
    showColumn(
        List.of(
            CrossplayProfiles.newLine(
                CrossplayProfiles.newButton("Back to profile", () -> showProfile(profile))),
            CrossplayIconPicker.newPicker(
                profile,
                CrossplayIconPicker.iconIds(),
                icon -> update(new ProfileUpdate(icon, null)),
                requests::say)));
  }

  private void showColumn(final List<? extends JComponent> rows) {
    scroll.setViewportView(CrossplayProfiles.newPage(CrossplayProfiles.newColumn(rows)));
  }

  /** Another player's profile. */
  private JComponent newActions(final String player) {
    final JButton addFriend =
        CrossplayProfiles.newButton(
            "Add friend",
            () ->
                send(
                    (api, token) -> api.requestFriend(token, new Username(player)),
                    "Request sent."));
    LookAndFeel.setPrimaryButtonStyle(addFriend);
    return CrossplayProfiles.newLine(
        addFriend,
        CrossplayProfiles.newButton("Block", () -> block(player)),
        CrossplayProfiles.newButton("Report", () -> report.accept(player)));
  }

  private void send(final BiConsumer<CrossplayClient, String> request, final String done) {
    requests.tell(
        () -> session.run(request),
        () -> {
          requests.say(done);
          changed.run();
        });
  }

  private void block(final String player) {
    final int answer =
        JOptionPane.showConfirmDialog(
            this,
            "Block "
                + player
                + "? You will not see each other's messages and cannot invite each other.",
            "Block",
            JOptionPane.OK_CANCEL_OPTION);
    if (answer == JOptionPane.OK_OPTION) {
      send((api, token) -> api.block(token, new Username(player)), "Blocked.");
    }
  }

  private static List<JComponent> newStats(final Profile profile) {
    final List<JComponent> rows = new ArrayList<>();
    rows.add(CrossplayProfiles.newSection("Versus players"));
    final JPanel tiles = newTiles(profile.stats());
    // the rating leads the games against players
    tiles.add(newTile(String.valueOf(profile.ratingOrStart()), "Rating"), 0);
    rows.add(tiles);
    if (profile.ratedGames() < PROVISIONAL_GAMES) {
      rows.add(
          CrossplayProfiles.newNote(
              "The rating is provisional: "
                  + profile.ratedGames()
                  + " of "
                  + PROVISIONAL_GAMES
                  + " rated games"));
    }
    newOtherOutcomes(profile.stats()).ifPresent(rows::add);
    final Stats ai = profile.aiStats();
    if (ai != null && ai.played() > 0) {
      rows.add(CrossplayProfiles.newSection("Versus AI"));
      rows.add(newTiles(ai));
      newOtherOutcomes(ai).ifPresent(rows::add);
    }
    final Stats favourites = profile.stats().played() > 0 || ai == null ? profile.stats() : ai;
    final String mostPlayed =
        join(
            Optional.ofNullable(favourites.mostPlayedMap())
                .map(CrossplayProfileView::mapTitle)
                .orElse(""),
            Optional.ofNullable(favourites.mostPlayedNation())
                .map(CrossplayProfileView::nationName)
                .orElse(""));
    if (!mostPlayed.isEmpty()) {
      rows.add(CrossplayProfiles.newSection("Most played"));
      rows.add(CrossplayProfiles.newText(mostPlayed));
    }
    return rows;
  }

  /** Played, won and the win rate, side by side. */
  private static JPanel newTiles(final Stats stats) {
    final JPanel tiles = new JPanel(new GridLayout(1, 0, 8, 0));
    tiles.add(newTile(String.valueOf(stats.played()), "Played"));
    tiles.add(newTile(String.valueOf(stats.won()), "Won"));
    // draws and abandoned games count for neither side
    final boolean decided = stats.won() + stats.lost() + stats.resigned() > 0;
    tiles.add(
        newTile(
            decided ? String.format(Locale.ROOT, "%.0f %%", stats.winRate() * 100) : "–",
            "Win rate"));
    return tiles;
  }

  private static JPanel newTile(final String value, final String name) {
    final JLabel caption = CrossplayProfiles.newNote(name);
    LookAndFeel.setSmallStyle(caption);
    final JPanel tile = new JPanel(new GridLayout(0, 1, 0, 2));
    tile.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
    LookAndFeel.setCardStyle(tile);
    tile.add(CrossplayProfiles.newTitle(value, 6));
    tile.add(caption);
    return tile;
  }

  /** How the other games ended, only what happened; none if nothing did. */
  private static Optional<JComponent> newOtherOutcomes(final Stats stats) {
    final List<Pill> pills =
        Stream.of(
                stats.lost() + " lost",
                stats.draws() + " draws",
                stats.resigned() + " resigned",
                stats.abandoned() + " abandoned")
            .filter(outcome -> !outcome.startsWith("0 "))
            .map(Pill::newQuiet)
            .toList();
    return pills.isEmpty()
        ? Optional.empty()
        : Optional.of(CrossplayProfiles.newLine(pills.toArray(JComponent[]::new)));
  }

  /** The badges earned, oldest first; a badge of a newer server, which has no name here, not. */
  private static List<JComponent> newAchievements(final Profile profile) {
    final List<Achievement> earned = Optional.ofNullable(profile.achievements()).orElse(List.of());
    final List<String> generalIds = CrossplayAchievements.GENERAL.stream().map(Badge::id).toList();
    final long general = earned.stream().map(Achievement::id).filter(generalIds::contains).count();
    final List<JComponent> rows = new ArrayList<>();
    rows.add(
        CrossplayProfiles.newSection(
            "Achievements (" + general + " / " + CrossplayAchievements.GENERAL.size() + ")"));
    if (earned.isEmpty()) {
      rows.add(CrossplayProfiles.newNote("No achievements yet"));
    }
    // a grid of badges, two in a row
    final JPanel badges = new JPanel(new GridLayout(0, 2, 8, 8));
    earned.forEach(
        achievement ->
            CrossplayAchievements.badge(achievement.id())
                .map(
                    badge ->
                        newBadge(
                            badge.name(),
                            join(badge.description(), "earned " + date(achievement.unlockedAt()))))
                .ifPresent(badges::add));
    if (badges.getComponentCount() > 0) {
      rows.add(badges);
    }
    return rows;
  }

  /** A badge as a small card: the trophy, its name and, cut short, what it is for. */
  private static JComponent newBadge(final String name, final String about) {
    final JPanel card = new JPanel(new BorderLayout(8, 0));
    LookAndFeel.setCardStyle(card);
    card.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
    card.setToolTipText(about);
    card.add(new JLabel(OnlineUi.newIcon(Glyph.TROPHY, 22)), BorderLayout.WEST);
    card.add(newEntry(name, about), BorderLayout.CENTER);
    return card;
  }

  /** The scenarios the player finished a game on, the one with the most wins first. */
  private static List<JComponent> newMaps(final Profile profile) {
    final List<MapProgress> maps = Optional.ofNullable(profile.maps()).orElse(List.of());
    if (maps.isEmpty()) {
      return List.of();
    }
    final List<JComponent> rows = new ArrayList<>();
    rows.add(CrossplayProfiles.newSection("Maps"));
    maps.stream()
        .sorted(Comparator.comparingInt(MapProgress::wins).reversed())
        .map(CrossplayProfileView::newMap)
        .forEach(rows::add);
    return rows;
  }

  private static JComponent newMap(final MapProgress progress) {
    final Optional<Scenario> scenario = CrossplayAchievements.scenario(progress.key());
    final String wonWith =
        progress.wonWith().stream()
            .map(CrossplayProfileView::nationName)
            .collect(Collectors.joining(", "));
    return newEntry(
        scenario.map(Scenario::name).orElse(progress.key()),
        join(
            progress.wins() == 1 ? "1 win" : progress.wins() + " wins",
            wonWith.isEmpty() ? "" : "won with " + wonWith,
            scenario
                .map(
                    played ->
                        progress.wonWith().size() + " of " + played.nations().size() + " nations")
                .orElse("")));
  }

  /** A name with a quiet line about it below. */
  private static JComponent newEntry(final String name, final String about) {
    final JPanel entry = new JPanel(new GridLayout(0, 1, 0, 1));
    // what it lies on shows through, eg a badge's card
    entry.setOpaque(false);
    entry.add(CrossplayProfiles.newTitle(name, 0));
    entry.add(CrossplayProfiles.newNote(about));
    return entry;
  }

  /**
   * The last games across the page as the board's table of games, a match history: a row each with
   * the map's picture, the game's name and below it the player's nations, the map and the day; how
   * it ended and the rating change in their columns.
   */
  private List<JComponent> newRecentGames(final Profile profile) {
    final List<RecentGame> games = Optional.ofNullable(profile.recentGames()).orElse(List.of());
    final List<JComponent> rows = new ArrayList<>();
    rows.add(CrossplayProfiles.newSection("Recent games"));
    if (games.isEmpty()) {
      rows.add(CrossplayProfiles.newNote("No finished games yet"));
    } else {
      rows.add(
          GameBoard.newTable(previews, GAME_COLUMNS, games.stream().map(this::entryOf).toList()));
    }
    return rows;
  }

  private Entry entryOf(final RecentGame game) {
    final String map = mapTitle(game.mapName());
    return Entry.builder()
        .title(game.gameName())
        .picture(mapPicture.apply(game))
        .status(
            join(
                game.nations().stream()
                    .map(CrossplayProfileView::nationName)
                    .collect(Collectors.joining(", ")),
                map.equalsIgnoreCase(game.gameName()) ? "" : map,
                game.vsAi() ? "vs AI" : "",
                date(game.endedAt())))
        .cell(capitalized(game.result()))
        // the sign carries the meaning; an unrated game changed nothing
        .cell(
            Optional.ofNullable(game.ratingChange())
                .map(change -> change < 0 ? "−" + -change : "+" + change)
                .orElse("–"))
        .build();
  }

  /** A map by its folder, eg "World War II V3" for world_war_ii_v3. */
  private static String mapTitle(final String mapName) {
    return Stream.of(mapName.replace('_', ' ').split(" "))
        .map(
            word ->
                ROMAN_NUMERAL.matcher(word).matches()
                    ? word.toUpperCase(Locale.ROOT)
                    : capitalized(word))
        .collect(Collectors.joining(" "));
  }

  private static String capitalized(final String word) {
    return word.isEmpty()
        ? word
        : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
  }

  /** A nation in words, eg "UK Pacific" or "United Kingdom". */
  private static String nationName(final String nation) {
    return CAMEL_CASE_GAP.matcher(nation.replace('_', ' ')).replaceAll(" ");
  }

  private static String date(final long millis) {
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
  }

  private static String join(final String... parts) {
    return Stream.of(parts).filter(part -> !part.isBlank()).collect(Collectors.joining(SEPARATOR));
  }
}
