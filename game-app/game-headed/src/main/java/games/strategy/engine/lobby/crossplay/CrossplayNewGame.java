package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Join;
import games.strategy.engine.lobby.crossplay.CrossplayClient.MapGame;
import games.strategy.engine.lobby.crossplay.CrossplayClient.NewGame;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Pace;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog.ModalityType;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.Serial;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.triplea.swing.SwingComponents;

/**
 * The dialogs of the cross-platform page that lead into a game: "New game", which creates a game on
 * the TripleA Mobile server as the app's New online game screen does, and "Join by code" for a game
 * that is only reached with its invite code. The content of each is a panel of its own, so that it
 * can be used without a window.
 */
final class CrossplayNewGame {
  private static final String HTML_DISABLE = "html.disable";
  private static final String PLACEHOLDER = "JTextField.placeholderText";
  private static final String OPEN_SEAT = "OPEN";
  private static final String HUMAN_SEAT = "HUMAN";
  private static final String PASSWORD = "password";
  private static final String LINK = "link";

  private CrossplayNewGame() {}

  /** Who plays a nation, as the app's seat sheet offers it; shown by its name in the app. */
  @RequiredArgsConstructor
  enum SeatChoice {
    ME("Me", HUMAN_SEAT),
    FRIEND("Invite a friend", HUMAN_SEAT),
    FREE("Leave free", OPEN_SEAT),
    EASY_AI("Easy AI", "EASY_AI"),
    FAST_AI("Fast AI", "FAST_AI"),
    HARD_AI("Hard AI", "HARD_AI"),
    DOES_NOTHING("Does nothing", "DOES_NOTHING");

    private final String label;

    /** The seat's kind for the server. */
    @Getter(AccessLevel.PACKAGE)
    private final String kind;

    @Override
    public String toString() {
      return label;
    }
  }

  /** A value of the server with the app's name for it, which a list of choices shows. */
  private record Choice(String value, String label) {
    @Override
    public String toString() {
      return label;
    }
  }

  /** Opens the dialog to create a game; created runs on the event thread with the new game. */
  static void showNewGame(
      final Component parent, final CrossplaySession session, final Consumer<Game> created) {
    showDialog(parent, "New online game", close -> new NewGameForm(session, created, close));
  }

  /**
   * Asks for an invite code, shows the game behind it and lets the player take a seat; joined runs
   * on the event thread with the game.
   */
  static void showJoinByCode(
      final Component parent, final CrossplaySession session, final Consumer<Game> joined) {
    showDialog(parent, "Join by code", close -> new JoinByCodeForm(session, joined, close));
  }

