package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonObject;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ChatMessage;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ChatRead;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Report;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Username;
import games.strategy.engine.lobby.crossplay.CrossplaySocket.Listener;
import games.strategy.engine.lobby.ui.ChatTabs;
import games.strategy.engine.lobby.ui.ChatTabs.Tab;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import games.strategy.engine.lobby.ui.OnlineUi.Tone;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.Serial;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.BoundedRangeModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import lombok.extern.slf4j.Slf4j;

/**
 * The chat of one channel of the TripleA Mobile server, as the mobile app shows it: the lobby's, a
 * game's or the private one with a friend. The latest messages are read with a request, new ones
 * come over the socket. Every message is a bubble: those of the others on the left, with picture
 * and name on the first of a run by the same writer, the player's own on the right; a line names
 * the day between messages of different days. A click on a picture opens the writer's profile, a
 * right click on a message of another player also offers a report and to block the writer.
 *
 * <p>On the cross-platform screen the chat is a tab of the screen's chat column, which names the
 * number of new ones ({@link #newTab}); under the board it is folded to a bar with its newest
 * message and that number, which a click unfolds ({@link #newFolded}).
 *
 * <p>A name or a text is never read as HTML.
 */
@Slf4j
final class CrossplayChat extends JPanel {
  @Serial private static final long serialVersionUID = 2904417836520117463L;

  /** The server's name for the writer of a deleted account: nobody to look at, report or block. */
  private static final String DELETED_USER = "deleted user";

  /** How the channel of a private chat starts; only those have unread messages to count. */
  private static final String PRIVATE_CHANNEL = "dm:";

  private static final String NO_MESSAGES = "No messages yet – say hi";
  private static final String MESSAGES_PAGE = "messages";
  private static final String HINT_PAGE = "hint";
  private static final int MAX_CHARACTERS = 500;

  /** As in the app: the oldest messages go when there are more. */
  private static final int MAX_MESSAGES = 200;

  /** How high the messages are under the bar of a folded chat, until the player drags it. */
  private static final int UNFOLDED_HEIGHT = 250;

  /** The strip at the top of the unfolded messages that drags their height, as a divider does. */
  private static final int RESIZE_GRIP = 6;

  private static final int MIN_UNFOLDED_HEIGHT = 120;

  private static final int BOTTOM_SLACK = 8;
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy");
  private static final DateTimeFormatter DATE_AND_TIME =
      DateTimeFormatter.ofPattern("d MMM yyyy HH:mm");

  private final transient CrossplaySession session;
  private final transient CrossplaySocket socket;
  private final transient CrossplayPlayerIcons icons;
  private final transient Consumer<String> showProfile;
  private final DefaultListModel<Row> rows = new DefaultListModel<>();
  private final JList<Row> list = new JList<>(rows);
  private final CardLayout pages = new CardLayout();
  private final JPanel transcript = new JPanel(pages);
  private final JLabel hintLabel = OnlineUi.newQuietText("");
  private final JLabel note = OnlineUi.newQuietText("");
  private final JTextField input = new JTextField();
  private final JButton sendButton = OnlineUi.newIconButton(Glyph.SEND, "Send", this::send);
  private final JPanel body = new JPanel(new BorderLayout(0, 6));
  private final JLabel newest = OnlineUi.newText("Chat");
  private final JLabel unread = OnlineUi.newPill("", Tone.STRONG);
  private final JLabel fold = new JLabel();
  private final Timer muteEnd = new Timer(0, e -> showInput());

  /** The tab of a chat of the screen's chat column; none for a folded one. */
  private final transient @Nullable Tab dock;

  private final transient Listener listener = this::received;

  /** The messages of the open channel by id: oldest first and none twice. */
  private final transient NavigableMap<Long, ChatMessage> messages = new TreeMap<>();

  /** The open channel; empty while there is none. */
  private String channel = "";

  private String error = "";

  /** The messages of the open channel could not be read; the next look at the chat tries again. */
  private boolean loadFailed;

  private long mutedUntil;
  private long readUpTo;

  /** The newest message the player has seen; none before the first messages were read. */
  private @Nullable Long seenUpTo;

  private boolean atBottom = true;
  private int scrollBottom;
  private int listWidth;

