package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviewBox;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Accept;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Draw;
import games.strategy.engine.lobby.crossplay.CrossplayClient.EndOffer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Join;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Leave;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Password;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Ready;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.SeatUpdate;
import games.strategy.engine.lobby.crossplay.CrossplayNewGame.SeatChoice;
import games.strategy.engine.lobby.ui.ChatDock;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Column;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import games.strategy.engine.lobby.ui.OnlineUi.Tone;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.Serial;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * A game of the TripleA Mobile server as a page, laid out as the app's game room: the map's picture
 * with the game's name, its settings in one line, its nations under their alliances with who plays
 * each, and at the bottom what the player can do. A wide page has a band at the top with picture,
 * name, state, settings and actions, and the nations as cards side by side. The game's chat is the
 * screen's ({@link ChatDock}), opened here for who holds a seat. While the players gather that is
 * taking and leaving a seat, Ready and, for the creator, who plays a nation and deleting the game;
 * while it runs giving up and ending it by agreement. One request at a time; what the server
 * refuses shows in its words.
 */
final class CrossplayGamePanel extends JPanel {
  @Serial private static final long serialVersionUID = 4406183652208547331L;

  private static final String LOBBY = CrossplayCards.LOBBY;
  private static final String RUNNING = CrossplayCards.RUNNING;
  private static final String OPEN_SEAT = CrossplayCards.OPEN_SEAT;
  private static final String HUMAN_SEAT = CrossplayCards.HUMAN_SEAT;
  private static final int HERO_HEIGHT = 132;
  private static final int FLAG_SIZE = 36;
  private static final int HOLDER_AVATAR_SIZE = 20;

  /** From this width on the page has the band at the top and the nations side by side. */
  private static final int BAND_WIDTH = 700;

  /** The room a nation's card takes on a wide page. */
  private static final int NATION_WIDTH = 300;

  private static final Dimension BAND_PICTURE = new Dimension(260, 160);

  /** What answers an open offer to end the game; shown under the offer. */
  private static final Set<GameAction> OFFER_ANSWERS =
      Set.of(GameAction.TAKE_BACK_OFFER, GameAction.ACCEPT_OFFER, GameAction.DECLINE_OFFER);

  /** What a player can do with a nation of a game that has not started. */
  enum SeatAction {
    TAKE,
    LEAVE,
    ASSIGN
  }

  /** What a player can do with a game as a whole, in the order of the buttons. */
  enum GameAction {
    READY,
    NOT_READY,
    DELETE,
    OFFER_DRAW,
    OFFER_CANCEL,
    TAKE_BACK_OFFER,
    ACCEPT_OFFER,
    DECLINE_OFFER,
    RESIGN
  }

  private final transient CrossplaySession session;
  private final transient CrossplayPlayerIcons icons;
  private final transient Runnable changed;
  private final transient Consumer<String> showProfile;
  private final transient Runnable closed;
  private final transient Function<Game, String> pictureUrl;
  private final transient Consumer<Path> viewSave;
  private final transient Consumer<Game> play;
  private final transient MapPreviews previews = new MapPreviews(Size.DETAILS);
  private final CrossplayChat chat;
  private final Column body = new Column();
  private final JScrollPane bodyScroll = OnlineUi.newScroll(body);
  private final Column actions = new Column();

  /** Below the page on a narrow one: the actions, in reach however far the page scrolls. */
  private final JPanel actionsRoom = new JPanel(new BorderLayout());

  private final JTextArea problem = newNote("");

  /** The nations side by side, see {@link #nationColumns}. */
  private int columns = 1;

  /** The buttons that send a request: off while one runs. */
  private final transient List<AbstractButton> requestButtons = new ArrayList<>();

  /** The password games the player gave the password of, as the app knows them while it runs. */
  private final transient Set<String> unlocked = ConcurrentHashMap.newKeySet();

  private transient @Nullable Game game;
  private boolean busy;

