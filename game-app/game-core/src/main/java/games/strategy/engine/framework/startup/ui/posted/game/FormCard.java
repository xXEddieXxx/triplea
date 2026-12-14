package games.strategy.engine.framework.startup.ui.posted.game;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * A card of a form, eg the email settings: a small heading in capitals, then what is added, 8 px
 * apart (12 below the heading), the buttons at the right. A hidden row takes no room.
 */
public class FormCard extends JPanel {
  private static final long serialVersionUID = 1L;

  private int row;
  private boolean hasRows;

  public FormCard(final String heading) {
    super(new GridBagLayout());
    LookAndFeel.setCardStyle(this);
    setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
    place(LookAndFeel.newSectionLabel(heading), 0);
  }

  /**
   * A line in the secondary text color below the heading, eg what the card is for.
   *
   * @return the line, eg to hide it
   */
  public JLabel addLine(final String text) {
    final JLabel line = new JLabel(text);
    line.setForeground(LookAndFeel.getSecondaryTextColor());
    place(line, 4);
    return line;
  }

  /** Adds a row, eg a {@link FormRow}, across the card's width. */
  public void addRow(final JComponent component) {
    place(component, hasRows ? 8 : 12);
    hasRows = true;
  }

  /**
   * Adds the card's buttons in a row at its right, eg "Send test email".
   *
   * @return the row, eg to hide it
   */
  public JComponent addButtons(final JComponent... buttons) {
    final JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    panel.setOpaque(false);
    for (final JComponent button : buttons) {
      panel.add(button);
    }
    place(panel, 12);
    return panel;
  }

  private void place(final JComponent component, final int top) {
    add(
        component,
        new GridBagConstraintsBuilder(0, row++)
            .weightX(1.0)
            .anchor(GridBagConstraintsAnchor.WEST)
            .fill(GridBagConstraintsFill.HORIZONTAL)
            .insets(top, 0, 0, 0)
            .build());
  }

  /**
   * Stacks cards in a column, 16 px apart, each as wide as the widest; for a page that scrolls when
   * the window is small.
   */
  public static JPanel newColumn(final JComponent... cards) {
    final JPanel column = new JPanel(new GridBagLayout());
    column.setOpaque(false);
    for (int i = 0; i < cards.length; i++) {
      column.add(
          cards[i],
          new GridBagConstraintsBuilder(0, i)
              .weightX(1.0)
              .anchor(GridBagConstraintsAnchor.NORTHWEST)
              .fill(GridBagConstraintsFill.HORIZONTAL)
              .insets(i == 0 ? 0 : 16, 0, 0, 0)
              .build());
    }
    return column;
  }
}