  /**
   * @param tabs The screen's chat column, which gets a tab for the chat; none for a folded chat.
   * @param title The name of the chat's tab, eg "Lobby"; empty for a folded chat.
   */
  private CrossplayChat(
      final CrossplaySession session,
      final CrossplaySocket socket,
      final CrossplayPlayerIcons icons,
      final Consumer<String> showProfile,
      final @Nullable ChatTabs tabs,
      final String title) {
    super(new BorderLayout(0, 6));
    this.session = session;
    this.socket = socket;
    this.icons = icons;
    this.showProfile = showProfile;
    dock = tabs == null ? null : tabs.newTab(title, this, this::focusInput, this::seenChanged);
    final boolean folding = dock == null;
    // the server words the refusals
    LookAndFeel.setSmallStyle(note);
    input.putClientProperty("JTextField.placeholderText", "Message");
    input.putClientProperty("FlatLaf.style", "arc: 999; margin: 6,12,6,6");
    input.addActionListener(e -> send());
    muteEnd.setRepeats(false);

    final JPanel bottom = new JPanel(new BorderLayout(0, 2));
    bottom.add(note, BorderLayout.NORTH);
    final JPanel inputRow = new JPanel(new BorderLayout(4, 0));
    inputRow.add(input, BorderLayout.CENTER);
    inputRow.add(sendButton, BorderLayout.EAST);
    bottom.add(inputRow, BorderLayout.CENTER);
    body.add(newTranscript(), BorderLayout.CENTER);
    body.add(bottom, BorderLayout.SOUTH);
    if (folding) {
      body.setPreferredSize(new Dimension(0, UNFOLDED_HEIGHT));
      body.setVisible(false);
      body.setBorder(BorderFactory.createMatteBorder(RESIZE_GRIP, 0, 0, 0, getBackground()));
      makeHeightDraggable();
      add(newBar(), BorderLayout.NORTH);
    }
    add(body, BorderLayout.CENTER);

    socket.addListener(listener);
    close();
    // the sign-in told a mute; later ones come as a notice over the socket
    muteUntil(session.mutedUntil().orElse(0L));
  }

  /**
   * A chat under the board: a bar with the newest message, which a click unfolds.
   *
   * @param showProfile Runs with a username when the player asks for the profile of a writer.
   */
  static CrossplayChat newFolded(
      final CrossplaySession session,
      final CrossplaySocket socket,
      final CrossplayPlayerIcons icons,
      final Consumer<String> showProfile) {
    return new CrossplayChat(session, socket, icons, showProfile, null, "");
  }

  /**
   * A chat of the screen, eg the lobby's or one with a friend: a tab of its chat column, shown
   * while a channel is open.
   *
   * @param title The name of its tab, eg "Lobby".
   */
  static CrossplayChat newTab(
      final CrossplaySession session,
      final CrossplaySocket socket,
      final CrossplayPlayerIcons icons,
      final Consumer<String> showProfile,
      final ChatTabs tabs,
      final String title) {
    return new CrossplayChat(session, socket, icons, showProfile, tabs, title);
  }

  /** The chat's tab in the screen's chat column; none for a folded chat. */
  Optional<Tab> tab() {
    return Optional.ofNullable(dock);
  }

  /**
   * Lets the player drag the top edge of the unfolded messages up and down, like the divider of a
   * split pane: a higher chat up to most of the window, a lower one down to a few lines.
   */
  private void makeHeightDraggable() {
    final MouseAdapter drag =
        new MouseAdapter() {
          @Override
          public void mouseMoved(final MouseEvent e) {
            body.setCursor(
                Cursor.getPredefinedCursor(
                    e.getY() < RESIZE_GRIP ? Cursor.N_RESIZE_CURSOR : Cursor.DEFAULT_CURSOR));
          }

          @Override
          public void mouseDragged(final MouseEvent e) {
            if (body.getCursor().getType() != Cursor.N_RESIZE_CURSOR) {
              return;
            }
            // dragging up (a negative y) makes the chat higher
            final int most = Math.max(MIN_UNFOLDED_HEIGHT, getRootPane().getHeight() * 3 / 4);
            final int height = Math.clamp(body.getHeight() - e.getY(), MIN_UNFOLDED_HEIGHT, most);
            body.setPreferredSize(new Dimension(0, height));
            revalidate();
          }
        };
    body.addMouseListener(drag);
    body.addMouseMotionListener(drag);
  }

