package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviewBox;
import games.strategy.engine.framework.map.download.MapPreviews;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.io.Serial;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import lombok.experimental.UtilityClass;
import org.triplea.swing.SwingAction;

/**
 * The look the cross-platform page takes from the TripleA Mobile app, so that a player finds on the
 * desktop what the phone shows: one column of rounded cards in the middle of the window under small
 * headings in capitals, round pictures, status words on pills, line icons instead of labelled
 * buttons, and one thin scroll bar per page. The colors come from the theme.
 */
@UtilityClass
final class CrossplayUi {
  /** The widest the column of a page gets; a wider window leaves room on both sides. */
  static final int COLUMN_WIDTH = 800;

  /** How wide the column beside the page is in a wide window, with the docked chat. */
  static final int SIDE_WIDTH = 360;

  /** From this width on a screen has room for the column beside its page. */
  private static final int WIDE_WIDTH = 1100;

  /** The room a page keeps to the window's edges when the window is narrower than the column. */
  private static final int EDGE = 16;

  private static final int CARD_ARC = 20;

  /** A free seat's green, as in the app: readable on the light and the dark theme. */
  private static final Color FREE = new Color(0x2E9E5B);

  /** The color of a card: a little off the page's. */
  static Color surface() {
    return mix(themeColor("Panel.background"), themeColor("Label.foreground"), 0.08f);
  }

  /** The color of what lies on a card or stands out more, eg a pill or the chat's bar. */
  static Color surfaceHigh() {
    return mix(themeColor("Panel.background"), themeColor("Label.foreground"), 0.16f);
  }

  /** The color of what waits for the player, eg the card of a game whose turn it is. */
  static Color primaryContainer() {
    return mix(themeColor("Panel.background"), highlight(), 0.3f);
  }

  /** The color of a game the player won, as the app shows it. */
  static Color won() {
    return FREE;
  }

  /** The color of a game the player lost, and of an error. */
  static Color lost() {
    return Optional.ofNullable(UIManager.getColor("Actions.Red")).orElse(new Color(0xE5484D));
  }

  /** The one color of the client, eg of the name of an alliance. */
  static Color highlight() {
    return Optional.ofNullable(UIManager.getColor("TripleA.highlightBackground"))
        .orElseGet(LookAndFeel::getAccentColor);
  }

  private static Color themeColor(final String key) {
    return Optional.ofNullable(UIManager.getColor(key)).orElse(Color.GRAY);
  }

