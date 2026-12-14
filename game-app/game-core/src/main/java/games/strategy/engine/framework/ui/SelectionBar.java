package games.strategy.engine.framework.ui;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.Serial;
import java.util.List;
import java.util.function.IntFunction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * The slim bar above a list where the player selects several entries, eg the maps of the map
 * browser or the saved games: while one entry at most is selected a hint how to select several,
 * else their number, the actions for all of them (the first in the primary style) and Clear.
 */
public final class SelectionBar extends JPanel {
  @Serial private static final long serialVersionUID = 2304416316520617263L;

  private final JLabel text = new JLabel();
  private final String hint;
  private final transient IntFunction<String> selectedText;
  private final JButton clear;
  private final List<JButton> actions;
  private final int height;

  /**
   * @param hint how to select several, eg "Ctrl- or Shift-click to select several maps"
   * @param selectedText the number of selected entries in words, eg "3 selected"
   * @param clear selects one entry only again
   * @param actions for all selected entries, eg "Install selected"
   */
  public SelectionBar(
      final String hint,
      final IntFunction<String> selectedText,
      final JButton clear,
      final JButton... actions) {
    super(new FlowLayout(FlowLayout.LEFT, 12, 0));
    this.hint = hint;
    this.selectedText = selectedText;
    this.clear = clear;
    this.actions = List.of(actions);
    setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, LookAndFeel.getSeparatorColor()),
            BorderFactory.createEmptyBorder(6, 20, 6, 20)));
    add(text);
    this.actions.stream().findFirst().ifPresent(LookAndFeel::setPrimaryButtonStyle);
    this.actions.forEach(this::add);
    LookAndFeel.setBorderlessButtonStyle(clear);
    clear.setForeground(LookAndFeel.getAccentColor());
    add(clear);
    showSelected(2);
    // as high with the buttons as with the hint only: the list below does not jump
    height = getPreferredSize().height;
    showSelected(0);
  }

  @Override
  public Dimension getPreferredSize() {
    final Dimension size = super.getPreferredSize();
    return new Dimension(size.width, Math.max(size.height, height));
  }

  /**
   * With several entries selected their number, the actions and Clear; else the hint how to select
   * several. An action that does not apply to the selection may be hidden after this.
   */
  public void showSelected(final int selectedCount) {
    final boolean several = selectedCount > 1;
    text.setText(several ? selectedText.apply(selectedCount) : hint);
    text.setForeground(several ? null : LookAndFeel.getSecondaryTextColor());
    actions.forEach(action -> action.setVisible(several));
    clear.setVisible(several);
  }
}
