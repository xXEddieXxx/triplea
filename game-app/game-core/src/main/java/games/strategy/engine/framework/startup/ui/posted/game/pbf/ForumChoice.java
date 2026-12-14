package games.strategy.engine.framework.startup.ui.posted.game.pbf;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.posted.game.pbf.NodeBbForum;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.io.Serial;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

/**
 * The choice of the forum to play on, eg on the Play by forum page and the setup of a game by
 * forum: a card per forum side by side, with its name, a line about it and whether the player is
 * signed in there; the chosen one outlined and tinted in the accent color. Tab reaches the cards,
 * Space chooses one.
 */
public final class ForumChoice extends JPanel {
  @Serial private static final long serialVersionUID = 4529071185232347715L;

  private static final int ARC = 12;
  private static final int GAP = 8;

  private final transient Map<NodeBbForum, Card> cards = new LinkedHashMap<>();

  /**
   * @param forums the forums to choose from, eg {@link NodeBbForum#ALL}
   * @param chosen the forum chosen first
   * @param onChoose told of the player's choice of another forum, not of {@link #setChosen}
   */
  public ForumChoice(
      final List<NodeBbForum> forums,
      final NodeBbForum chosen,
      final Consumer<NodeBbForum> onChoose) {
    this(forums, chosen, onChoose, Lines.ALL);
  }

  private ForumChoice(
      final List<NodeBbForum> forums,
      final NodeBbForum chosen,
      final Consumer<NodeBbForum> onChoose,
      final Lines lines) {
    super(new GridLayout(1, forums.size(), GAP, 0));
    setOpaque(false);
    final ButtonGroup group = new ButtonGroup();
    for (final NodeBbForum forum : forums) {
      final Card card = new Card(forum, lines);
      card.addActionListener(e -> onChoose.accept(forum));
      group.add(card);
      cards.put(forum, card);
      add(card);
    }
    setChosen(chosen);
  }

  /**
   * The choice as small cards of one line each, the forum's name, eg in a form that says the
   * sign-in on a line of its own; what the forum is shows as the card's tool tip.
   */
  public static ForumChoice newCompact(
      final List<NodeBbForum> forums,
      final NodeBbForum chosen,
      final Consumer<NodeBbForum> onChoose) {
    return new ForumChoice(forums, chosen, onChoose, Lines.NAME_ONLY);
  }

  /** What a forum's card shows: its name, what it is and the sign-in, or only the name. */
  private enum Lines {
    ALL,
    NAME_ONLY
  }

  /** Shows the forum as chosen, eg one a save names, without telling the listener. */
  public void setChosen(final NodeBbForum forum) {
    final Card card = cards.get(forum);
    if (card != null) {
      card.setSelected(true);
    }
  }

  /** Shows whether the player is signed in on the forum, eg "Signed in as Ann". */
  public void setStatus(final NodeBbForum forum, final String status) {
    final Card card = cards.get(forum);
    if (card != null) {
      card.status.setText(status);
      card.getAccessibleContext().setAccessibleDescription(forum.about() + ". " + status);
    }
  }

  /** A forum's card: a toggle that paints itself as a card, with its three lines on it. */
  private static final class Card extends JToggleButton {
    @Serial private static final long serialVersionUID = 1L;

    private final JLabel status = newLine("");

    private Card(final NodeBbForum forum, final Lines lines) {
      // found by the forum's name, eg in tests; the label is what shows
      setName(forum.name());
      setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
      setContentAreaFilled(false);
      setBorderPainted(false);
      setFocusPainted(false);
      final int padding = lines == Lines.ALL ? GAP + 2 : GAP / 2 + 2;
      setBorder(BorderFactory.createEmptyBorder(padding, GAP + 4, padding, GAP + 4));
      final JLabel title = new JLabel(forum.label());
      title.setFont(title.getFont().deriveFont(Font.BOLD));
      if (lines == Lines.NAME_ONLY) {
        setToolTipText(forum.about());
      }
      final List<JLabel> shown =
          lines == Lines.ALL ? List.of(title, newLine(forum.about()), status) : List.of(title);
      for (final JLabel line : shown) {
        line.setAlignmentX(Component.LEFT_ALIGNMENT);
        // never read as HTML: the status names a player of the forum
        line.putClientProperty("html.disable", Boolean.TRUE);
        add(line);
      }
      getAccessibleContext().setAccessibleName(forum.label());
      getAccessibleContext().setAccessibleDescription(forum.about());
      addChangeListener(e -> repaint());
      addFocusListener(
          new FocusAdapter() {
            @Override
            public void focusGained(final FocusEvent e) {
              repaint();
            }

            @Override
            public void focusLost(final FocusEvent e) {
              repaint();
            }
          });
    }

    private static JLabel newLine(final String text) {
      final JLabel line = new JLabel(text);
      line.setForeground(LookAndFeel.getSecondaryTextColor());
      return line;
    }

    @Override
    protected void paintComponent(final Graphics graphics) {
      final Graphics2D g = (Graphics2D) graphics.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        final Color accent = LookAndFeel.getAccentColor();
        final boolean chosen = isSelected();
        if (chosen || getModel().isRollover()) {
          g.setColor(withAlpha(accent, chosen ? 40 : 16));
          g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, ARC, ARC);
        }
        final boolean marked = chosen || isFocusOwner();
        g.setColor(marked ? accent : LookAndFeel.getSeparatorColor());
        g.setStroke(new BasicStroke(chosen ? 2f : 1f));
        g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, ARC, ARC);
      } finally {
        g.dispose();
      }
      super.paintComponent(graphics);
    }

    private static Color withAlpha(final Color color, final int alpha) {
      return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }
  }
}