  /**
   * @param chat The game's chat, shown by the screen; only who holds a seat is in it.
   * @param changed Runs on the event thread after an action changed a game: read the lists again.
   * @param showProfile Runs with the username of the player whose name was clicked.
   * @param closed Runs when the game is gone, eg the player deleted it.
   * @param pictureUrl The preview of a game's map if it is installed, else empty.
   * @param viewSave Opens a save file on the game's board to look at, on the event thread.
   * @param play Opens a running game on TripleA's board to play it, on the event thread.
   */
  CrossplayGamePanel(
      final CrossplaySession session,
      final CrossplayPlayerIcons icons,
      final CrossplayChat chat,
      final Runnable changed,
      final Consumer<String> showProfile,
      final Runnable closed,
      final Function<Game, String> pictureUrl,
      final Consumer<Path> viewSave,
      final Consumer<Game> play) {
    super(new BorderLayout());
    this.session = session;
    this.icons = icons;
    this.chat = chat;
    this.changed = changed;
    this.showProfile = showProfile;
    this.closed = closed;
    this.pictureUrl = pictureUrl;
    this.viewSave = viewSave;
    this.play = play;
    problem.setForeground(OnlineUi.lost());
    problem.setVisible(false);
    // a column keeps itself in the middle
    actionsRoom.setBorder(BorderFactory.createEmptyBorder(6, 0, 8, 0));
    actionsRoom.add(actions);
    add(bodyScroll, BorderLayout.CENTER);
    add(actionsRoom, BorderLayout.SOUTH);
    addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            final int fitting = nationColumns(getWidth());
            final Game shown = game;
            // only a change of the layout builds the page anew
            if (fitting != columns) {
              columns = fitting;
              if (shown != null) {
                build(shown, bodyScroll.getVerticalScrollBar().getValue());
              }
            }
          }
        });
  }

  /**
   * How many nations stand side by side on a page of this width: one below the other on a narrow
   * page, which also shows the game's picture, state and actions one below the other; two or three
   * on a wide one, under a band with all of these.
   */
  @VisibleForTesting
  static int nationColumns(final int width) {
    return width < BAND_WIDTH ? 1 : Math.clamp((width - 32) / NATION_WIDTH, 2, 3);
  }

  private boolean isWide() {
    return columns > 1;
  }

  /**
   * Shows a game; called again whenever the lists were read, so a game that did not change stays on
   * the screen as it is, with an open menu and the place the player scrolled to.
   */
  void show(final Game shown) {
    if (shown.equals(game)) {
      return;
    }
    final boolean sameGame = game != null && game.id().equals(shown.id());
    if (!sameGame) {
      showProblem("");
    }
    game = shown;
    if (CrossplayCards.hasSeat(shown, session.getUsername())) {
      chat.open("game:" + shown.id());
    } else {
      chat.close();
    }
    build(shown, sameGame ? bodyScroll.getVerticalScrollBar().getValue() : 0);
  }

  /** No game is shown any more. */
  void clear() {
    game = null;
    chat.close();
  }

  /** The profile pictures became known: paint the seats again. */
  void iconsChanged() {
    final Game shown = game;
    if (shown != null) {
      build(shown, bodyScroll.getVerticalScrollBar().getValue());
    }
    chat.iconsChanged();
  }

  private void build(final Game shown, final int scrolledTo) {
    final String player = session.getUsername();
    requestButtons.clear();
    body.removeAll();
    actions.removeAll();
    body.addGap(4);
    final ActionParts parts = newActionParts(shown, player);
    if (isWide()) {
      body.addRow(newBand(shown, player, parts));
    } else {
      body.addRow(new MapHero(shown));
      showStatus(shown, player);
      parts.offer().forEach(actions::addRow);
      actions.addRow(problem);
      actions.addRow(parts.buttons());
    }
    actionsRoom.setVisible(!isWide());
    showSeats(shown, player);
    body.addGap(12);
    requestButtons.forEach(button -> button.setEnabled(!busy));
    revalidate();
    repaint();
    // once the new rows have their places
    SwingUtilities.invokeLater(() -> bodyScroll.getVerticalScrollBar().setValue(scrolledTo));
  }

  /** Below the picture: how the game stands, its settings and the code to invite with. */
  private void showStatus(final Game shown, final String player) {
    final String status = CrossplayCards.statusLine(shown, player);
    if (!status.isEmpty()) {
      body.addGap(8);
      body.addRow(newLine(OnlineUi.newPill(status, Tone.QUIET)));
    }
    if (LOBBY.equals(shown.status()) && !shown.isMapReady()) {
      body.addRow(newNote("The server is still downloading the map."));
    }
    if (shown.error() != null) {
      final JTextArea error = newNote(shown.error());
      error.setForeground(OnlineUi.lost());
      body.addRow(error);
    }
    body.addGap(8);
    body.addRow(newSettingsRow(shown));
    if (shown.inviteCode() != null) {
      body.addGap(6);
      body.addRow(newInviteRow(shown.id() + ":" + shown.inviteCode()));
    }
  }

  /**
   * Fetches the latest save of the game and opens it on TripleA's board to look at: the server
   * plays the game, nothing runs on this computer.
   */
  @VisibleForTesting
  void openBoard(final Game shown) {
    if (busy) {
      return;
    }
    setBusy(true);
    showProblem("");
    CompletableFuture.supplyAsync(
            () -> CrossplaySaves.toFile(CrossplaySaves.latest(session, shown.id()).bytes()))
        .whenComplete(
            (file, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      setBusy(false);
                      if (error == null) {
                        viewSave.accept(file);
                      } else {
                        showProblem(CrossplaySession.describe(error));
                      }
                    }));
  }

  /** The game's settings in one line, as the app's row; changing them is only in the app. */
  private static JComponent newSettingsRow(final Game shown) {
    final Glyph glyph =
        switch (Optional.ofNullable(shown.visibility()).orElse("link")) {
          case "public" -> Glyph.GLOBE;
          case "friends" -> Glyph.PERSON;
          case "password" -> Glyph.LOCK;
          default -> Glyph.KEY;
        };
    final Surface row = Surface.newCard(OnlineUi.surface());
    row.add(new JLabel(OnlineUi.newIcon(glyph, 22)), BorderLayout.WEST);
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 2));
    texts.setOpaque(false);
    final JLabel title =
        OnlineUi.newText(Optional.ofNullable(shown.title()).orElse("Game settings"));
    title.setFont(title.getFont().deriveFont(Font.BOLD));
    texts.add(title);
    texts.add(OnlineUi.newQuietText(CrossplayCards.summary(shown)));
    row.add(texts, BorderLayout.CENTER);
    return row;
  }

  /** What a link game's player shares, the game and its code, as "Join with code" reads it. */
  private static JComponent newInviteRow(final String invite) {
    final JLabel code = OnlineUi.newPill(invite, Tone.QUIET);
    code.setIcon(OnlineUi.newIcon(Glyph.KEY, 16));
    return newLine(
        code,
        OnlineUi.newIconButton(
            Glyph.COPY,
            "Copy invite code",
            () ->
                Toolkit.getDefaultToolkit()
                    .getSystemClipboard()
                    .setContents(new StringSelection(invite), null)));
  }

  private static JPanel newLine(final JComponent... parts) {
    final JPanel line = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
    line.setOpaque(false);
    for (final JComponent part : parts) {
      line.add(part);
    }
    return line;
  }

  /** A text of several lines; a text area never reads its text as HTML. */
  private static JTextArea newNote(final String text) {
    final JTextArea note = new JTextArea(text);
    note.setEditable(false);
    note.setFocusable(false);
    note.setLineWrap(true);
    note.setWrapStyleWord(true);
    note.setOpaque(false);
    note.setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));
    note.setFont(UIManager.getFont("Label.font"));
    note.setForeground(LookAndFeel.getSecondaryTextColor());
    // a text area knows its height only for a width
    note.setSize(OnlineUi.COLUMN_WIDTH, Short.MAX_VALUE);
    return note;
  }

  /**
   * The nations under the heading "NATIONS · 3/5 TAKEN": those of an alliance of several nations
   * below a row of the alliance, the others below "Other nations".
   */
  private void showSeats(final Game shown, final String player) {
    final long taken =
        shown.seats().stream().filter(seat -> !OPEN_SEAT.equals(seat.kind())).count();
    body.addRow(OnlineUi.newHeading("Nations · " + taken + "/" + shown.seats().size() + " taken"));
    final Map<String, List<Seat>> alliances =
        shown.seats().stream()
            .filter(seat -> seat.team() != null && !seat.team().equals(seat.nation()))
            .collect(Collectors.groupingBy(Seat::team, LinkedHashMap::new, Collectors.toList()));
    alliances.values().removeIf(seats -> seats.size() < 2);
    alliances.forEach(
        (alliance, seats) -> {
          body.addGap(6);
          body.addRow(newAllianceRow(alliance, seats, player));
          addSeats(shown, seats, player);
        });
    final List<Seat> others =
        shown.seats().stream()
            .filter(seat -> alliances.values().stream().noneMatch(list -> list.contains(seat)))
            .toList();
    if (!alliances.isEmpty() && !others.isEmpty()) {
      body.addRow(OnlineUi.newHeading("Other nations"));
    }
    addSeats(shown, others, player);
  }

  /** One below the other on a narrow page, as cards side by side on a wide one. */
  private void addSeats(final Game shown, final List<Seat> seats, final String player) {
    if (!isWide()) {
      seats.forEach(
          seat ->
              body.addRow(newSeatRow(shown, seat, player, UIManager.getColor("Panel.background"))));
      return;
    }
    final JPanel grid = new JPanel(new GridLayout(0, columns, 8, 8));
    grid.setOpaque(false);
    seats.forEach(seat -> grid.add(newSeatRow(shown, seat, player, OnlineUi.surface())));
    body.addGap(6);
    body.addRow(grid);
  }

  private static JComponent newAllianceRow(
      final String alliance, final List<Seat> seats, final String player) {
    final Surface row = new Surface(new BorderLayout(8, 0), OnlineUi.surface());
    row.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    final JLabel name = OnlineUi.newTitle(CrossplayCards.displayName(alliance));
    name.setForeground(OnlineUi.highlight());
    row.add(name, BorderLayout.WEST);
    final JLabel holders = OnlineUi.newQuietText(CrossplayCards.alliance(seats, player));
    holders.setHorizontalAlignment(JLabel.TRAILING);
    row.add(holders, BorderLayout.CENTER);
    return row;
  }

  /**
   * A nation as the app's row: its flag, its name, who plays it, a pill of how far they are and,
   * where the player can do something with it, the arrow; a click on the row offers what can be
   * done.
   */
  private JComponent newSeatRow(
      final Game shown, final Seat seat, final String player, final Color color) {
    final JPopupMenu menu = newSeatMenu(shown, seat, player);
    final Surface row = new Surface(new BorderLayout(12, 0), color);
    row.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 4));
    row.add(
        OnlineUi.centeredVertically(new JLabel(CrossplayIcons.flag(seat.nation(), FLAG_SIZE))),
        BorderLayout.WEST);
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 2));
    texts.setOpaque(false);
    texts.add(OnlineUi.newTitle(CrossplayCards.displayName(seat.nation())));
    texts.add(newHolder(seat, player));
    row.add(texts, BorderLayout.CENTER);
    final JPanel end = newLine();
    final String status = CrossplayCards.seatStatus(shown, seat);
    if (!status.isEmpty()) {
      final boolean free = OPEN_SEAT.equals(seat.kind());
      final boolean ready = LOBBY.equals(shown.status()) && seat.ready() && !free;
      final JLabel pill = OnlineUi.newPill(status, free || ready ? Tone.FREE : Tone.QUIET);
      if (free) {
        pill.setIcon(OnlineUi.newIcon(Glyph.PLUS, 12));
      }
      end.add(OnlineUi.centeredVertically(pill));
    }
    if (menu.getComponentCount() > 0) {
      end.add(OnlineUi.centeredVertically(new JLabel(OnlineUi.newIcon(Glyph.CHEVRON, 20))));
      row.withAction(
          "Who plays " + CrossplayCards.displayName(seat.nation()),
          () -> {
            if (!busy) {
              menu.show(row, row.getWidth() - menu.getPreferredSize().width, row.getHeight());
            }
          });
      row.setComponentPopupMenu(menu);
    }
    row.add(end, BorderLayout.EAST);
    return row;
  }

  /** Who plays the seat: a person with a small picture, else who or what does. */
  private JComponent newHolder(final Seat seat, final String player) {
    final JLabel holder = OnlineUi.newQuietText(CrossplayCards.holder(seat, player));
    Optional.ofNullable(seat.username())
        .filter(name -> HUMAN_SEAT.equals(seat.kind()))
        .ifPresent(name -> holder.setIcon(icons.avatar(name, HOLDER_AVATAR_SIZE)));
    return holder;
  }

  /**
   * What the player can do with a seat: the creator of a game that has not started says who plays
   * each nation; everyone else takes an open seat or leaves their own.
   */
  @VisibleForTesting
  static Optional<SeatAction> seatAction(final Game game, final Seat seat, final String player) {
    if (!LOBBY.equals(game.status())) {
      return Optional.empty();
    }
    if (player.equals(game.creator())) {
      return Optional.of(SeatAction.ASSIGN);
    }
    if (OPEN_SEAT.equals(seat.kind())) {
      return Optional.of(SeatAction.TAKE);
    }
    return player.equals(seat.username()) ? Optional.of(SeatAction.LEAVE) : Optional.empty();
  }

  /** Takes the first free seat, as the lobby's Join does. */
  void takeFreeSeat(final Game shown) {
    shown.seats().stream()
        .filter(seat -> OPEN_SEAT.equals(seat.kind()))
        .findFirst()
        .ifPresent(seat -> takeSeat(shown, seat.nation()));
  }

  /** A password game asks for its password before the first seat. */
  private void takeSeat(final Game shown, final String nation) {
    if ("password".equals(shown.visibility()) && !unlocked.contains(shown.id())) {
      askPassword().ifPresent(password -> unlockAndJoin(shown, nation, password));
    } else {
      send(shown, () -> Optional.of(join(shown, nation)));
    }
  }

  private Optional<String> askPassword() {
    final JPasswordField password = new JPasswordField(20);
    final int answer =
        JOptionPane.showConfirmDialog(
            this,
            password,
            "Password of the game",
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);
    return answer == JOptionPane.OK_OPTION
        ? Optional.of(new String(password.getPassword())).filter(text -> !text.isEmpty())
        : Optional.empty();
  }

  @VisibleForTesting
  void unlockAndJoin(final Game shown, final String nation, final String password) {
    send(
        shown,
        () -> {
          session.run((api, token) -> api.unlock(token, shown.id(), new Password(password)));
          unlocked.add(shown.id());
          return Optional.of(join(shown, nation));
        });
  }

  /** Blocks. A link game takes the code along, which only a player who had a seat in it knows. */
  private Game join(final Game shown, final String nation) {
    try {
      return session.call(
          (api, token) -> api.join(token, shown.id(), new Join(nation, shown.inviteCode())));
    } catch (final RuntimeException e) {
      // the creator may have set a new password, which ends every unlock: ask for it again
      unlocked.remove(shown.id());
      throw e;
    }
  }

  /** Gives the seats a friend gave the player back, eg from the invitation's card. */
  void declineInvitation(final Game invited, final List<String> nations) {
    leave(invited, nations);
  }

  private void leave(final Game shown, final List<String> nations) {
    send(
        shown,
        () -> {
          nations.forEach(
              nation ->
                  session.run((api, token) -> api.leave(token, shown.id(), new Leave(nation))));
          // the server does not answer with the game, and a game without a seat cannot be asked for
          return Optional.of(withOpenSeats(shown, nations));
        });
  }

  private static Game withOpenSeats(final Game left, final List<String> nations) {
    return left.toBuilder()
        .seats(
            left.seats().stream()
                .map(
                    seat ->
                        nations.contains(seat.nation())
                            ? Seat.builder()
                                .nation(seat.nation())
                                .kind(OPEN_SEAT)
                                .team(seat.team())
                                .build()
                            : seat)
                .toList())
        .build();
  }

  /**
   * What the player can do with a nation, as the app's seat sheet offers it: take or leave it, for
   * the creator who plays it, and the profile of who plays it; empty when there is nothing to do.
   */
  @VisibleForTesting
  JPopupMenu newSeatMenu(final Game shown, final Seat seat, final String player) {
    final JPopupMenu menu = new JPopupMenu();
    seatAction(shown, seat, player)
        .ifPresent(
            action -> {
              switch (action) {
                case TAKE ->
                    menu.add("Take seat").addActionListener(e -> takeSeat(shown, seat.nation()));
                case LEAVE ->
                    menu.add("Leave seat")
                        .addActionListener(e -> leave(shown, List.of(seat.nation())));
                default -> {
                  for (final SeatChoice choice : SeatChoice.values()) {
                    menu.add(choice.toString()).addActionListener(e -> assign(shown, seat, choice));
                  }
                }
              }
            });
    Optional.ofNullable(seat.username())
        .filter(name -> HUMAN_SEAT.equals(seat.kind()))
        .ifPresent(
            name -> {
              if (menu.getComponentCount() > 0) {
                menu.addSeparator();
              }
              menu.add("Profile of " + name).addActionListener(e -> showProfile.accept(name));
            });
    return menu;
  }

  private void assign(final Game shown, final Seat seat, final SeatChoice choice) {
    final Optional<String> username =
        switch (choice) {
          case ME -> Optional.of(session.getUsername());
          case FRIEND -> askFriend();
          default -> Optional.empty();
        };
    if (choice == SeatChoice.FRIEND && username.isEmpty()) {
      return;
    }
    final SeatUpdate update = new SeatUpdate(choice.getKind(), username.orElse(null));
    // the same again would only take everyone's Ready away
    if (update.kind().equals(seat.kind()) && Objects.equals(update.username(), seat.username())) {
      return;
    }
    send(
        shown,
        () ->
            Optional.of(
                session.call(
                    (api, token) -> api.putSeat(token, shown.id(), seat.nation(), update))));
  }

  /** The server gives a seat to friends of the creator only, and to players already in the game. */
  private Optional<String> askFriend() {
    return Optional.ofNullable(
            JOptionPane.showInputDialog(
                this,
                "Username of the friend who plays this nation:",
                "Invite a friend",
                JOptionPane.QUESTION_MESSAGE))
        .map(String::strip)
        .filter(name -> !name.isEmpty());
  }

  /**
   * What the player can do with the game.
   *
   * @param offer An open offer to end the game with its answers; empty without one.
   * @param buttons The buttons; an empty row when there are none.
   */
  private record ActionParts(List<JComponent> offer, JComponent buttons) {}

  /**
   * The buttons, as the app's: Delete or Leave beside the wide Ready; in a running game the answer
   * to an open offer, and the rest behind ⋮.
   */
  private ActionParts newActionParts(final Game shown, final String player) {
    final Set<GameAction> possible = gameActions(shown, player);
    final List<JComponent> offerRows = new ArrayList<>();
    final EndOffer offer = shown.endOffer();
    if (RUNNING.equals(shown.status()) && offer != null) {
      offerRows.add(newNote(offerText(offer, player)));
      // the answer right under the offer, apart from Play
      final JPanel answers = new JPanel(new GridLayout(1, 0, 8, 0));
      answers.setOpaque(false);
      answers.setBorder(BorderFactory.createEmptyBorder(6, 0, 4, 0));
      possible.stream()
          .filter(OFFER_ANSWERS::contains)
          .forEach(action -> answers.add(newGameButton(shown, action)));
      if (answers.getComponentCount() > 0) {
        offerRows.add(answers);
      }
    }
    return new ActionParts(offerRows, newButtons(shown, player, possible));
  }

  private JComponent newButtons(
      final Game shown, final String player, final Set<GameAction> possible) {
    final JPanel row = new JPanel(new BorderLayout(8, 6));
    row.setOpaque(false);
    final Optional<JButton> board = newBoardButton(shown, player);
    if (possible.isEmpty() && board.isEmpty()) {
      return row;
    }
    row.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
    final JPanel left = newLine();
    final JPanel main = new JPanel(new GridLayout(1, 0, 8, 0));
    main.setOpaque(false);
    // the way onto the board first, as wide as the other main buttons
    board.ifPresent(main::add);
    final JPopupMenu more = new JPopupMenu();
    for (final GameAction action :
        possible.stream().filter(each -> !OFFER_ANSWERS.contains(each)).toList()) {
      switch (action) {
        case READY, NOT_READY -> main.add(newGameButton(shown, action));
        case DELETE -> left.add(newGameButton(shown, action));
        case OFFER_DRAW, OFFER_CANCEL, RESIGN ->
            more.add(label(shown, action)).addActionListener(e -> run(shown, action));
        default -> main.add(newGameButton(shown, action));
      }
    }
    if (LOBBY.equals(shown.status())
        && !player.equals(shown.creator())
        && CrossplayCards.hasSeat(shown, player)) {
      final JButton leave = new JButton("Leave game");
      leave.addActionListener(
          e ->
              leave(
                  shown,
                  shown.seats().stream()
                      .filter(seat -> player.equals(seat.username()))
                      .map(Seat::nation)
                      .toList()));
      requestButtons.add(leave);
      left.add(leave);
    }
    if (more.getComponentCount() > 0) {
      final JButton moreButton = OnlineUi.newIconButton(Glyph.MORE, "More");
      moreButton.addActionListener(e -> more.show(moreButton, 0, -more.getPreferredSize().height));
      requestButtons.add(moreButton);
      left.add(moreButton);
    }
    // in the band the main buttons stand above the smaller ones
    row.add(left, isWide() ? BorderLayout.SOUTH : BorderLayout.WEST);
    row.add(main, BorderLayout.CENTER);
    return row;
  }

  /**
   * The top of a wide page: the map's picture, beside it the game's name, how it stands, its
   * settings as chips and the invite code, and at the right what the player can do; an open offer
   * to end the game across the band below them, highlighted.
   */
  private JComponent newBand(final Game shown, final String player, final ActionParts parts) {
    final Surface band = new Surface(new BorderLayout(16, 10), OnlineUi.surface());
    band.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    final JComponent picture =
        OnlineUi.newMapPicture(previews, pictureUrl.apply(shown), BAND_PICTURE.height);
    picture.setPreferredSize(BAND_PICTURE);
    picture.setMinimumSize(BAND_PICTURE);
    picture.setMaximumSize(BAND_PICTURE);
    band.add(picture, BorderLayout.WEST);

    final JPanel texts = new JPanel();
    texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
    texts.setOpaque(false);
    final JLabel name = OnlineUi.newTitle(CrossplayCards.displayName(shown.gameName()));
    name.setFont(name.getFont().deriveFont(name.getFont().getSize2D() + 4));
    final List<JComponent> lines = new ArrayList<>();
    lines.add(name);
    final List<JComponent> chips = new ArrayList<>();
    final String status = CrossplayCards.statusLine(shown, player);
    if (!status.isEmpty()) {
      chips.add(
          OnlineUi.newPill(
              status, CrossplayCards.isMyTurn(shown, player) ? Tone.STRONG : Tone.QUIET));
    }
    final JLabel nations = OnlineUi.newPill(shown.seats().size() + " nations", Tone.QUIET);
    nations.setIcon(OnlineUi.newIcon(Glyph.FLAG, 14));
    chips.add(nations);
    Stream.of(CrossplayCards.summary(shown).split(" · "))
        .filter(chip -> !chip.isBlank())
        .forEach(chip -> chips.add(OnlineUi.newPill(chip, Tone.QUIET)));
    lines.add(newLine(chips.toArray(JComponent[]::new)));
    Optional.ofNullable(shown.title()).ifPresent(title -> lines.add(OnlineUi.newQuietText(title)));
    if (LOBBY.equals(shown.status()) && !shown.isMapReady()) {
      lines.add(OnlineUi.newQuietText("The server is still downloading the map."));
    }
    Optional.ofNullable(shown.error()).ifPresent(error -> lines.add(OnlineUi.newErrorText(error)));
    if (shown.inviteCode() != null) {
      lines.add(newInviteRow(shown.id() + ":" + shown.inviteCode()));
    }
    lines.forEach(
        line -> {
          line.setAlignmentX(LEFT_ALIGNMENT);
          texts.add(line);
          texts.add(Box.createVerticalStrut(6));
        });
    band.add(texts, BorderLayout.CENTER);
    band.add(OnlineUi.centeredVertically(parts.buttons()), BorderLayout.EAST);

    final JPanel below = new JPanel(new BorderLayout(0, 4));
    below.setOpaque(false);
    if (!parts.offer().isEmpty()) {
      final Surface offer = new Surface(new BorderLayout(0, 4), OnlineUi.primaryContainer());
      offer.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
      offer.add(parts.offer().get(0), BorderLayout.CENTER);
      parts.offer().stream().skip(1).forEach(answers -> offer.add(answers, BorderLayout.SOUTH));
      below.add(offer, BorderLayout.CENTER);
    }
    below.add(problem, BorderLayout.SOUTH);
    band.add(below, BorderLayout.SOUTH);
    return band;
  }

  /**
   * For a player with a seat: Play on a running game, Open the board on a finished one; none while
   * the players gather.
   */
  private Optional<JButton> newBoardButton(final Game shown, final String player) {
    if (LOBBY.equals(shown.status()) || !CrossplayCards.hasSeat(shown, player)) {
      return Optional.empty();
    }
    if (RUNNING.equals(shown.status())) {
      final JButton board = new JButton("Play");
      LookAndFeel.setPrimaryButtonStyle(board);
      board.setToolTipText("The game on TripleA's map: your turns here, the others' as they come");
      board.addActionListener(e -> play.accept(shown));
      return Optional.of(board);
    }
    final JButton board = new JButton("Open the board");
    LookAndFeel.setPrimaryButtonStyle(board);
    board.setToolTipText("How the game ended, on TripleA's map");
    board.addActionListener(e -> openBoard(shown));
    requestButtons.add(board);
    return Optional.of(board);
  }

  /** An open offer to end the game: who offers what, what it does and who said yes so far. */
  @VisibleForTesting
  static String offerText(final EndOffer offer, final String player) {
    final List<String> accepted = Optional.ofNullable(offer.accepted()).orElse(List.of());
    return CrossplayCards.endOffer(offer, player)
        + ". "
        + endOfferEffect(offer.draw())
        + " once every other player has accepted. "
        + (accepted.isEmpty()
            ? "Nobody has accepted yet."
            : "Accepted so far: "
                + accepted.stream()
                    .map(name -> name.equals(player) ? "you" : name)
                    .collect(Collectors.joining(", "))
                + ".");
  }

  private static String endOfferEffect(final boolean draw) {
    return draw
        ? "The game ends without a winner and counts as a draw"
        : "The game ends without a result";
  }

  /**
   * What the player can do with the game: Ready with a seat and deleting as the creator while the
   * players gather; in a running game, for who still plays it, giving up and ending it by
   * agreement, of which a game has one open offer at a time.
   */
  @VisibleForTesting
  static Set<GameAction> gameActions(final Game game, final String player) {
    final Set<GameAction> possible = EnumSet.noneOf(GameAction.class);
    final List<Seat> mine =
        game.seats().stream().filter(seat -> player.equals(seat.username())).toList();
    if (LOBBY.equals(game.status())) {
      if (!mine.isEmpty()) {
        possible.add(mine.stream().allMatch(Seat::ready) ? GameAction.NOT_READY : GameAction.READY);
      }
      if (player.equals(game.creator())) {
        possible.add(GameAction.DELETE);
      }
    } else if (RUNNING.equals(game.status()) && mine.stream().anyMatch(seat -> !seat.resigned())) {
      final EndOffer offer = game.endOffer();
      if (offer == null) {
        possible.add(GameAction.OFFER_DRAW);
        possible.add(GameAction.OFFER_CANCEL);
      } else if (offer.by().equals(player)) {
        possible.add(GameAction.TAKE_BACK_OFFER);
      } else {
        if (offer.accepted() == null || !offer.accepted().contains(player)) {
          possible.add(GameAction.ACCEPT_OFFER);
        }
        possible.add(GameAction.DECLINE_OFFER);
      }
      possible.add(GameAction.RESIGN);
    }
    return possible;
  }

  private String label(final Game shown, final GameAction action) {
    return switch (action) {
      // the creator's Ready is the start, which the server refuses until the others are ready
      case READY -> session.getUsername().equals(shown.creator()) ? "Start game" : "Ready";
      case NOT_READY -> "Not ready";
      case DELETE -> "Delete";
      case OFFER_DRAW -> "Offer a draw";
      case OFFER_CANCEL -> "Ask to cancel the game";
      case TAKE_BACK_OFFER -> "Take back your offer";
      case ACCEPT_OFFER -> "Accept";
      case DECLINE_OFFER -> "Decline";
      default -> "Give up";
    };
  }

  private JButton newGameButton(final Game shown, final GameAction action) {
    final JButton button = new JButton(label(shown, action));
    if (action == GameAction.READY || action == GameAction.ACCEPT_OFFER) {
      LookAndFeel.setPrimaryButtonStyle(button);
    }
    if (action == GameAction.NOT_READY) {
      button.setIcon(OnlineUi.newIcon(Glyph.CHECK, 16));
      button.setToolTipText("You are ready; click to take it back");
    }
    button.addActionListener(e -> run(shown, action));
    if (action == GameAction.READY && othersWaiting(shown, session.getUsername())) {
      // the creator's Ready starts the game: only once everyone else is there and ready
      button.setText("Waiting for players");
      button.setEnabled(false);
      return button;
    }
    requestButtons.add(button);
    return button;
  }

  /** Whether the creator's game still waits for a player: a free seat, or someone not ready. */
  @VisibleForTesting
  static boolean othersWaiting(final Game game, final String player) {
    return player.equals(game.creator())
        && game.seats().stream()
            .anyMatch(
                seat ->
                    OPEN_SEAT.equals(seat.kind())
                        || (HUMAN_SEAT.equals(seat.kind())
                            && !player.equals(seat.username())
                            && !seat.ready()));
  }

  private void run(final Game shown, final GameAction action) {
    switch (action) {
      case READY -> setReady(shown, true);
      case NOT_READY -> setReady(shown, false);
      case DELETE -> delete(shown);
      case OFFER_DRAW -> offerEnd(shown, true);
      case OFFER_CANCEL -> offerEnd(shown, false);
      case ACCEPT_OFFER -> answerOffer(shown, true);
      case TAKE_BACK_OFFER, DECLINE_OFFER -> answerOffer(shown, false);
      default -> resign(shown);
    }
  }

  private void setReady(final Game shown, final boolean ready) {
    send(
        shown,
        () ->
            Optional.of(
                session.call((api, token) -> api.ready(token, shown.id(), new Ready(ready)))));
  }

  private void delete(final Game shown) {
    if (confirmed(
        "Delete the game?",
        "The game is gone for every player who joined it. This cannot be undone.",
        "Delete game")) {
      send(
          shown,
          () -> {
            session.run((api, token) -> api.deleteGame(token, shown.id()));
            return Optional.empty();
          });
    }
  }

  /** Asks before something that cannot be taken back; the text is never read as HTML. */
  private boolean confirmed(final String title, final String text, final String yes) {
    final Object[] answers = {yes, "Back"};
    return JOptionPane.showOptionDialog(
            this,
            newNote(text),
            title,
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.WARNING_MESSAGE,
            null,
            answers,
            answers[1])
        == 0;
  }

  private void offerEnd(final Game shown, final boolean draw) {
    final String player = session.getUsername();
    // the server ends a game at once whose other players all left
    final boolean alone =
        shown.seats().stream()
            .noneMatch(
                seat ->
                    seat.username() != null && !seat.username().equals(player) && !seat.resigned());
    final String title =
        !draw ? "Cancel the game?" : alone ? "End the game as a draw?" : "Offer a draw?";
    final String text =
        endOfferEffect(draw)
            + (alone
                ? " now: no other player is left in it. This cannot be undone."
                : " once every other player has accepted. They have three days to answer; the"
                    + " game goes on meanwhile.");
    if (confirmed(title, text, alone ? "End game" : draw ? "Offer draw" : "Ask to cancel")) {
      send(
          shown,
          () ->
              Optional.of(
                  session.call((api, token) -> api.offerEnd(token, shown.id(), new Draw(draw)))));
    }
  }

  /** Yes or no to another player's offer; a no to the player's own offer takes it back. */
  private void answerOffer(final Game shown, final boolean accept) {
    send(
        shown,
        () ->
            Optional.of(
                session.call(
                    (api, token) -> api.answerEndOffer(token, shown.id(), new Accept(accept)))));
  }

  private void resign(final Game shown) {
    if (confirmed(
        "Give up?",
        resignConsequence(shown, session.getUsername()) + " This cannot be undone.",
        "Give up")) {
      send(shown, () -> Optional.of(session.call((api, token) -> api.resign(token, shown.id()))));
    }
  }

  /** What giving up does, as the app says it: a teammate who still plays keeps the team in it. */
  @VisibleForTesting
  static String resignConsequence(final Game game, final String player) {
    final Set<String> myTeams =
        game.seats().stream()
            .filter(seat -> player.equals(seat.username()))
            .map(Seat::team)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    final boolean teammateLeft =
        game.seats().stream()
            .anyMatch(
                seat ->
                    seat.username() != null
                        && !seat.username().equals(player)
                        && !seat.resigned()
                        && seat.team() != null
                        && myTeams.contains(seat.team()));
    if (teammateLeft) {
      return "The AI plays your nations; your teammates play on.";
    }
    return game.vsAi()
        ? "The game ends. It counts as left in your stats against the AI."
        : "Your team loses: the other side wins. It counts as resigned.";
  }

  /**
   * Sends a request in the background, one at a time. Its answer is the game as it is now, or none
   * for a game that is gone; an error shows in the panel in the server's words.
   */
  private void send(final Game about, final Supplier<Optional<Game>> request) {
    if (busy) {
      return;
    }
    setBusy(true);
    showProblem("");
    CompletableFuture.supplyAsync(request)
        .whenComplete(
            (answer, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      setBusy(false);
                      if (error != null) {
                        showProblem(CrossplaySession.describe(error));
                        return;
                      }
                      // not over another game the player opened meanwhile
                      if (game != null && game.id().equals(about.id())) {
                        answer.ifPresentOrElse(this::show, closed);
                      }
                      changed.run();
                    }));
  }

  private void setBusy(final boolean sending) {
    busy = sending;
    requestButtons.forEach(button -> button.setEnabled(!sending));
  }

  private void showProblem(final String text) {
    problem.setText(text);
    problem.setVisible(!text.isEmpty());
    revalidate();
  }

  /** The map as the page's banner: its preview with the game's name and number of nations. */
  private final class MapHero extends JPanel {
    @Serial private static final long serialVersionUID = -1179216401634410528L;
    private static final int ARC = 12;
    private final String url;

    MapHero(final Game shown) {
      super(new BorderLayout(8, 0));
      url = pictureUrl.apply(shown);
      setOpaque(false);
      setPreferredSize(new Dimension(0, HERO_HEIGHT));
      setBorder(BorderFactory.createEmptyBorder(0, 12, 10, 12));
      final JLabel name = OnlineUi.newTitle(CrossplayCards.displayName(shown.gameName()));
      name.setForeground(Color.WHITE);
      final JLabel nations = OnlineUi.newPill(String.valueOf(shown.seats().size()), Tone.QUIET);
      nations.setIcon(OnlineUi.newIcon(Glyph.FLAG, 14));
      nations.setToolTipText(shown.seats().size() + " nations");
      final JPanel line = new JPanel(new BorderLayout(8, 0));
      line.setOpaque(false);
      line.add(name, BorderLayout.CENTER);
      line.add(nations, BorderLayout.EAST);
      add(line, BorderLayout.SOUTH);
    }

    @Override
    protected void paintComponent(final Graphics g) {
      final Graphics2D graphics = (Graphics2D) g.create();
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      final Rectangle box = new Rectangle(0, 0, getWidth(), getHeight());
      if (url.isEmpty()) {
        // the map is not installed here: the colors of the page instead of an empty box
        graphics.setPaint(
            new GradientPaint(
                0, 0, OnlineUi.primaryContainer(), box.width, box.height, OnlineUi.surface()));
        graphics.fill(new RoundRectangle2D.Float(0, 0, box.width, box.height, ARC, ARC));
      } else {
        MapPreviewBox.paintPreview(graphics, previews, url, box, this::repaint);
      }
      // a shade under the name: readable on any map
      graphics.clip(new RoundRectangle2D.Float(0, 0, box.width, box.height, ARC, ARC));
      graphics.setPaint(
          new GradientPaint(
              0, box.height * 0.4f, new Color(0, 0, 0, 0), 0, box.height, new Color(0, 0, 0, 180)));
      graphics.fill(box);
      graphics.dispose();
    }
  }
}
