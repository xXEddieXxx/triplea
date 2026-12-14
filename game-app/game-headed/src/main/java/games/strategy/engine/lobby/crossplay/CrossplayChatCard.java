package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.lobby.crossplay.CrossplayUi.Glyph;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.Serial;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.BorderFactory;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import org.triplea.swing.SwingAction;

/**
 * A chat floating over the screen in the window's layered pane, as a rounded card: its title bar
 * drags it anywhere within the window, its edges and corners resize it, the buttons at the top
 * right dock it beside the page or close it, as Escape does. All chats share the place the player
 * gave the last one, while the client runs. Keys typed in it stay in it: the screen's own keys
 * without Ctrl, Alt or Meta do not fire.
 */
final class CrossplayChatCard extends JPanel {
  @Serial private static final long serialVersionUID = -3305741652931440618L;

  /** How wide the strip along the edges is that resizes the card. */
  private static final int EDGE = 6;

  private static final int ARC = 20;
  private static final int MARGIN = 16;
  private static final String CLOSE_KEY = "close chat";
  static final Dimension MIN_SIZE = new Dimension(280, 220);
  private static final Dimension START_SIZE = new Dimension(380, 480);

  /** What a drag changes: the edges it moves, or the whole card. */
  static final int LEFT = 1;

  static final int RIGHT = 2;
  static final int TOP = 4;
  static final int BOTTOM = 8;
  static final int MOVE = LEFT | RIGHT | TOP | BOTTOM;
  private static final int MODIFIERS =
      InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK;

  /** Where the player left a chat last; none until one was shown. */
  private static final AtomicReference<Rectangle> PLACED = new AtomicReference<>();

  private final transient ComponentAdapter keepInside =
      new ComponentAdapter() {
        @Override
        public void componentResized(final ComponentEvent e) {
          setBounds(keptInside(getBounds(), e.getComponent().getSize()));
        }
      };