  private static Color mix(final Color from, final Color to, final float share) {
    return new Color(
        Math.round(from.getRed() + (to.getRed() - from.getRed()) * share),
        Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * share),
        Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * share));
  }

  /** A text of the server or of a player, which is never read as HTML. */
  static JLabel newText(final String text) {
    final JLabel label = new JLabel();
    label.putClientProperty("html.disable", Boolean.TRUE);
    label.setText(text);
    return label;
  }

  /** As {@link #newText}, in the color of secondary text. */
  static JLabel newQuietText(final String text) {
    final JLabel label = newText(text);
    label.setForeground(LookAndFeel.getSecondaryTextColor());
    return label;
  }

  /** As {@link #newText}, in the color of an error. */
  static JLabel newErrorText(final String text) {
    final JLabel label = newText(text);
    label.setForeground(lost());
    return label;
  }

  /** As {@link #newText}, larger and bold: the name of a game, a player or a nation. */
  static JLabel newTitle(final String text) {
    final JLabel label = newText(text);
    label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + 1.5f));
    return label;
  }

  /** A heading above a group of cards, in small capitals, eg "ONLINE · 3". */
  static JLabel newHeading(final String text) {
    final JLabel heading = LookAndFeel.newSectionLabel(text);
    heading.putClientProperty("html.disable", Boolean.TRUE);
    heading.setBorder(BorderFactory.createEmptyBorder(12, 6, 4, 6));
    return heading;
  }

  /** How loud a pill is. */
  enum Tone {
    /** Says how something stands. */
    QUIET,
    /** A free seat, or a player who is ready. */
    FREE,
    /** Wants the player's attention, eg a count of unread messages. */
    STRONG
  }

  /** A word or two on a rounded patch, eg "Free" or "Not ready". */
  static JLabel newPill(final String text, final Tone tone) {
    final Color background =
        switch (tone) {
          case FREE -> mix(surface(), FREE, 0.35f);
          case STRONG -> highlight();
          default -> surfaceHigh();
        };
    final JLabel pill =
        new JLabel() {
          @Serial private static final long serialVersionUID = 3318840067412204581L;

          @Override
          protected void paintComponent(final Graphics g) {
            final Graphics2D graphics = (Graphics2D) g.create();
            graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(background);
            graphics.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            graphics.dispose();
            super.paintComponent(g);
          }
        };
    pill.putClientProperty("html.disable", Boolean.TRUE);
    pill.setText(text);
    LookAndFeel.setSmallStyle(pill);
    pill.setForeground(
        tone == Tone.QUIET
            ? LookAndFeel.getSecondaryTextColor()
            : LookAndFeel.getContrastingTextColor(background));
    pill.setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
    return pill;
  }

  /** A button that is only a line icon; the name is its tool tip and what a screen reader says. */
  static JButton newIconButton(final Glyph glyph, final String name, final Runnable action) {
    final JButton button = newIconButton(glyph, name);
    button.addActionListener(e -> action.run());
    return button;
  }

  /**
   * As {@link #newIconButton(Glyph, String, Runnable)}, for a button that needs itself, eg to show
   * a menu below it.
   */
  static JButton newIconButton(final Glyph glyph, final String name) {
    final JButton button = new JButton(new GlyphIcon(glyph, 22));
    LookAndFeel.setBorderlessButtonStyle(button);
    button.setToolTipText(name);
    button.getAccessibleContext().setAccessibleName(name);
    button.setMargin(new Insets(6, 6, 6, 6));
    return button;
  }

  /** A line icon in the color of the text. */
  static Icon newIcon(final Glyph glyph, final int size) {
    return new GlyphIcon(glyph, size);
  }

  /** What a list shows while it is empty: a large icon and one line. */
  static JComponent newEmptyState(final Glyph glyph, final String text) {
    final JLabel message = newQuietText(text);
    message.setIcon(new GlyphIcon(glyph, 56));
    message.setVerticalTextPosition(SwingConstants.BOTTOM);
    message.setHorizontalTextPosition(SwingConstants.CENTER);
    message.setIconTextGap(10);
    message.setHorizontalAlignment(SwingConstants.CENTER);
    message.setBorder(BorderFactory.createEmptyBorder(40, 0, 16, 0));
    message.setMaximumSize(new Dimension(Integer.MAX_VALUE, message.getPreferredSize().height));
    return message;
  }

  /** A scroll pane without a frame and with a thin bar, which shows only while there is more. */
  static JScrollPane newScroll(final JComponent view) {
    final JScrollPane scroll =
        new JScrollPane(
            view,
            ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    scroll.setBorder(null);
    scroll.getVerticalScrollBar().setUnitIncrement(24);
    scroll
        .getVerticalScrollBar()
        .putClientProperty(
            "FlatLaf.style",
            "width: 8; thumbArc: 999; thumbInsets: 2,1,2,1; showButtons: false; track: "
                + LookAndFeel.convertColorToHex(themeColor("Panel.background")));
    return scroll;
  }

  /**
   * Shows a button over the bottom right corner of the content, as the app's floating button: the
   * way to something new stays in reach however far the list is scrolled.
   */
  static JComponent withFloating(final JComponent content, final JComponent button) {
    final JPanel layer =
        new JPanel(null) {
          @Serial private static final long serialVersionUID = -2291674405513319873L;

          @Override
          public void doLayout() {
            content.setBounds(0, 0, getWidth(), getHeight());
            final Dimension size = button.getPreferredSize();
            // at the edge of the column, not of a wide window
            final int right = Math.min(getWidth() - EDGE, (getWidth() + COLUMN_WIDTH) / 2);
            button.setBounds(
                right - size.width, getHeight() - EDGE - size.height, size.width, size.height);
          }

          @Override
          public boolean isOptimizedDrawingEnabled() {
            // the button lies over the content
            return false;
          }

          @Override
          public Dimension getPreferredSize() {
            return content.getPreferredSize();
          }
        };
    layer.add(button);
    layer.add(content);
    return layer;
  }

  /** The app's floating button: round, with an icon and, for an action with a name, its text. */
  static JButton newFloatingButton(final Glyph glyph, final String name, final String text) {
    final JButton button = new JButton(text, new GlyphIcon(glyph, 20));
    LookAndFeel.setPrimaryButtonStyle(button);
    button.putClientProperty("JButton.buttonType", "roundRect");
    button.setToolTipText(name);
    button.getAccessibleContext().setAccessibleName(name);
    button.setMargin(text.isEmpty() ? new Insets(12, 12, 12, 12) : new Insets(12, 16, 12, 20));
    return button;
  }

  /** Keeps the component in the middle of a wide window, at most {@link #COLUMN_WIDTH} wide. */
  static JComponent centered(final JComponent content) {
    final JPanel holder =
        new JPanel(new BorderLayout()) {
          @Serial private static final long serialVersionUID = 4471002338918275604L;

          @Override
          public Insets getInsets() {
            final int side = Math.max(EDGE, (getWidth() - COLUMN_WIDTH) / 2);
            return new Insets(0, side, 0, side);
          }
        };
    holder.add(content);
    return holder;
  }

  /** Whether a screen of this width shows a column beside its page, see {@link TwoColumns}. */
  static boolean isWide(final int width) {
    return width >= WIDE_WIDTH;
  }

  /**
   * A page with a column beside it while the window is wide, eg the docked chat, both together in
   * the middle of the window; a narrower window shows the page alone. It switches only when its
   * width crosses {@link #isWide}, so a switch never leads to another.
   */
  static final class TwoColumns extends JPanel {
    @Serial private static final long serialVersionUID = -1405563725262618367L;

    private final JComponent page;
    private final JComponent side;
    private final transient Runnable wideShown;
    private final transient Runnable narrowShown;
    private boolean wide;

    /**
     * @param wideShown Runs when the window became wide enough for the side column.
     * @param narrowShown Runs when the window became too narrow for it.
     */
    TwoColumns(
        final JComponent page,
        final JComponent side,
        final Runnable wideShown,
        final Runnable narrowShown) {
      super(null);
      this.page = page;
      this.side = side;
      this.wideShown = wideShown;
      this.narrowShown = narrowShown;
      side.setVisible(false);
      add(page);
      add(side);
      addComponentListener(
          new ComponentAdapter() {
            @Override
            public void componentResized(final ComponentEvent e) {
              fitWidth();
            }
          });
    }

    private void fitWidth() {
      final boolean nowWide = isWide(getWidth());
      if (nowWide != wide) {
        wide = nowWide;
        side.setVisible(wide);
        (wide ? wideShown : narrowShown).run();
        revalidate();
        repaint();
      }
    }

    @Override
    public void doLayout() {
      if (!wide) {
        page.setBounds(0, 0, getWidth(), getHeight());
        return;
      }
      // the page keeps its margins inside, the side column gets one to the window's edge
      final int pageWidth = Math.min(COLUMN_WIDTH + 2 * EDGE, getWidth() - SIDE_WIDTH - EDGE);
      final int left = Math.max(0, (getWidth() - pageWidth - SIDE_WIDTH - EDGE) / 2);
      page.setBounds(left, 0, pageWidth, getHeight());
      side.setBounds(left + pageWidth, EDGE / 2, SIDE_WIDTH, getHeight() - EDGE);
    }

    @Override
    public Dimension getPreferredSize() {
      return page.getPreferredSize();
    }
  }

  /**
   * A bar across the whole width at the bottom of a window, under a line, with the content in the
   * middle column, eg a folded chat: always in the same place, whatever is above it.
   */
  static JComponent newBottomBar(final JComponent content) {
    final JPanel bar = new JPanel(new BorderLayout());
    bar.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(
                1, 0, 0, 0, UIManager.getColor("Component.borderColor")),
            BorderFactory.createEmptyBorder(6, 0, 6, 0)));
    bar.add(centered(content));
    // no empty bar: it shows while its content does, eg a chat only while a channel is open
    bar.setVisible(content.isVisible());
    content.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentShown(final ComponentEvent e) {
            bar.setVisible(true);
          }

          @Override
          public void componentHidden(final ComponentEvent e) {
            bar.setVisible(false);
          }
        });
    return bar;
  }

  /**
   * The picture of a game's map, rounded; a neutral box while it loads and when the map is not
   * installed.
   */
  static JComponent newMapPicture(final MapPreviews previews, final String url, final int size) {
    final JComponent picture =
        new JComponent() {
          @Serial private static final long serialVersionUID = -6532204946615871903L;

          @Override
          protected void paintComponent(final Graphics g) {
            MapPreviewBox.paintPreview(
                (Graphics2D) g,
                previews,
                url,
                new Rectangle(0, 0, getWidth(), getHeight()),
                this::repaint);
          }
        };
    final Dimension box = new Dimension(size, size);
    picture.setPreferredSize(box);
    picture.setMinimumSize(box);
    picture.setMaximumSize(box);
    return picture;
  }

  /** Keeps the component at its own height in the middle of a row that is taller. */
  static JComponent centeredVertically(final JComponent component) {
    final JPanel holder = new JPanel(new GridBagLayout());
    holder.setOpaque(false);
    holder.add(component);
    return holder;
  }

  /**
   * Rows one below the other in a column that stays in the middle of a wide window and never gets
   * wider than {@link #COLUMN_WIDTH}; in a scroll pane it is as wide as the pane, so a long text is
   * cut short and nothing scrolls sideways.
   */
  static final class Column extends JPanel implements Scrollable {
    @Serial private static final long serialVersionUID = -7735282150447311562L;

    Column() {
      setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    }

    void addRow(final JComponent row) {
      row.setAlignmentX(LEFT_ALIGNMENT);
      // a row is as wide as the column and as high as it wants to be
      row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
      add(row);
    }

    void addGap(final int height) {
      add(Box.createVerticalStrut(height));
    }

    @Override
    public Insets getInsets() {
      final int side = Math.max(EDGE, (getWidth() - COLUMN_WIDTH) / 2);
      return new Insets(0, side, 0, side);
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
      return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(
        final Rectangle visibleRect, final int orientation, final int direction) {
      return 24;
    }

    @Override
    public int getScrollableBlockIncrement(
        final Rectangle visibleRect, final int orientation, final int direction) {
      return visibleRect.height;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
      return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
      return false;
    }
  }

  /**
   * A rounded area in a color of its own, eg a card. One with an action is lit while the mouse is
   * over it and runs the action on a click, and from the keyboard with Enter or Space.
   */
  static final class Surface extends JPanel {
    @Serial private static final long serialVersionUID = 6127734550198820312L;
    private static final String ACTION_KEY = "open";

    private final Color color;
    private final int arc;
    private boolean lit;

    Surface(final LayoutManager layout, final Color color) {
      this(layout, color, CARD_ARC);
    }

    Surface(final LayoutManager layout, final Color color, final int arc) {
      super(layout);
      this.color = color;
      this.arc = arc;
      setOpaque(false);
      // what lies on it asks for this, eg the ring around a player's status dot
      setBackground(color);
    }

    /** A card with a picture on the left, texts in the middle and actions on the right. */
    static Surface newCard(final Color color) {
      final Surface card = new Surface(new BorderLayout(12, 0), color);
      card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 10));
      return card;
    }

    /** Makes the whole area a button with this name; what lies on it keeps its own clicks. */
    Surface withAction(final String name, final Runnable action) {
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      setFocusable(true);
      getAccessibleContext().setAccessibleName(name);
      addMouseListener(
          new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent event) {
              if (event.getButton() == MouseEvent.BUTTON1) {
                action.run();
              }
            }

            @Override
            public void mouseEntered(final MouseEvent event) {
              light(true);
            }

            @Override
            public void mouseExited(final MouseEvent event) {
              // over a button on the card the mouse is still over the card
              light(contains(event.getPoint()) && isShowing());
            }
          });
      addFocusListener(
          new FocusListener() {
            @Override
            public void focusGained(final FocusEvent event) {
              repaint();
            }

            @Override
            public void focusLost(final FocusEvent event) {
              repaint();
            }
          });
      getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), ACTION_KEY);
      getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), ACTION_KEY);
      getActionMap().put(ACTION_KEY, SwingAction.of(ACTION_KEY, action));
      return this;
    }

    private void light(final boolean on) {
      if (lit != on) {
        lit = on;
        repaint();
      }
    }

    @Override
    protected void paintComponent(final Graphics g) {
      final Graphics2D graphics = (Graphics2D) g.create();
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setColor(lit ? mix(color, themeColor("Label.foreground"), 0.07f) : color);
      graphics.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
      if (isFocusOwner()) {
        graphics.setColor(LookAndFeel.getAccentColor());
        graphics.setStroke(new BasicStroke(1.5f));
        graphics.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, arc, arc);
      }
      graphics.dispose();
    }
  }

  /** The line icons of the page. */
  enum Glyph {
    BACK,
    CHAT,
    MORE,
    PLUS,
    CHEVRON,
    UP,
    DOWN,
    PERSON,
    SEND,
    LOCK,
    CLOSE,
    CHECK,
    TUNE,
    COPY,
    FLAG,
    GLOBE,
    KEY,
    TROPHY,
    POP_OUT,
    DOCK
  }

  /** Drawn on a grid of 24 units and scaled to its size, so it stays sharp at every size. */
  private record GlyphIcon(Glyph glyph, int size) implements Icon {
    private static final float GRID = 24f;

    @Override
    public int getIconWidth() {
      return size;
    }

    @Override
    public int getIconHeight() {
      return size;
    }

    @Override
    public void paintIcon(final Component component, final Graphics g, final int x, final int y) {
      final Graphics2D graphics = (Graphics2D) g.create();
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setRenderingHint(
          RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      graphics.translate(x, y);
      graphics.scale(size / GRID, size / GRID);
      final Color color =
          component == null ? themeColor("Label.foreground") : component.getForeground();
      graphics.setColor(
          component == null || component.isEnabled() ? color : LookAndFeel.getSecondaryTextColor());
      graphics.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      if (glyph == Glyph.MORE) {
        graphics.fill(shape());
      } else {
        graphics.draw(shape());
      }
      graphics.dispose();
    }

    private Shape shape() {
      final Lines path = new Lines();
      switch (glyph) {
        case BACK -> {
          path.line(19, 12, 5, 12);
          path.moveTo(11, 6);
          path.lineTo(5, 12);
          path.lineTo(11, 18);
        }
        case CHAT -> {
          path.append(new RoundRectangle2D.Float(4, 4, 16, 12, 5, 5), false);
          path.line(8, 16, 8, 20);
          path.lineTo(12, 16);
        }
        case MORE -> {
          path.append(new Ellipse2D.Float(10.3f, 3.8f, 3.4f, 3.4f), false);
          path.append(new Ellipse2D.Float(10.3f, 10.3f, 3.4f, 3.4f), false);
          path.append(new Ellipse2D.Float(10.3f, 16.8f, 3.4f, 3.4f), false);
        }
        case PLUS -> {
          path.line(12, 5, 12, 19);
          path.line(5, 12, 19, 12);
        }
        case CHEVRON -> {
          path.line(9, 6, 15, 12);
          path.lineTo(9, 18);
        }
        case UP -> {
          path.line(6, 15, 12, 9);
          path.lineTo(18, 15);
        }
        case DOWN -> {
          path.line(6, 9, 12, 15);
          path.lineTo(18, 9);
        }
        case PERSON -> {
          path.append(new Ellipse2D.Float(8.5f, 4, 7, 7), false);
          path.append(new Arc2D.Float(5, 14, 14, 12, 0, 180, Arc2D.OPEN), false);
        }
        case SEND -> {
          path.moveTo(4, 20);
          path.lineTo(21, 12);
          path.lineTo(4, 4);
          path.lineTo(4, 10);
          path.lineTo(14, 12);
          path.lineTo(4, 14);
          path.closePath();
        }
        case LOCK -> {
          path.append(new RoundRectangle2D.Float(6, 11, 12, 9, 3, 3), false);
          path.append(new Arc2D.Float(8.5f, 4.5f, 7, 7, 0, 180, Arc2D.OPEN), false);
          path.line(8.5f, 8, 8.5f, 11);
          path.line(15.5f, 8, 15.5f, 11);
        }
        case CLOSE -> {
          path.line(6, 6, 18, 18);
          path.line(18, 6, 6, 18);
        }
        case CHECK -> {
          path.line(5, 12.5f, 10, 17.5f);
          path.lineTo(19, 7);
        }
        case TUNE -> {
          path.line(4, 7, 20, 7);
          path.line(4, 12, 20, 12);
          path.line(4, 17, 20, 17);
          path.append(new Ellipse2D.Float(7, 5, 4, 4), false);
          path.append(new Ellipse2D.Float(13, 10, 4, 4), false);
          path.append(new Ellipse2D.Float(6, 15, 4, 4), false);
        }
        case COPY -> {
          path.append(new RoundRectangle2D.Float(8, 8, 11, 12, 3, 3), false);
          path.line(5, 16, 5, 6);
          path.quadTo(5, 4, 7, 4);
          path.lineTo(15, 4);
        }
        case FLAG -> {
          path.line(6, 4, 6, 20);
          path.moveTo(6, 5);
          path.lineTo(18, 5);
          path.lineTo(15.5f, 8.5f);
          path.lineTo(18, 12);
          path.lineTo(6, 12);
        }
        case GLOBE -> {
          path.append(new Ellipse2D.Float(4, 4, 16, 16), false);
          path.append(new Ellipse2D.Float(8.5f, 4, 7, 16), false);
          path.line(4, 12, 20, 12);
        }
        case KEY -> {
          path.append(new Ellipse2D.Float(4, 12, 7, 7), false);
          path.line(10, 13, 19, 4);
          path.line(16, 7, 18.5f, 9.5f);
        }
        case POP_OUT -> {
          path.moveTo(11, 5);
          path.lineTo(5, 5);
          path.lineTo(5, 19);
          path.lineTo(19, 19);
          path.lineTo(19, 13);
          path.line(12, 12, 20, 4);
          path.moveTo(14, 4);
          path.lineTo(20, 4);
          path.lineTo(20, 10);
        }
        case DOCK -> {
          path.append(new RoundRectangle2D.Float(4, 5, 16, 14, 3, 3), false);
          path.line(14, 5, 14, 19);
        }
        case TROPHY -> {
          path.moveTo(8, 4);
          path.lineTo(16, 4);
          path.lineTo(16, 9);
          path.quadTo(16, 13, 12, 13);
          path.quadTo(8, 13, 8, 9);
          path.closePath();
          path.line(12, 13, 12, 17);
          path.line(8.5f, 19.5f, 15.5f, 19.5f);
        }
        default -> throw new IllegalStateException("Unknown icon: " + glyph);
      }
      return path;
    }
  }

  /** A path that also takes a stroke from one point to another. */
  private static final class Lines extends Path2D.Float {
    @Serial private static final long serialVersionUID = 5540912087311264410L;

    void line(final float x1, final float y1, final float x2, final float y2) {
      moveTo(x1, y1);
      lineTo(x2, y2);
    }
  }
}