  /** The folded chat: its newest message, the number of new ones, and the way to unfold it. */
  private Surface newBar() {
    final JLabel icon = new JLabel(OnlineUi.newIcon(Glyph.CHAT, 18));
    final JPanel end = new JPanel(new BorderLayout(8, 0));
    end.setOpaque(false);
    end.add(OnlineUi.centeredVertically(unread), BorderLayout.CENTER);
    end.add(fold, BorderLayout.EAST);
    final Surface bar = new Surface(new BorderLayout(10, 0), OnlineUi.surfaceHigh());
    bar.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 12));
    bar.add(icon, BorderLayout.WEST);
    bar.add(newest, BorderLayout.CENTER);
    bar.add(end, BorderLayout.EAST);
    return bar.withAction("Chat", () -> unfold(!body.isVisible()));
  }

  private void unfold(final boolean open) {
    body.setVisible(open);
    if (open) {
      atBottom = true;
      input.requestFocusInWindow();
      if (loadFailed) {
        load(channel);
      }
    }
    showSummary();
    revalidate();
  }

  private JPanel newTranscript() {
    list.setCellRenderer(new Bubbles());
    list.setFocusable(false);
    list.setBackground(UIManager.getColor("Panel.background"));
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(final MouseEvent event) {
            showMenu(event);
          }

          @Override
          public void mouseReleased(final MouseEvent event) {
            showMenu(event);
          }

          @Override
          public void mouseClicked(final MouseEvent event) {
            if (event.getButton() == MouseEvent.BUTTON1 && event.getX() <= Bubbles.TEXT_LEFT) {
              writerAt(event.getPoint()).ifPresent(showProfile);
            }
          }
        });
    // a bubble is as high as its text needs at the width of the list
    list.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent event) {
            if (list.getWidth() != listWidth) {
              listWidth = list.getWidth();
              measureAgain();
            }
          }
        });
    final JScrollPane scroll = OnlineUi.newScroll(list);
    final BoundedRangeModel bar = scroll.getVerticalScrollBar().getModel();
    bar.addChangeListener(e -> keepAtBottom(bar));
    hintLabel.setHorizontalAlignment(SwingConstants.CENTER);
    transcript.add(scroll, MESSAGES_PAGE);
    transcript.add(hintLabel, HINT_PAGE);
    return transcript;
  }

  /** A list asks its rows for their height only when it is told that they changed. */
  private void measureAgain() {
    list.setFixedCellHeight(1);
    list.setFixedCellHeight(-1);
  }

  /** The menu of a message of another player; systems differ in whether press or release asks. */
  private void showMenu(final MouseEvent event) {
    if (event.isPopupTrigger()) {
      messageAt(event.getPoint())
          .filter(message -> !message.username().equals(session.getUsername()))
          .filter(message -> !DELETED_USER.equals(message.username()))
          .ifPresent(message -> newMenu(message).show(list, event.getX(), event.getY()));
    }
  }

  private Optional<ChatMessage> messageAt(final Point point) {
    final int index = list.locationToIndex(point);
    // the room below the last row belongs to no message
    return index >= 0 && list.getCellBounds(index, index).contains(point)
        ? Optional.ofNullable(rows.get(index).message())
        : Optional.empty();
  }

  /** The writer of the message at a point, if that is somebody with a profile. */
  private Optional<String> writerAt(final Point point) {
    return messageAt(point)
        .map(ChatMessage::username)
        .filter(writer -> !writer.equals(session.getUsername()) && !DELETED_USER.equals(writer));
  }

  private JPopupMenu newMenu(final ChatMessage message) {
    final String writer = message.username();
    final JPopupMenu menu = new JPopupMenu();
    menu.add("Profile").addActionListener(e -> showProfile.accept(writer));
    menu.add("Report message")
        .addActionListener(
            e ->
                CrossplayReport.show(
                    this,
                    session,
                    Report.builder()
                        .username(writer)
                        .target("message")
                        .chatMessageId(message.id())));
    menu.add("Block").addActionListener(e -> block(writer));
    return menu;
  }

  private void block(final String username) {
    final int answer =
        JOptionPane.showConfirmDialog(
            this,
            "Block "
                + username
                + "? You will not see each other's messages and cannot invite each other.",
            "Block",
            JOptionPane.OK_CANCEL_OPTION);
    if (answer != JOptionPane.OK_OPTION) {
      return;
    }
    CompletableFuture.runAsync(
            () -> session.run((api, token) -> api.block(token, new Username(username))))
        .whenComplete(
            (blocked, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (failure == null) {
                        // the server sends none of their messages any more; these go at once
                        messages.values().removeIf(message -> message.username().equals(username));
                        render();
                      } else {
                        showError(CrossplaySession.describe(failure));
                      }
                    }));
  }

  /**
   * Follows new messages while the view shows the newest one; a player who reads older ones stays
   * there.
   */
  private void keepAtBottom(final BoundedRangeModel bar) {
    final int bottom = bar.getMaximum() - bar.getExtent();
    if (bottom != scrollBottom) {
      // the messages or the height of the view changed, the player did not scroll
      scrollBottom = bottom;
      if (atBottom) {
        bar.setValue(bottom);
      }
    } else {
      atBottom = bar.getValue() >= bottom - BOTTOM_SLACK;
    }
  }

  /**
   * Shows a channel: reads its latest messages, then shows new ones as they come. Opening the
   * channel that is open does nothing.
   *
   * @param opened {@code lobby}, {@code game:<game id>} or the private channel of a friend.
   */
  void open(final String opened) {
    if (!opened.equals(channel)) {
      showChannel(opened, "Loading…");
      setVisible(true);
      Optional.ofNullable(dock).ifPresent(Tab::channelOpened);
      load(opened);
    } else if (loadFailed) {
      load(opened);
    }
  }

  /**
   * No channel: a folded or dockable chat is not shown at all, a page shows nothing and takes no
   * input.
   */
  void close() {
    showChannel("", "");
    setVisible(dock != null);
    Optional.ofNullable(dock).ifPresent(Tab::channelClosed);
  }

  /** A dockable chat came into the player's view or went out of it. */
  void seenChanged() {
    if (isSeen()) {
      atBottom = true;
      if (loadFailed && !channel.isEmpty()) {
        load(channel);
      }
    }
    showSummary();
  }

  /** The cursor into the input, eg when the chat opens. */
  void focusInput() {
    input.requestFocusInWindow();
  }

  /** Whether the player sees the messages: those there are then not new. */
  private boolean isSeen() {
    return dock == null ? body.isVisible() : dock.isSeen();
  }

  /** The chat is not needed any more, eg its board closed: it stops listening to the socket. */
  void dispose() {
    close();
    socket.removeListener(listener);
  }

  private void showChannel(final String shown, final String hint) {
    channel = shown;
    hintLabel.setText(hint);
    error = "";
    loadFailed = false;
    readUpTo = 0;
    seenUpTo = null;
    atBottom = true;
    messages.clear();
    // the channel can change without a click, eg when the player opens another game: what was
    // typed for a game or a friend must not go to another chat
    input.setText("");
    render();
    showInput();
  }

  /** The profile pictures became known: paint the messages again. */
  void iconsChanged() {
    list.repaint();
  }

  /** Reads the latest messages of a channel; they join the ones that are shown already. */
  private void load(final String loaded) {
    CompletableFuture.supplyAsync(() -> session.call((api, token) -> api.chat(token, loaded)))
        .whenComplete(
            (history, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      // the player may have opened another channel meanwhile
                      if (!loaded.equals(channel)) {
                        return;
                      }
                      final boolean failedBefore = loadFailed;
                      loadFailed = failure != null;
                      if (failure == null) {
                        hintLabel.setText(NO_MESSAGES);
                        if (failedBefore) {
                          // only its own error: one about a message sent meanwhile stays
                          showError("");
                        }
                        add(history);
                        if (seenUpTo == null) {
                          // what was there when the chat opened is not new
                          seenUpTo = messages.isEmpty() ? 0 : messages.lastKey();
                          showSummary();
                        }
                      } else {
                        hintLabel.setText("");
                        showError(CrossplaySession.describe(failure));
                      }
                    }));
  }

  /** What the socket says, on the event thread. */
  private void received(final String type, final JsonObject message) {
    switch (type) {
      case CrossplaySocket.CONNECTED -> {
        // messages may have been missed while there was no connection; the first connection reads
        // what opening the channel just read, which changes nothing
        if (!channel.isEmpty()) {
          load(channel);
        }
      }
      case "chat_message" -> {
        final ChatMessage sent = CrossplaySocket.decode(message, ChatMessage.class);
        if (channel.equals(sent.channel())) {
          add(List.of(sent));
        }
      }
      case "chat_deleted" -> {
        // a moderator removed it
        if (messages.remove(message.get("id").getAsLong()) != null) {
          render();
        }
      }
      case "chat_error" -> {
        final Refusal refusal = CrossplaySocket.decode(message, Refusal.class);
        if (channel.equals(refusal.channel())) {
          showError(Optional.ofNullable(refusal.reason()).orElse("The message was not sent"));
        }
      }
      case "moderation_notice" -> {
        final Notice notice = CrossplaySocket.decode(message, Notice.class);
        if ("mute".equals(notice.kind())) {
          // a mute without an end lifts the mute
          muteUntil(notice.until() == null ? 0 : notice.until());
        }
      }
      default -> {
        // of no concern to the chat
      }
    }
  }

  private void add(final List<ChatMessage> added) {
    added.forEach(message -> messages.put(message.id(), message));
    while (messages.size() > MAX_MESSAGES) {
      messages.pollFirstEntry();
    }
    render();
    markRead();
  }

  /** Shows the messages anew, or the hint while there are none. */
  private void render() {
    rows.clear();
    rows.addAll(rowsOf(List.copyOf(messages.values()), session.getUsername(), LocalDate.now()));
    pages.show(transcript, messages.isEmpty() ? HINT_PAGE : MESSAGES_PAGE);
    showSummary();
  }

  /**
   * The rows of a chat: before the first message of a day a row that names the day, and on every
   * message whether it starts a run of its writer, which shows picture and name.
   */
  @VisibleForTesting
  static List<Row> rowsOf(
      final List<ChatMessage> shown, final String player, final LocalDate today) {
    final List<Row> result = new ArrayList<>();
    for (int i = 0; i < shown.size(); i++) {
      final ChatMessage message = shown.get(i);
      final LocalDate day = dayOf(message);
      final boolean newDay = i == 0 || !dayOf(shown.get(i - 1)).equals(day);
      if (newDay) {
        result.add(new Row(null, dayLabel(day, today), false, false));
      }
      result.add(
          new Row(
              message,
              "",
              newDay || !shown.get(i - 1).username().equals(message.username()),
              message.username().equals(player)));
    }
    return result;
  }

  private static LocalDate dayOf(final ChatMessage message) {
    return Instant.ofEpochMilli(message.sentAt()).atZone(ZoneId.systemDefault()).toLocalDate();
  }

  private static String dayLabel(final LocalDate day, final LocalDate today) {
    if (day.equals(today)) {
      return "Today";
    }
    return day.equals(today.minusDays(1)) ? "Yesterday" : DATE.format(day);
  }

  /**
   * A row of the chat.
   *
   * @param message The message; none for the row that names a day.
   * @param day The name of the day, eg "Today"; empty for a message.
   * @param first Whether the message starts a run of its writer.
   * @param mine Whether the signed-in player wrote it.
   */
  record Row(@Nullable ChatMessage message, String day, boolean first, boolean mine) {}

  /** What the chat shows, line by line: for tests. */
  @VisibleForTesting
  String shownText() {
    return messages.isEmpty()
        ? hintLabel.getText()
        : IntStream.range(0, rows.size())
            .mapToObj(rows::get)
            .map(
                row ->
                    row.message() == null
                        ? row.day()
                        : (row.first() && !row.mine() ? row.message().username() + "\n" : "")
                            + row.message().text())
            .collect(Collectors.joining("\n"));
  }

  /**
   * The bar of a folded chat, or the button of a dockable one: the newest message and how many came
   * since the player looked.
   */
  private void showSummary() {
    final boolean open = isSeen();
    if (open && !messages.isEmpty()) {
      seenUpTo = messages.lastKey();
    }
    final Long seen = seenUpTo;
    final long newOnes =
        seen == null
            ? 0
            : messages.tailMap(seen, false).values().stream()
                .filter(message -> !message.username().equals(session.getUsername()))
                .count();
    unread.setText(String.valueOf(newOnes));
    unread.setVisible(newOnes > 0);
    Optional.ofNullable(dock).ifPresent(shown -> shown.showUnread(newOnes));
    newest.setText(
        messages.isEmpty()
            ? "Chat"
            : messages.lastEntry().getValue().username()
                + ": "
                + messages.lastEntry().getValue().text());
    newest.setForeground(
        messages.isEmpty()
            ? LookAndFeel.getSecondaryTextColor()
            : UIManager.getColor("Label.foreground"));
    fold.setIcon(OnlineUi.newIcon(open ? Glyph.DOWN : Glyph.UP, 20));
    fold.setToolTipText(open ? "Close chat" : "Open chat");
  }

  /**
   * A private chat that is shown is read up to its newest message: the server counts the newer ones
   * of the friend as unread. The lobby and the games have no such count.
   */
  private void markRead() {
    if (!channel.startsWith(PRIVATE_CHANNEL)
        || messages.isEmpty()
        || messages.lastKey() <= readUpTo) {
      return;
    }
    final String read = channel;
    final long newestId = messages.lastKey();
    readUpTo = newestId;
    CompletableFuture.runAsync(
            () -> session.run((api, token) -> api.markRead(token, read, new ChatRead(newestId))))
        .exceptionally(
            failure -> {
              log.info(
                  "Could not mark the chat {} as read: {}",
                  read,
                  CrossplaySession.describe(failure));
              return null;
            });
  }

  private void send() {
    // the server trims too, and counts as this does
    final String text = input.getText().strip();
    if (text.isEmpty()) {
      return;
    }
    if (text.codePointCount(0, text.length()) > MAX_CHARACTERS) {
      showError("A chat message needs 1 to " + MAX_CHARACTERS + " characters");
    } else if (socket.sendChat(channel, text)) {
      // the server sends it back as a message of the channel
      input.setText("");
      atBottom = true;
      showError("");
    } else {
      showError("Not connected to the chat");
    }
  }

  private void showError(final String shownError) {
    error = shownError;
    showInput();
  }

  /** The input is off until the mute ends; then it comes back without a request. */
  private void muteUntil(final long until) {
    mutedUntil = until;
    muteEnd.stop();
    final long remaining = until - System.currentTimeMillis();
    if (remaining > 0) {
      muteEnd.setInitialDelay((int) Math.min(remaining + 1000, Integer.MAX_VALUE));
      muteEnd.start();
    }
    showInput();
  }

  @Override
  public void addNotify() {
    super.addNotify();
    muteUntil(mutedUntil);
  }

  /** A running timer would keep the chat, and with it the sign-in, alive after a log out. */
  @Override
  public void removeNotify() {
    muteEnd.stop();
    super.removeNotify();
  }

  private void showInput() {
    final boolean muted = mutedUntil > System.currentTimeMillis();
    input.setEnabled(!channel.isEmpty() && !muted);
    sendButton.setEnabled(input.isEnabled());
    final ZonedDateTime end = Instant.ofEpochMilli(mutedUntil).atZone(ZoneId.systemDefault());
    note.setText(muted ? "You are muted until " + DATE_AND_TIME.format(end) : error);
    note.setVisible(!note.getText().isEmpty());
  }

  /** What the server answers to a message it does not take, eg too many in a short time. */
  private record Refusal(String channel, @Nullable String reason) {}

  /**
   * A decision of the moderators about the player.
   *
   * @param kind warning, mute, ban_ended or report_closed.
   * @param until When a mute ends, in milliseconds since 1970.
   */
  private record Notice(String kind, @Nullable Long until) {}

  /**
   * Paints a row of the chat: a message as a bubble, as wide as its text up to four fifths of the
   * list, with the time in its corner; or the name of a day in the middle.
   */
  private final class Bubbles extends JPanel implements ListCellRenderer<Row> {
    @Serial private static final long serialVersionUID = -4802267113085503348L;

    /** Where the bubbles of the others start: beside the picture. */
    static final int TEXT_LEFT = 36;

    private static final int AVATAR_SIZE = 28;
    private static final int PAD_X = 11;
    private static final int PAD_Y = 6;
    private static final int ARC = 22;
    private static final int MAX_WIDTH = 520;

    private final JLabel avatar = new JLabel();
    private final JLabel name = OnlineUi.newQuietText("");
    private final JTextArea text = new JTextArea();
    private final JLabel time = OnlineUi.newQuietText("");
    private final JLabel day = OnlineUi.newQuietText("");
    private final Rectangle bubble = new Rectangle();
    private Color bubbleColor = Color.GRAY;
    private int height;

    Bubbles() {
      super(null);
      setOpaque(false);
      LookAndFeel.setSmallStyle(name);
      LookAndFeel.setSmallStyle(time);
      LookAndFeel.setSmallStyle(day);
      day.setHorizontalAlignment(SwingConstants.CENTER);
      text.setEditable(false);
      text.setLineWrap(true);
      text.setWrapStyleWord(true);
      text.setOpaque(false);
      text.setBorder(null);
      text.setFont(UIManager.getFont("Label.font"));
      List.of(avatar, name, text, time, day).forEach(this::add);
    }

    @Override
    public Component getListCellRendererComponent(
        final JList<? extends Row> chat,
        final Row row,
        final int index,
        final boolean isSelected,
        final boolean cellHasFocus) {
      final ChatMessage message = row.message();
      List.of(avatar, name, text, time).forEach(part -> part.setVisible(message != null));
      day.setVisible(message == null);
      if (message == null) {
        day.setText(row.day());
        height = day.getPreferredSize().height + 16;
        day.setBounds(0, 8, chat.getWidth(), height - 16);
        bubble.setBounds(0, 0, 0, 0);
        getAccessibleContext().setAccessibleName(row.day());
      } else {
        place(message, row, chat.getWidth());
      }
      return this;
    }

    private void place(final ChatMessage message, final Row row, final int width) {
      final boolean named = row.first() && !row.mine();
      name.setVisible(named);
      avatar.setVisible(named);
      name.setText(message.username());
      // no account behind the name of a deleted one: nothing to ask the server for
      avatar.setIcon(
          !named
              ? null
              : DELETED_USER.equals(message.username())
                  ? CrossplayIcons.avatar(message.username(), null, AVATAR_SIZE)
                  : icons.avatar(message.username(), AVATAR_SIZE));
      text.setText(message.text());
      // the day stands above the first message of it
      time.setText(
          TIME.format(Instant.ofEpochMilli(message.sentAt()).atZone(ZoneId.systemDefault())));
      getAccessibleContext().setAccessibleName(message.username() + ": " + message.text());

      final int left = row.mine() ? 0 : TEXT_LEFT;
      final Dimension timeSize = time.getPreferredSize();
      final int widest =
          Math.max(timeSize.width, Math.min(MAX_WIDTH, (width - left) * 4 / 5) - 2 * PAD_X);
      final FontMetrics metrics = text.getFontMetrics(text.getFont());
      final int natural = message.text().lines().mapToInt(metrics::stringWidth).max().orElse(0) + 4;
      final int textWidth = Math.clamp(natural, timeSize.width, widest);
      // a text area knows its height only for a width
      text.setSize(textWidth, Short.MAX_VALUE);
      final int textHeight = text.getPreferredSize().height;
      final int top = row.first() ? 8 : 2;
      final int nameHeight = named ? name.getPreferredSize().height + 2 : 0;
      bubble.setBounds(
          row.mine() ? width - textWidth - 2 * PAD_X - 4 : left,
          top + nameHeight,
          textWidth + 2 * PAD_X,
          textHeight + timeSize.height + 2 * PAD_Y);
      bubbleColor = row.mine() ? OnlineUi.primaryContainer() : OnlineUi.surfaceHigh();
      name.setBounds(left + 6, top, Math.max(0, width - left - 6), nameHeight);
      avatar.setBounds(0, top + nameHeight, AVATAR_SIZE, AVATAR_SIZE);
      text.setBounds(bubble.x + PAD_X, bubble.y + PAD_Y, textWidth, textHeight);
      time.setBounds(
          bubble.x + bubble.width - PAD_X - timeSize.width,
          bubble.y + PAD_Y + textHeight,
          timeSize.width,
          timeSize.height);
      height = bubble.y + bubble.height;
    }

    @Override
    public Dimension getPreferredSize() {
      // the list gives a row its own width
      return new Dimension(0, height);
    }

    @Override
    protected void paintComponent(final Graphics g) {
      final Graphics2D graphics = (Graphics2D) g.create();
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setColor(bubbleColor);
      graphics.fillRoundRect(bubble.x, bubble.y, bubble.width, bubble.height, ARC, ARC);
      graphics.dispose();
    }
  }
}