  /**
   * The card without its content: the chat goes into the middle while it floats.
   *
   * @param title Named in the card's title bar, eg "Lobby chat".
   * @param dockButton The way back into the column beside the page, at the top right.
   * @param closed Runs when the card was closed, by its button or by Escape.
   */
  CrossplayChatCard(final String title, final Component dockButton, final Runnable closed) {
    super(new BorderLayout(0, 4));
    setOpaque(false);
    setVisible(false);
    setBorder(BorderFactory.createEmptyBorder(EDGE, EDGE + 6, EDGE + 6, EDGE + 6));
    final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 2, 0));
    buttons.setOpaque(false);
    buttons.add(dockButton);
    buttons.add(CrossplayUi.newIconButton(Glyph.CLOSE, "Close chat", closed));
    final JPanel titleBar = new JPanel(new BorderLayout(8, 0));
    titleBar.setOpaque(false);
    titleBar.add(CrossplayUi.newTitle(title), BorderLayout.CENTER);
    titleBar.add(buttons, BorderLayout.EAST);
    titleBar.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    add(titleBar, BorderLayout.NORTH);

    final Dragging moving = new Dragging(MOVE);
    titleBar.addMouseListener(moving);
    titleBar.addMouseMotionListener(moving);
    final Dragging resizing = new Dragging(0);
    addMouseListener(resizing);
    addMouseMotionListener(resizing);

    // Escape is the chat's first, before the screen's that would leave the page
    getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CLOSE_KEY);
    getActionMap().put(CLOSE_KEY, SwingAction.of(CLOSE_KEY, closed));
  }

  /** Shows the card over the window of the root pane, where the player left it last. */
  void showIn(final JRootPane rootPane) {
    final JLayeredPane layers = rootPane.getLayeredPane();
    if (getParent() != layers) {
      layers.add(this, JLayeredPane.PALETTE_LAYER);
      layers.addComponentListener(keepInside);
    }
    final Dimension window = layers.getSize();
    final Rectangle start =
        Optional.ofNullable(PLACED.get())
            .orElseGet(
                () ->
                    new Rectangle(
                        window.width - START_SIZE.width - MARGIN,
                        // below the screen's bar
                        64,
                        START_SIZE.width,
                        START_SIZE.height));
    setBounds(keptInside(start, window));
    layers.moveToFront(this);
    setVisible(true);
    revalidate();
  }

  /** Takes the card out of the window, eg when its screen goes. */
  void removeFromWindow() {
    Optional.ofNullable(getParent())
        .ifPresent(
            parent -> {
              parent.removeComponentListener(keepInside);
              parent.remove(this);
              parent.repaint();
            });
  }

  @Override
  public void setBounds(final int x, final int y, final int width, final int height) {
    super.setBounds(x, y, width, height);
    if (isVisible()) {
      PLACED.set(new Rectangle(x, y, width, height));
    }
  }

  /**
   * Typing in the chat is the chat's: a key without Ctrl, Alt or Meta that the chat does not use
   * goes no further, eg not to the map's keys.
   */
  @Override
  protected boolean processKeyBinding(
      final KeyStroke keyStroke, final KeyEvent e, final int condition, final boolean pressed) {
    return super.processKeyBinding(keyStroke, e, condition, pressed)
        || (condition == WHEN_ANCESTOR_OF_FOCUSED_COMPONENT
            && (e.getModifiersEx() & MODIFIERS) == 0);
  }

  @Override
  protected void paintComponent(final Graphics g) {
    paintCard(g, this);
  }

  /**
   * Paints a chat's rounded card in the page's color with a thin line around it: the chat's own
   * parts have the page's color too.
   */
  static void paintCard(final Graphics g, final Component card) {
    final Graphics2D graphics = (Graphics2D) g.create();
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    graphics.setColor(UIManager.getColor("Panel.background"));
    graphics.fillRoundRect(0, 0, card.getWidth() - 1, card.getHeight() - 1, ARC, ARC);
    graphics.setColor(UIManager.getColor("Component.borderColor"));
    graphics.drawRoundRect(0, 0, card.getWidth() - 1, card.getHeight() - 1, ARC, ARC);
    graphics.dispose();
  }

  /**
   * The card after a drag by some pixels: moved, or resized at the dragged edges down to the
   * smallest size, and always inside the window.
   *
   * @param edges {@link #MOVE}, or the edges that move: {@link #LEFT}, {@link #RIGHT}, {@link
   *     #TOP}, {@link #BOTTOM} combined.
   */
  @VisibleForTesting
  static Rectangle dragged(
      final Rectangle start, final int edges, final Point by, final Dimension window) {
    if (edges == MOVE) {
      return keptInside(
          new Rectangle(start.x + by.x, start.y + by.y, start.width, start.height), window);
    }
    final int right = start.x + start.width;
    final int bottom = start.y + start.height;
    final int newLeft =
        (edges & LEFT) == 0 ? start.x : within(start.x + by.x, 0, right - MIN_SIZE.width);
    final int newRight =
        (edges & RIGHT) == 0 ? right : within(right + by.x, start.x + MIN_SIZE.width, window.width);
    final int newTop =
        (edges & TOP) == 0 ? start.y : within(start.y + by.y, 0, bottom - MIN_SIZE.height);
    final int newBottom =
        (edges & BOTTOM) == 0
            ? bottom
            : within(bottom + by.y, start.y + MIN_SIZE.height, window.height);
    return keptInside(
        new Rectangle(newLeft, newTop, newRight - newLeft, newBottom - newTop), window);
  }

  /** The card no larger than the window and moved into it. */
  @VisibleForTesting
  static Rectangle keptInside(final Rectangle wanted, final Dimension window) {
    final int width = Math.min(wanted.width, window.width);
    final int height = Math.min(wanted.height, window.height);
    return new Rectangle(
        within(wanted.x, 0, window.width - width),
        within(wanted.y, 0, window.height - height),
        width,
        height);
  }

  /** The value between the bounds; the lower one wins if they cross. */
  private static int within(final int value, final int lowest, final int highest) {
    return Math.max(lowest, Math.min(value, highest));
  }

  /** The edges at a point of the card: those within the strip along them. */
  private int edgesAt(final Point point) {
    return (point.x < EDGE ? LEFT : 0)
        | (point.x >= getWidth() - EDGE ? RIGHT : 0)
        | (point.y < EDGE ? TOP : 0)
        | (point.y >= getHeight() - EDGE ? BOTTOM : 0);
  }

  private static Cursor cursorFor(final int edges) {
    return Cursor.getPredefinedCursor(
        switch (edges) {
          case LEFT -> Cursor.W_RESIZE_CURSOR;
          case RIGHT -> Cursor.E_RESIZE_CURSOR;
          case TOP -> Cursor.N_RESIZE_CURSOR;
          case BOTTOM -> Cursor.S_RESIZE_CURSOR;
          case LEFT | TOP -> Cursor.NW_RESIZE_CURSOR;
          case RIGHT | TOP -> Cursor.NE_RESIZE_CURSOR;
          case LEFT | BOTTOM -> Cursor.SW_RESIZE_CURSOR;
          case RIGHT | BOTTOM -> Cursor.SE_RESIZE_CURSOR;
          default -> Cursor.DEFAULT_CURSOR;
        });
  }

  /** A drag of the title bar moves the card, one of an edge resizes it. */
  private final class Dragging extends MouseAdapter {
    /** {@link #MOVE} for the title bar; 0 for the card, whose edges depend on the point. */
    private final int fixedEdges;

    private int edges;
    private Point pressedAt = new Point();
    private Rectangle start = new Rectangle();

    Dragging(final int fixedEdges) {
      this.fixedEdges = fixedEdges;
    }

    @Override
    public void mouseMoved(final MouseEvent e) {
      if (fixedEdges == 0) {
        setCursor(cursorFor(edgesAt(e.getPoint())));
      }
    }

    @Override
    public void mousePressed(final MouseEvent e) {
      edges = fixedEdges == 0 ? edgesAt(e.getPoint()) : fixedEdges;
      pressedAt = e.getLocationOnScreen();
      start = getBounds();
      if (getParent() instanceof JLayeredPane layers) {
        layers.moveToFront(CrossplayChatCard.this);
      }
    }

    @Override
    public void mouseDragged(final MouseEvent e) {
      if (edges == 0 || getParent() == null) {
        return;
      }
      final Point now = e.getLocationOnScreen();
      setBounds(
          dragged(
              start,
              edges,
              new Point(now.x - pressedAt.x, now.y - pressedAt.y),
              getParent().getSize()));
      revalidate();
    }
  }
}
