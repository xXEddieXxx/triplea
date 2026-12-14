package games.strategy.triplea.ui.menubar.help;

import games.strategy.ui.Util;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import lombok.experimental.UtilityClass;
import org.triplea.swing.SwingAction;
import org.triplea.swing.WindowAdapterFactory;

@UtilityClass
class InformationDialog {
  /**
   * A window of the game window, in its middle, with the component and OK; never larger than most
   * of the screen, eg the unit help of a map with many units, which is many screens high.
   */
  static JDialog createDialog(
      final Component parent, final JComponent component, final String title) {
    final Window owner =
        parent instanceof Window window ? window : SwingUtilities.getWindowAncestor(parent);
    final JDialog dialog = new JDialog(owner, title);
    dialog.add(component, BorderLayout.CENTER);
    final JPanel buttons = new JPanel();
    final JButton button =
        new JButton(
            SwingAction.of(
                "OK",
                event -> {
                  dialog.setVisible(false);
                  dialog.removeAll();
                  dialog.dispose();
                }));
    buttons.add(button);
    dialog.getRootPane().setDefaultButton(button);
    dialog.add(buttons, BorderLayout.SOUTH);
    dialog.pack();
    Util.fitOnScreen(dialog);
    dialog.setLocationRelativeTo(owner);
    dialog.addWindowListener(WindowAdapterFactory.openedAndClosing(button::requestFocus, null));
    return dialog;
  }
}
