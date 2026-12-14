package games.strategy.engine.lobby.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.ui.ChatDock.Place;
import games.strategy.engine.lobby.ui.OnlineUi.CountIcon;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.Serial;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.triplea.swing.SwingAction;

/**
 * The layout of the online screens, the cross-platform one and the lobby, as a command room where
 * nothing hides behind a tab: the chats on the left ({@link ChatTabs}, docked), the board of games
 * in the middle, the friends or the players online on the right. Above it, in the screen's bar, a
 * search ({@link #newSearch}), on the cross-platform screen after the switch between its areas
 * Games and Lobby ({@link AreaSwitch}); the lobby's board is one page.
 *
 * <p>A window narrower than {@link OnlineUi#isWide} keeps the middle: the right column shrinks to
 * its compact form (eg pictures only), the chat to a tab at the left edge whose button shows it
 * floating over the window; a chat the player popped out leaves that tab too.
 */
public final class WarRoom extends JPanel {
  @Serial private static final long serialVersionUID = 4113276036950414211L;

  /** The two areas of the board. */
  public enum Area {
    /** The player's own games. */
    GAMES,
    /** The games the player may join or watch. */
    LOBBY;

    @Override
    public String toString() {
      return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
    }
  }

  /** How wide the chat column and the right column are; the board has the rest. */
  @VisibleForTesting
  record Columns(int chat, int side) {}

  /** The tab at the left edge that stands for the chat when it is not docked. */
  @VisibleForTesting static final int EDGE_WIDTH = 52;

  /** The right column of a narrow window: pictures only. */
  @VisibleForTesting static final int COMPACT_WIDTH = 64;

  private static final int SEARCH_WIDTH = 340;

  private final transient ChatDock<ChatTabs> chat;
  private final JComponent centre;
  private final JComponent side;
  private final JComponent compactSide;
  private final JComponent edge;
  private boolean wide;

