package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.GridLayout;
import java.awt.event.ComponentEvent;
import javax.swing.JButton;
import javax.swing.JPanel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.swing.WrappingText;

final class ActionPanelTest {
  @DisplayName("The phase's title wraps in a narrow side panel instead of being cut")
  @Test
  void titleWraps() {
    final WrappingText title = ActionPanel.newTitle();
    title.setText("Americans Non Combat Move");
    title.setSize(2000, 1000);
    final int oneLine = title.getPreferredSize().height;

    title.setSize(120, 1000);

    assertThat(title.getPreferredSize().height)
        .as("at the side panel's smallest width the title takes a second line")
        .isGreaterThan(oneLine);
    assertThat(title.getFont().isBold()).as("still a heading").isTrue();
  }

  @DisplayName("Short buttons sit side by side")
  @Test
  void shortButtonsSideBySide() {
    final GridLayout layout = layoutOf(new JButton("Buy"), new JButton("Done"));

    assertThat(layout.getColumns()).as("both fit the side panel in one row").isEqualTo(2);
  }

  @DisplayName("Buttons too wide for one row of the side panel go one below the other")
  @Test
  void wideButtonsStacked() {
    final GridLayout layout =
        layoutOf(
            new JButton("Cancel this move now"),
            new JButton("Undo all moves of this turn"),
            new JButton("Done with the moves"));

    assertThat(layout.getColumns())
        .as("cut text is unreadable, a column of buttons is not")
        .isEqualTo(1);
  }

  @DisplayName("Resizing the side panel puts the buttons side by side or one below the other")
  @Test
  void rowFollowsTheSidePanelWidth() {
    final JButton[] buttons = {new JButton("Buy..."), new JButton("Done")};
    final JPanel row = ActionPanel.newButtonRow(buttons);

    row.setSize(60, 40);
    row.dispatchEvent(new ComponentEvent(row, ComponentEvent.COMPONENT_RESIZED));
    final int narrow = ((GridLayout) row.getLayout()).getColumns();
    row.setSize(600, 40);
    row.dispatchEvent(new ComponentEvent(row, ComponentEvent.COMPONENT_RESIZED));

    assertThat(narrow).as("a side panel dragged narrow stacks the buttons").isEqualTo(1);
    assertThat(((GridLayout) row.getLayout()).getColumns())
        .as("a wide side panel puts them side by side again")
        .isEqualTo(2);
  }

  private static GridLayout layoutOf(final JButton... buttons) {
    return (GridLayout) ActionPanel.newButtonRow(buttons).getLayout();
  }
}
