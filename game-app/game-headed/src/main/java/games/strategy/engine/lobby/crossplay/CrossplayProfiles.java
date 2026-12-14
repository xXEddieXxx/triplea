package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.crossplay.CrossplayClient.RecentGame;
import games.strategy.engine.lobby.ui.OnlineUi;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.ScrollableJPanel;

/**
 * The pages of the cross-platform screen about players, as the TripleA Mobile app has them: a
 * player's profile ({@link CrossplayProfileView}, the player's own with the icon picker), the top
 * players ({@link CrossplayLeaderboard}) and the player's own account ({@link CrossplayAccount}).
 * Each shows in place of the page it was opened from, whose arrow goes back. For the event thread
 * only.
 */
final class CrossplayProfiles {
  private final BiConsumer<String, JComponent> showPage;
  private final CrossplaySession session;
  private final CrossplayPlayerIcons icons;
  private final Runnable changed;
  private final Runnable accountDeleted;
  private final Consumer<String> report;
  private final Function<RecentGame, String> mapPicture;

  /**
   * @param showPage Shows a page with its title over the page that is shown.
   * @param changed Runs on the event thread after the player changed something others see (icon,
   *     status, friends, blocks): the lists are read again.
   * @param accountDeleted Runs on the event thread after the account was deleted; the page then
   *     shows the sign-in.
   * @param report Opens the report dialog for a username.
   * @param mapPicture The picture of a profile's game's map if it is installed, else empty.
   */
  CrossplayProfiles(
      final BiConsumer<String, JComponent> showPage,
      final CrossplaySession session,
      final CrossplayPlayerIcons icons,
      final Runnable changed,
      final Runnable accountDeleted,
      final Consumer<String> report,
      final Function<RecentGame, String> mapPicture) {
    this.showPage = showPage;
    this.session = session;
    this.icons = icons;
    this.changed = changed;
    this.accountDeleted = accountDeleted;
    this.report = report;
    this.mapPicture = mapPicture;
  }

  /** The profile of a player; the player's own is editable (icon, status). */
  void showProfile(final String username) {
    final String title = username.equalsIgnoreCase(session.getUsername()) ? "My profile" : username;
    showPage.accept(title, OnlineUi.centered(newProfileView(username)));
  }

  @VisibleForTesting
  CrossplayProfileView newProfileView(final String username) {
    return new CrossplayProfileView(session, icons, changed, report, mapPicture, username);
  }

  /** The players with the highest ratings; a click on one opens the profile. */
  void showLeaderboard() {
    showPage.accept(
        "Top players", OnlineUi.centered(new CrossplayLeaderboard(session, this::showProfile)));
  }

  /** The player's own account: e-mail, notifications, password, delete account. */
  void showAccount() {
    showPage.accept(
        "Account", OnlineUi.centered(new CrossplayAccount(session, icons, accountDeleted)));
  }

  // what the pages share

  /** A label for a text of a player or of the server, which is never read as HTML. */
  static JLabel newText(final String text) {
    final JLabel label = new JLabel();
    label.putClientProperty("html.disable", Boolean.TRUE);
    label.setText(text);
    return label;
  }

  /** As {@link #newText}, in the quiet color of hints. */
  static JLabel newNote(final String text) {
    final JLabel note = newText(text);
    note.setForeground(LookAndFeel.getSecondaryTextColor());
    return note;
  }

  /**
   * As {@link #newText}, in bold.
   *
   * @param larger The points the text is larger than normal text.
   */
  static JLabel newTitle(final String text, final int larger) {
    final JLabel title = newText(text);
    title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + larger));
    return title;
  }

  /** The heading of a part of a window, with room above it. */
  static JLabel newSection(final String title) {
    final JLabel section = LookAndFeel.newSectionLabel(title);
    section.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
    return section;
  }

  static JButton newButton(final String title, final Runnable action) {
    final JButton button = new JButtonBuilder(title).actionListener(action).build();
    LookAndFeel.setSmallStyle(button);
    return button;
  }

  /** Components side by side, from the left edge; it shows what is behind it, eg a card. */
  static JPanel newLine(final JComponent... parts) {
    final JPanel line = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
    line.setOpaque(false);
    // a flow layout leaves its gap before the first component too
    line.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, 0));
    List.of(parts).forEach(line::add);
    return line;
  }

  /** Rows below each other, each as wide as the column and as high as it needs. */
  static JPanel newColumn(final List<? extends JComponent> rows) {
    final JPanel column = new JPanel();
    column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
    rows.forEach(
        row -> {
          // the same for every row, or the box layout shifts the rows against each other
          row.setAlignmentX(Component.LEFT_ALIGNMENT);
          column.add(row);
          column.add(Box.createRigidArea(new Dimension(0, 8)));
        });
    return column;
  }

  /**
   * The view of a scroll pane for a column: as wide as the window, so that rows of many small
   * things wrap, and at the top of a window that is higher than the column.
   */
  static JComponent newPage(final JComponent column) {
    final ScrollableJPanel page = new ScrollableJPanel();
    page.setLayout(new BorderLayout());
    page.setBorder(BorderFactory.createEmptyBorder(8, 20, 12, 20));
    page.add(column, BorderLayout.NORTH);
    return page;
  }

  /**
   * The requests of one window: one at a time, the answer on the event thread, and what is going on
   * or went wrong in the window's message line. For the event thread only.
   */
  static final class Requests {
    private final JLabel message = newNote(" ");
    private boolean busy;

    /** The line that says what is going on; the window shows it. */
    JLabel message() {
      return message;
    }

    /** Tells the player something in the message line, eg "Profile saved". */
    void say(final String text) {
      message.setText(text.isEmpty() ? " " : text);
    }

    /**
     * Sends a request in the background, unless one is on its way.
     *
     * @param request Blocks, eg {@code () -> session.call(...)}.
     * @param answered Gets the answer on the event thread; not called when the request failed.
     */
    <T> void ask(final Supplier<T> request, final Consumer<T> answered) {
      if (busy) {
        return;
      }
      busy = true;
      say("One moment...");
      CompletableFuture.supplyAsync(request)
          .whenComplete(
              (answer, error) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        busy = false;
                        if (error == null) {
                          say("");
                          answered.accept(answer);
                        } else {
                          say(CrossplaySession.describe(error));
                        }
                      }));
    }

    /** As {@link #ask}, for a request without an answer. */
    void tell(final Runnable request, final Runnable done) {
      ask(
          () -> {
            request.run();
            return true;
          },
          sent -> done.run());
    }
  }
}
