package org.triplea.swing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class SwingComponentsTest {
  @DisplayName("Message dialogs show the title as title and the message as message")
  @Test
  void dialogsKeepTitleAndMessageApart() {
    final List<String> shown = new ArrayList<>();
    final SwingComponents.MessageDialogs recorder =
        (parent, message, title, type) -> shown.add(title + " | " + message + " | " + type);
    final JPanel parent = new JPanel();

    SwingComponents.show(
        recorder, parent, "Error Connecting to Host", "Check the port", JOptionPane.ERROR_MESSAGE);
    SwingComponents.newMessageDialog(recorder, parent, "Map installed");

    assertThat(shown)
        .as("the long help text was in the title bar, the window said only the title")
        .containsExactly(
            "Error Connecting to Host | Check the port | " + JOptionPane.ERROR_MESSAGE,
            UIManager.getString("OptionPane.messageDialogTitle")
                + " | Map installed | "
                + JOptionPane.INFORMATION_MESSAGE);
  }

  @DisplayName("A dialog with links shows its title as title and the links as its message")
  @Test
  void dialogWithLinksKeepsItsTitle() {
    final List<Object> shown = new ArrayList<>();
    final SwingComponents.MessageDialogs recorder =
        (parent, message, title, type) -> shown.addAll(List.of(title, message));

    SwingComponents.showDialogWithLinks(
        recorder,
        SwingComponents.DialogWithLinksParams.builder()
            .title("Report Uploaded Successfully")
            .dialogText("See <a href='https://example.org'>the report</a>")
            .build());

    assertThat(shown.get(0))
        .as("the title went into the body before")
        .isEqualTo("Report Uploaded Successfully");
    assertThat(shown.get(1))
        .as("the panel with the clickable text, not its toString() in the title bar")
        .isInstanceOf(JPanel.class);
  }

  @DisplayName(
      "A scroll pane over a plain panel scrolls about two text lines per step, not a pixel")
  @Test
  void scrollPaneScrollsByLines() {
    final JScrollPane scroll = SwingComponents.newJScrollPane(new JPanel());

    assertThat(scroll.getVerticalScrollBar().getUnitIncrement(1))
        .as("Swing's 1 px, and one line, made long pages tedious to scroll; three steps per notch")
        .isEqualTo(40);
  }

  @DisplayName("A scrollable panel scrolls as far per step as a plain one")
  @Test
  void scrollablePanelScrollsAsFar() {
    final JScrollPane scroll = SwingComponents.newJScrollPane(new ScrollableJPanel());

    assertThat(scroll.getVerticalScrollBar().getUnitIncrement(1))
        .as("the settings and other pages scroll as fast as the rest")
        .isEqualTo(40);
  }

  @DisplayName("A table keeps scrolling by its own step, one row")
  @Test
  void scrollableViewKeepsItsStep() {
    final JTable table = new JTable(50, 2);
    final JScrollPane scroll = SwingComponents.newJScrollPane(table);

    assertThat(scroll.getVerticalScrollBar().getUnitIncrement(1))
        .as("a set unit increment would override the table's row height")
        .isEqualTo(table.getRowHeight());
  }
}