  private static void showDialog(
      final Component parent, final String title, final Function<Runnable, JComponent> content) {
    final Window owner =
        parent instanceof Window window ? window : SwingUtilities.getWindowAncestor(parent);
    final JDialog dialog = new JDialog(owner, title, ModalityType.DOCUMENT_MODAL);
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    dialog.add(content.apply(dialog::dispose));
    dialog
        .getRootPane()
        .registerKeyboardAction(
            e -> dialog.dispose(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW);
    dialog.pack();
    dialog.setLocationRelativeTo(parent);
    dialog.setVisible(true);
  }

  /**
   * The content of "New game": the games of the server's maps with a search on the left, on the
   * right the name of the game, who can join, the pace and who plays each nation. The first nation
   * is the player's, the others are free seats, as in the app. The game's rules are the map's: the
   * app reads the rules a creator can change from the map on the device, which the server does not
   * tell.
   */
  static final class NewGameForm extends JPanel {
    @Serial private static final long serialVersionUID = -2924151903406127485L;

    private static final List<Choice> VISIBILITIES =
        List.of(
            new Choice(LINK, "Invite code"),
            new Choice("friends", "Friends"),
            new Choice("public", "Public"),
            new Choice(PASSWORD, "Password"));
    private static final int PUBLIC = 2;
    private static final List<Choice> PACES =
        List.of(
            new Choice("", "No preference"),
            new Choice("live", "Live"),
            new Choice("hours", "A few hours"),
            new Choice("daily", "One turn a day"));

    private final transient CrossplaySession session;
    private final transient Consumer<Game> created;
    private final transient Runnable close;
    private final JTextField search = new JTextField();
    private final DefaultListModel<MapGame> gamesModel = new DefaultListModel<>();
    private final JList<MapGame> games = new JList<>(gamesModel);
    private final JTextField title = new JTextField();
    private final JComboBox<Choice> visibility =
        new JComboBox<>(VISIBILITIES.toArray(Choice[]::new));
    private final JTextField password = new JTextField();
    private final JComboBox<Choice> pace = new JComboBox<>(PACES.toArray(Choice[]::new));
    private final JCheckBox rated = new JCheckBox("Rated");
    private final JCheckBox spectators = new JCheckBox("Spectators", true);
    private final JLabel chosenName = new JLabel(" ");
    private final JPanel seats = new JPanel(new GridLayout(0, 3, 8, 6));
    private final JLabel message = new JLabel("Loading the games of the server...");
    private final JButton create = new JButton("Create game");
    private final transient List<SeatRow> seatRows = new ArrayList<>();
    private transient List<MapGame> maps = List.of();
    private transient @Nullable MapGame chosen;

    /** A nation of the chosen game with the fields that say who plays it. */
    private record SeatRow(String nation, JComboBox<SeatChoice> who, JTextField friend) {}

    /**
     * @param created Runs on the event thread with the game the server created.
     * @param close Closes the window the form is in.
     */
    NewGameForm(
        final CrossplaySession session, final Consumer<Game> created, final Runnable close) {
      super(new BorderLayout(16, 12));
      this.session = session;
      this.created = created;
      this.close = close;
      setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
      // names of maps and nations and the server's refusals are never read as HTML
      chosenName.putClientProperty(HTML_DISABLE, Boolean.TRUE);
      message.putClientProperty(HTML_DISABLE, Boolean.TRUE);
      message.setForeground(LookAndFeel.getSecondaryTextColor());
      add(newGameChooser(), BorderLayout.WEST);
      add(newSettings(), BorderLayout.CENTER);
      add(newFooter(), BorderLayout.SOUTH);
      loadMaps();
    }

    private JComponent newGameChooser() {
      search.putClientProperty(PLACEHOLDER, "Search maps and games");
      search.setName("search");
      onChange(search, this::showGames);
      final DefaultListCellRenderer cell = new DefaultListCellRenderer();
      cell.putClientProperty(HTML_DISABLE, Boolean.TRUE);
      games.setCellRenderer(
          (list, value, index, selected, focused) ->
              cell.getListCellRendererComponent(list, label(value), index, selected, focused));
      games.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
      games.setName("games");
      games.addListSelectionListener(e -> chooseSelected());

      final JPanel top = new JPanel(new GridLayout(0, 1, 0, 6));
      top.add(LookAndFeel.newSectionLabel("Game"));
      top.add(search);
      final JPanel chooser = new JPanel(new BorderLayout(0, 6));
      chooser.setPreferredSize(new Dimension(300, 420));
      chooser.add(top, BorderLayout.NORTH);
      chooser.add(SwingComponents.newJScrollPane(games), BorderLayout.CENTER);
      return chooser;
    }

    /** A game by its name, with the name of its map where that says more. */
    private static String label(final MapGame map) {
      return map.mapName().equalsIgnoreCase(map.gameName())
          ? map.gameName()
          : map.gameName() + "  ·  " + map.mapName();
    }

    /** The games whose name or whose map's name has the search text in it. */
    private void showGames() {
      final String query = search.getText().strip().toLowerCase(Locale.ROOT);
      gamesModel.clear();
      maps.stream()
          .filter(
              map ->
                  map.mapName().toLowerCase(Locale.ROOT).contains(query)
                      || map.gameName().toLowerCase(Locale.ROOT).contains(query))
          .forEach(gamesModel::addElement);
      games.setSelectedValue(chosen, true);
      if (chosen == null && !gamesModel.isEmpty()) {
        // the first game from the start, so the form shows nations to seat
        games.setSelectedIndex(0);
      }
    }

    /** The game stays chosen, with its seats as the player set them, while a search hides it. */
    private void chooseSelected() {
      final MapGame selected = games.getSelectedValue();
      if (selected == null || selected.equals(chosen)) {
        return;
      }
      chosen = selected;
      chosenName.setText(label(selected));
      showSeats(selected);
    }

    /** As the app starts a new game: the first nation is the player's, the others are free. */
    private void showSeats(final MapGame map) {
      seatRows.clear();
      seats.removeAll();
      for (final String nation : map.nations()) {
        final JLabel name = new JLabel();
        name.putClientProperty(HTML_DISABLE, Boolean.TRUE);
        name.setText(nation);
        final JComboBox<SeatChoice> who = new JComboBox<>(SeatChoice.values());
        who.setSelectedItem(seatRows.isEmpty() ? SeatChoice.ME : SeatChoice.FREE);
        who.setName("seat:" + nation);
        final JTextField friend = new JTextField();
        friend.putClientProperty(PLACEHOLDER, "Friend's username");
        friend.setName("friend:" + nation);
        friend.setEnabled(false);
        who.addActionListener(e -> friend.setEnabled(who.getSelectedItem() == SeatChoice.FRIEND));
        seats.add(name);
        seats.add(who);
        seats.add(friend);
        seatRows.add(new SeatRow(nation, who, friend));
      }
      seats.revalidate();
      seats.repaint();
    }

    private JComponent newSettings() {
      title.putClientProperty(PLACEHOLDER, "e.g. Beginners welcome");
      title.setToolTipText("Shown in the lobby, 3 to 40 characters");
      title.setName("title");
      visibility.setSelectedIndex(PUBLIC);
      visibility.setName("visibility");
      visibility.addActionListener(e -> visibilityChanged());
      password.putClientProperty(PLACEHOLDER, "4 to 64 characters");
      password.setName(PASSWORD);
      pace.setName("pace");
      rated.setName("rated");
      spectators.setName("spectators");
      spectators.setToolTipText("Others can watch, a few saves behind. Not in invite-code games.");
      visibilityChanged();

      final JPanel options = new JPanel(new GridLayout(0, 2, 8, 6));
      options.add(new JLabel("Name"));
      options.add(title);
      options.add(new JLabel("Who can join"));
      options.add(visibility);
      options.add(new JLabel("Password"));
      options.add(password);
      options.add(new JLabel("Pace"));
      options.add(pace);
      options.add(rated);
      options.add(spectators);

      final JPanel heading = new JPanel(new GridLayout(0, 1, 0, 4));
      heading.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
      heading.add(LookAndFeel.newSectionLabel("Nations"));
      heading.add(chosenName);
      // at the top of its scroll pane: a game of few nations does not spread over its height
      final JPanel seatsAtTop = new JPanel(new BorderLayout());
      seatsAtTop.add(seats, BorderLayout.NORTH);
      final JPanel nations = new JPanel(new BorderLayout(0, 6));
      nations.add(heading, BorderLayout.NORTH);
      nations.add(SwingComponents.newJScrollPane(seatsAtTop), BorderLayout.CENTER);

      final JPanel settings = new JPanel(new BorderLayout());
      settings.setPreferredSize(new Dimension(460, 420));
      settings.add(options, BorderLayout.NORTH);
      settings.add(nations, BorderLayout.CENTER);
      return settings;
    }

    /** Only a password game has a password; a game with an invite code is seen by its players. */
    private void visibilityChanged() {
      final String value = visibility.getItemAt(visibility.getSelectedIndex()).value();
      password.setEnabled(PASSWORD.equals(value));
      spectators.setEnabled(!LINK.equals(value));
    }

    private JComponent newFooter() {
      final JButton cancel = new JButton("Cancel");
      cancel.addActionListener(e -> close.run());
      LookAndFeel.setPrimaryButtonStyle(create);
      create.addActionListener(e -> create());
      final Box buttons = Box.createHorizontalBox();
      buttons.add(cancel);
      buttons.add(Box.createHorizontalStrut(8));
      buttons.add(create);
      final JPanel footer = new JPanel(new BorderLayout(12, 0));
      footer.add(message, BorderLayout.CENTER);
      footer.add(buttons, BorderLayout.EAST);
      return footer;
    }

    private void loadMaps() {
      CompletableFuture.supplyAsync(() -> session.call(CrossplayClient::maps))
          .whenComplete(
              (loaded, error) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        if (error != null) {
                          message.setText(CrossplaySession.describe(error));
                          return;
                        }
                        maps =
                            loaded.stream()
                                .sorted(
                                    Comparator.comparing(
                                            MapGame::mapName, String.CASE_INSENSITIVE_ORDER)
                                        .thenComparing(
                                            MapGame::gameName, String.CASE_INSENSITIVE_ORDER))
                                .toList();
                        message.setText(" ");
                        showGames();
                      }));
    }

