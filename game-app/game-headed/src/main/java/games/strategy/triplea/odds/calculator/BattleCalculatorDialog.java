package games.strategy.triplea.odds.calculator;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.triplea.ui.TripleAFrame;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import org.triplea.swing.WindowAdapterFactory;
import org.triplea.swing.key.binding.KeyCode;
import org.triplea.swing.key.binding.SwingKeyBinding;

/**
 * A dialog that allows the user to set up an arbitrary battle and calculate the attacker's odds of
 * successfully winning the battle. Also known as the Battle Calculator.
 */
public class BattleCalculatorDialog extends JDialog {
  private static final long serialVersionUID = -7625420355087851930L;
  private static final List<BattleCalculatorDialog> instances = new ArrayList<>();
  private final BattleCalculatorPanel panel;

  BattleCalculatorDialog(final BattleCalculatorPanel panel, final JFrame parent) {
    super(parent, "Battle Calculator");
    this.panel = panel;
    getContentPane().setLayout(new BorderLayout());
    getContentPane().add(panel, BorderLayout.CENTER);
    pack();
  }

  /**
   * Shows the Odds Calculator dialog and initializes it using the current state of the specified
   * territory.
   */
  public static void show(
      final TripleAFrame taFrame, @Nullable final Territory territory, final GameData data) {
    open(taFrame, territory, data);
  }

  private static BattleCalculatorDialog open(
      final TripleAFrame taFrame, @Nullable final Territory territory, final GameData data) {
    // Note: The data param may not be the same as taFrame.getGame().getData() as GameData gets
    // cloned when showing history with a different History instance that doesn't correspond to
    // what's shown.
    final BattleCalculatorPanel panel =
        new BattleCalculatorPanel(data, taFrame.getUiContext(), territory);
    final BattleCalculatorDialog dialog = new BattleCalculatorDialog(panel, taFrame);
    dialog.pack();
    // the newest dialog at once, not only once the window system activates it
    instances.add(dialog);

    dialog.addWindowListener(
        WindowAdapterFactory.activatedAndClosed(
            () -> {
              instances.remove(dialog);
              instances.add(dialog);
            },
            () -> {
              if (taFrame.getUiContext() != null && !taFrame.getUiContext().isShutDown()) {
                taFrame.getUiContext().removeShutdownWindow(dialog);
              }
            }));

    dialog.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            final Dimension size = dialog.getSize();
            size.width = Math.min(size.width, taFrame.getWidth() - 50);
            size.height = Math.min(size.height, taFrame.getHeight() - 50);
            dialog.setSize(size);
          }
        });

    taFrame.getTerritoryDetailPanel().addBattleCalculatorKeyBindings(dialog);
    // close when hitting the escape key
    SwingKeyBinding.addKeyBinding(
        dialog,
        KeyCode.ESCAPE,
        () -> {
          dialog.setVisible(false);
          dialog.dispose();
        });
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    // tools open in the middle of the game window
    dialog.setLocationRelativeTo(taFrame);
    dialog.setVisible(true);
    // On some desktop environments, there is an odd behaviour: The new battle calculator dialog is
    // not put at the front if the last user-interaction was to move the window of an already
    // existing battle calculator dialog.  Oddly enough, calling toFront() directly here (before or
    // after setVisible(true)) has no effect either, but delaying the call to the end of the queue
    // of the Event Dispatch Thread solves the issue (though you can see the new dialog in the
    // background for a blink of an eye).
    // Tested with Cinnamon Desktop 4.8.5.
    SwingUtilities.invokeLater(dialog::toFront);
    taFrame.getUiContext().addShutdownWindow(dialog);
    return dialog;
  }

  /**
   * Adds the attacking units in {@code territory} to the newest battle calculator; with none open,
   * opens one for the territory first, which already holds its attackers if there are any.
   */
  public static void addAttackers(
      final TripleAFrame taFrame, @Nullable final Territory territory, final GameData data) {
    addUnits(
        taFrame,
        territory,
        data,
        BattleCalculatorPanel::hasAttackingUnits,
        panel -> panel.addAttackersFrom(territory),
        "attack");
  }

  /**
   * Adds the defending units in {@code territory} to the newest battle calculator; with none open,
   * opens one for the territory first, which already holds its defenders if there are any.
   */
  public static void addDefenders(
      final TripleAFrame taFrame, @Nullable final Territory territory, final GameData data) {
    addUnits(
        taFrame,
        territory,
        data,
        BattleCalculatorPanel::hasDefendingUnits,
        panel -> panel.addDefendersFrom(territory),
        "defend");
  }

  private static void addUnits(
      final TripleAFrame taFrame,
      @Nullable final Territory territory,
      final GameData data,
      final Predicate<BattleCalculatorPanel> sideHasUnits,
      final Predicate<BattleCalculatorPanel> addUnits,
      final String role) {
    if (territory == null) {
      return;
    }
    final boolean opened = instances.isEmpty();
    final BattleCalculatorDialog dialog =
        opened ? open(taFrame, territory, data) : instances.getLast();
    // a calculator opened for the territory has loaded its units already: do not add them twice
    final boolean added =
        (opened && sideHasUnits.test(dialog.panel)) || addUnits.test(dialog.panel);
    dialog.pack();
    if (!added) {
      JOptionPane.showMessageDialog(
          dialog,
          "No units in " + territory.getName() + " can " + role + " in this battle.",
          "Battle calculator",
          JOptionPane.INFORMATION_MESSAGE);
    }
  }

  @Override
  public void dispose() {
    disposeInstance(this);
    super.dispose();
  }

  private static synchronized void disposeInstance(BattleCalculatorDialog currentDialog) {
    instances.remove(currentDialog);
  }
}