  /**
   * @param chats The chats of the screen, docked on the left.
   * @param centre The board: the areas, or a page in their place, eg a game.
   * @param side The right column of a wide window, eg the friends.
   * @param compactSide The right column of a narrow one, eg the friends' pictures.
   */
  public WarRoom(
      final ChatTabs chats,
      final JComponent centre,
      final JComponent side,
      final JComponent compactSide) {
    super(null);
    chat = chats.dock();
    this.centre = centre;
    this.side = withSeparator(side, 12);
    this.compactSide = withSeparator(compactSide, 4);
    edge = newEdge(chat.button());
    add(chat.dock());
    add(edge);
    add(centre);
    add(this.side);
    add(this.compactSide);
    chat.showNarrow();
    addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            fitWidth();
          }
        });
  }

  private static JComponent withSeparator(final JComponent column, final int padding) {
    final JPanel holder = new JPanel(new BorderLayout());
    holder.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 1, 0, 0, LookAndFeel.getSeparatorColor()),
            BorderFactory.createEmptyBorder(8, padding, 8, padding)));
    holder.add(column);
    return holder;
  }

  /** The chat's tab at the left edge: its button with the number of new messages. */
  private static JComponent newEdge(final JButton chatButton) {
    final Surface tab = new Surface(new BorderLayout(), OnlineUi.surfaceHigh(), 16);
    tab.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
    tab.add(chatButton);
    final JPanel strip = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 16));
    strip.add(tab);
    return strip;
  }

  private void fitWidth() {
    final boolean nowWide = OnlineUi.isWide(getWidth());
    if (nowWide != wide) {
      wide = nowWide;
      if (wide) {
        chat.showWide();
      } else {
        chat.showNarrow();
      }
      revalidate();
      repaint();
    }
  }

  /** The widths of the columns beside the board in a window of this width. */
  @VisibleForTesting
  static Columns columns(final int width, final Place chatPlace) {
    final boolean wide = OnlineUi.isWide(width);
    return new Columns(
        wide && chatPlace == Place.DOCKED ? Math.clamp(width * 23L / 100, 290, 380) : EDGE_WIDTH,
        wide ? Math.clamp(width * 19L / 100, 250, 300) : COMPACT_WIDTH);
  }

  @Override
  public void doLayout() {
    final int width = getWidth();
    final int height = getHeight();
    final Place place = chat.where();
    final Columns columns = columns(width, place);
    // the dock shows itself while the chat is docked; the edge stands for it otherwise
    edge.setVisible(place != Place.DOCKED);
    chat.dock().setBounds(0, 0, columns.chat(), height);
    edge.setBounds(0, 0, columns.chat(), height);
    centre.setBounds(columns.chat(), 0, width - columns.chat() - columns.side(), height);
    side.setVisible(wide);
    compactSide.setVisible(!wide);
    side.setBounds(width - columns.side(), 0, columns.side(), height);
    compactSide.setBounds(width - columns.side(), 0, columns.side(), height);
  }

  @Override
  public Dimension getPreferredSize() {
    return centre.getPreferredSize();
  }

  /**
   * The search of the screen's bar: a round field; Ctrl+K puts the cursor into it, as in many
   * programs.
   *
   * @param changed Runs whenever its text changed.
   */
  public static JTextField newSearch(final String placeholder, final Runnable changed) {
    final JTextField search = new JTextField();
    search.putClientProperty("JTextField.placeholderText", placeholder + "   (Ctrl+K)");
    search.putClientProperty("JTextField.showClearButton", true);
    search.putClientProperty("FlatLaf.style", "arc: 999; margin: 4,12,4,6");
    search.getAccessibleContext().setAccessibleName(placeholder);
    search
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
    search
        .getInputMap(WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_K, InputEvent.CTRL_DOWN_MASK), "search");
    search
        .getActionMap()
        .put("search", SwingAction.of("search", () -> search.requestFocusInWindow()));
    final Dimension size = new Dimension(SEARCH_WIDTH, search.getPreferredSize().height);
    search.setPreferredSize(size);
    search.setMaximumSize(size);
    search.setMinimumSize(new Dimension(140, size.height));
    return search;
  }

  /**
   * The middle of the screen's bar: the switch of the areas and the search, left after the title.
   */
  public static JComponent newBarMiddle(final AreaSwitch areas, final JTextField search) {
    // the track as wide as its buttons, not the bar
    areas.setMaximumSize(areas.getPreferredSize());
    return newMiddle(areas, Box.createHorizontalStrut(14), search);
  }

  /** The middle of the bar of a screen whose board is one page: the search after the title. */
  public static JComponent newBarMiddle(final JTextField search) {
    return newMiddle(search);
  }

  private static JComponent newMiddle(final Component... parts) {
    final JPanel middle = new JPanel();
    middle.setOpaque(false);
    middle.setLayout(new BoxLayout(middle, BoxLayout.X_AXIS));
    middle.add(Box.createHorizontalStrut(24));
    Stream.of(parts).forEach(middle::add);
    middle.add(Box.createHorizontalGlue());
    return middle;
  }

  /**
   * Leaves the buttons of a bar with their icons only while the bar is narrower than {@link
   * OnlineUi#isWide}, so that the search keeps its room; their texts stay as tool tips.
   */
  public static void shortenWhenNarrow(final JComponent bar, final AbstractButton... buttons) {
    final List<String> texts = Stream.of(buttons).map(AbstractButton::getText).toList();
    bar.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            final boolean wide = OnlineUi.isWide(bar.getWidth());
            for (int i = 0; i < buttons.length; i++) {
              buttons[i].setText(wide ? texts.get(i) : "");
              if (buttons[i].getToolTipText() == null) {
                buttons[i].setToolTipText(texts.get(i));
              }
            }
          }
        });
  }

  /**
   * The player in the screen's bar: the picture and the name, a click shows the menu, eg the
   * account and logging out.
   */
  public static JButton newAccountButton(
      final Icon avatar, final String name, final String toolTip, final JPopupMenu menu) {
    final JButton account = new JButton();
    // a name is never read as HTML
    account.putClientProperty("html.disable", Boolean.TRUE);
    account.setText(name);
    account.setIcon(avatar);
    account.setIconTextGap(8);
    LookAndFeel.setBorderlessButtonStyle(account);
    account.setToolTipText(toolTip);
    account.getAccessibleContext().setAccessibleName("Menu of " + name);
    account.addActionListener(
        e ->
            menu.show(
                account, account.getWidth() - menu.getPreferredSize().width, account.getHeight()));
    return account;
  }

  /**
   * Games | Lobby: two buttons as one control, the chosen one raised; each says how many of its
   * games wait for the player.
   */
  public static final class AreaSwitch extends JPanel {
    @Serial private static final long serialVersionUID = 4479360129313618377L;

    private final Map<Area, JToggleButton> buttons = new EnumMap<>(Area.class);
    private final transient Map<Area, CountIcon> counts = new EnumMap<>(Area.class);

    /**
     * @param chosen Runs with the area the player chose.
     */
    public AreaSwitch(final Consumer<Area> chosen) {
      super(new FlowLayout(FlowLayout.LEADING, 2, 0));
      setOpaque(false);
      final ButtonGroup group = new ButtonGroup();
      for (final Area area : Area.values()) {
        final CountIcon count = new CountIcon();
        final JToggleButton button = new JToggleButton(area.toString(), count);
        button.setHorizontalTextPosition(SwingConstants.LEADING);
        button.setIconTextGap(6);
        button.putClientProperty("JButton.buttonType", "toolBarButton");
        button.putClientProperty("FlatLaf.style", "font: bold");
        button.setMargin(new Insets(5, 14, 5, 14));
        button.setFocusPainted(false);
        button.addActionListener(e -> chosen.accept(area));
        group.add(button);
        add(button);
        buttons.put(area, button);
        counts.put(area, count);
      }
      buttons.get(Area.GAMES).setSelected(true);
      setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
    }

    @Override
    protected void paintComponent(final Graphics g) {
      // the one control: a rounded track in the color of a card
      final Graphics2D graphics = (Graphics2D) g.create();
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setColor(OnlineUi.surface());
      graphics.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
      graphics.dispose();
    }

    /** Marks the area that shows, without running the action. */
    public void select(final Area area) {
      buttons.get(area).setSelected(true);
    }

    /** How many of the area's games wait for the player; none for 0. */
    public void showCount(final Area area, final long count) {
      counts.get(area).setCount(count);
      final JToggleButton button = buttons.get(area);
      button.setToolTipText(count == 0 ? null : count + " waiting for you");
      button.getAccessibleContext().setAccessibleName(area + (count == 0 ? "" : " · " + count));
      button.revalidate();
      button.repaint();
    }

    /** What the area's button says, with its count, eg "Games · 2". */
    public String titleOf(final Area area) {
      return buttons.get(area).getAccessibleContext().getAccessibleName();
    }
  }
}