    private void create() {
      final MapGame map = chosen;
      if (map == null) {
        message.setText("Choose a game first.");
        return;
      }
      final NewGame game = newGame(map);
      final Optional<String> missing = whatIsMissing(game);
      if (missing.isPresent()) {
        message.setText(missing.get());
        return;
      }
      create.setEnabled(false);
      message.setText("Creating the game...");
      CompletableFuture.supplyAsync(() -> session.call((api, token) -> api.createGame(token, game)))
          .whenComplete(
              (made, error) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        create.setEnabled(true);
                        if (error != null) {
                          message.setText(CrossplaySession.describe(error));
                          return;
                        }
                        close.run();
                        created.accept(made);
                      }));
    }

    /** The game as the form says it; what the form does not ask is as the app creates a game. */
    private NewGame newGame(final MapGame map) {
      final String who = visibility.getItemAt(visibility.getSelectedIndex()).value();
      final String speed = pace.getItemAt(pace.getSelectedIndex()).value();
      return NewGame.builder()
          .mapName(map.mapName())
          .gameName(map.gameName())
          .seats(seatRows.stream().map(this::seat).toList())
          .visibility(who)
          .timeControl(speed.isEmpty() ? null : new Pace(speed))
          .allowSpectators(spectators.isSelected())
          .rated(rated.isSelected())
          .abandonAfterDays(30)
          .options(Map.of())
          .autoCasualties(true)
          .editAutoAccept(false)
          .password(PASSWORD.equals(who) ? password.getText() : null)
          .title(title.getText().isBlank() ? null : title.getText().strip())
          .build();
    }

    private Seat seat(final SeatRow row) {
      final SeatChoice choice = row.who().getItemAt(row.who().getSelectedIndex());
      final @Nullable String username =
          switch (choice) {
            case ME -> session.getUsername();
            case FRIEND -> row.friend().getText().strip();
            default -> null;
          };
      return Seat.builder().nation(row.nation()).kind(choice.getKind()).username(username).build();
    }

    /** What the server would refuse, in its words, before it is asked. */
    private Optional<String> whatIsMissing(final NewGame game) {
      final String name = Optional.ofNullable(game.title()).orElse("");
      final int nameLength = name.codePointCount(0, name.length());
      if (!name.isEmpty() && (nameLength < 3 || nameLength > 40)) {
        return Optional.of("A game name needs 3 to 40 characters.");
      }
      final String secret = Optional.ofNullable(game.password()).orElse("");
      if (PASSWORD.equals(game.visibility()) && (secret.length() < 4 || secret.length() > 64)) {
        return Optional.of("The password needs 4 to 64 characters.");
      }
      final List<String> players =
          game.seats().stream()
              .filter(seat -> HUMAN_SEAT.equals(seat.kind()))
              .map(seat -> Optional.ofNullable(seat.username()).orElse(""))
              .toList();
      if (players.stream().anyMatch(String::isBlank)) {
        return Optional.of("Enter the username of the friend you invite.");
      }
      return players.contains(session.getUsername())
          ? Optional.empty()
          : Optional.of("You must play at least one nation.");
    }
  }

  /**
   * The content of "Join by code": the invite as the app's copy button shares it, "game:code", or
   * the code alone; then the game behind it with its open seats to pick one.
   */
  static final class JoinByCodeForm extends JPanel {
    @Serial private static final long serialVersionUID = 6140735229160417311L;

    private final transient CrossplaySession session;
    private final transient Consumer<Game> joined;
    private final transient Runnable close;
    private final JTextField invite = new JTextField(24);
    private final JLabel found = new JLabel(" ");
    private final JPanel seats = new JPanel(new GridLayout(0, 1));
    private final JLabel message = new JLabel(" ");
    private final JButton find = new JButton("Find game");
    private final JButton join = new JButton("Join");
    private transient ButtonGroup nations = new ButtonGroup();
    private transient @Nullable Game game;

    /**
     * @param joined Runs on the event thread with the game the player took a seat in.
     * @param close Closes the window the form is in.
     */
    JoinByCodeForm(
        final CrossplaySession session, final Consumer<Game> joined, final Runnable close) {
      super(new BorderLayout(0, 10));
      this.session = session;
      this.joined = joined;
      this.close = close;
      setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
      // the name of a game and the server's refusals are never read as HTML
      found.putClientProperty(HTML_DISABLE, Boolean.TRUE);
      message.putClientProperty(HTML_DISABLE, Boolean.TRUE);
      message.setForeground(LookAndFeel.getSecondaryTextColor());
      invite.putClientProperty(PLACEHOLDER, "Invite code");
      invite.setName("invite");
      invite.addActionListener(e -> find());
      // another code is another game
      onChange(invite, this::forgetGame);

      final JPanel top = new JPanel(new GridLayout(0, 1, 0, 6));
      top.add(LookAndFeel.newSectionLabel("Invite code"));
      top.add(invite);
      top.add(found);
      final JPanel middle = new JPanel(new BorderLayout());
      middle.add(seats, BorderLayout.NORTH);
      add(top, BorderLayout.NORTH);
      add(SwingComponents.newJScrollPane(middle), BorderLayout.CENTER);
      add(newFooter(), BorderLayout.SOUTH);
      setPreferredSize(new Dimension(420, 320));
    }

    private JComponent newFooter() {
      final JButton cancel = new JButton("Cancel");
      cancel.addActionListener(e -> close.run());
      find.addActionListener(e -> find());
      LookAndFeel.setPrimaryButtonStyle(join);
      join.setEnabled(false);
      join.addActionListener(e -> join());
      final Box buttons = Box.createHorizontalBox();
      buttons.add(cancel);
      buttons.add(Box.createHorizontalStrut(8));
      buttons.add(find);
      buttons.add(Box.createHorizontalStrut(8));
      buttons.add(join);
      final JPanel footer = new JPanel(new BorderLayout(12, 0));
      footer.add(message, BorderLayout.CENTER);
      footer.add(buttons, BorderLayout.EAST);
      return footer;
    }

    private void forgetGame() {
      game = null;
      nations = new ButtonGroup();
      found.setText(" ");
      message.setText(" ");
      seats.removeAll();
      seats.revalidate();
      seats.repaint();
      join.setEnabled(false);
    }

    /** The code of an invite: what follows the game in "game:code", also typed "game: code". */
    private String code() {
      final String text = invite.getText();
      return text.substring(text.lastIndexOf(':') + 1).strip();
    }

    private void find() {
      final String code = code();
      if (code.isEmpty()) {
        message.setText("Enter the invite code.");
        return;
      }
      // the field is locked while this runs, so the answer belongs to the code still shown
      setBusy(true);
      message.setText("Looking for the game...");
      CompletableFuture.supplyAsync(() -> session.call((api, token) -> api.gameByCode(token, code)))
          .whenComplete(
              (answer, error) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        setBusy(false);
                        if (error == null) {
                          showGame(answer);
                        } else {
                          message.setText(CrossplaySession.describe(error));
                        }
                      }));
    }

    private void setBusy(final boolean busy) {
      invite.setEnabled(!busy);
      find.setEnabled(!busy);
      join.setEnabled(!busy && nations.getSelection() != null);
    }

    private void showGame(final Game answer) {
      game = answer;
      final String creator = Optional.ofNullable(answer.creator()).orElse("");
      found.setText(CrossplayCards.title(answer) + (creator.isBlank() ? "" : " by " + creator));
      final List<String> open =
          answer.seats().stream()
              .filter(seat -> OPEN_SEAT.equals(seat.kind()) && seat.username() == null)
              .map(Seat::nation)
              .toList();
      message.setText(open.isEmpty() ? "No open seat left in this game." : " ");
      nations = new ButtonGroup();
      seats.removeAll();
      for (final String nation : open) {
        final JRadioButton seat = new JRadioButton();
        seat.putClientProperty(HTML_DISABLE, Boolean.TRUE);
        seat.setText(nation);
        seat.setActionCommand(nation);
        seat.addActionListener(e -> join.setEnabled(true));
        nations.add(seat);
        seats.add(seat);
      }
      // one open seat: nothing to choose
      if (nations.getButtonCount() == 1) {
        nations.getElements().nextElement().setSelected(true);
      }
      seats.revalidate();
      seats.repaint();
      join.setEnabled(nations.getSelection() != null);
    }

    private void join() {
      final Game chosen = game;
      if (chosen == null || nations.getSelection() == null) {
        return;
      }
      final Join seat = new Join(nations.getSelection().getActionCommand(), code());
      setBusy(true);
      message.setText("Joining...");
      CompletableFuture.supplyAsync(
              () -> session.call((api, token) -> api.join(token, chosen.id(), seat)))
          .whenComplete(
              (answer, error) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        setBusy(false);
                        if (error != null) {
                          message.setText(CrossplaySession.describe(error));
                          return;
                        }
                        close.run();
                        joined.accept(answer);
                      }));
    }
  }

  private static void onChange(final JTextField field, final Runnable changed) {
    field
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(final DocumentEvent e) {
                changed.run();
              }

              @Override
              public void removeUpdate(final DocumentEvent e) {
                changed.run();
              }

              @Override
              public void changedUpdate(final DocumentEvent e) {
                changed.run();
              }
            });
  }
}
