package games.strategy.engine.framework.startup.ui.posted.game;

import com.formdev.flatlaf.FlatClientProperties;
import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GridBagLayout;
import java.awt.event.InputEvent;
import java.awt.event.InputMethodEvent;
import java.util.Optional;
import javax.annotation.Nullable;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import org.triplea.swing.WrappingText;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * A field of a form on a {@link FormCard}: its label in a column of one width on every card, the
 * field, and under it a hint in the secondary text color or, once the player edited the field, what
 * is wrong with it, the field outlined as an error. A form the player has not touched shows no
 * errors.
 */
public final class FormRow extends JPanel {
  private static final long serialVersionUID = 1L;
  private static final int LABEL_WIDTH = 168;

  private final JComponent field;
  private String hint;
  private String error;
  // wraps: a long hint, eg the forum's sign-in, never widens the form
  private final WrappingText message = new WrappingText();
  private boolean edited;

  /**
   * Creates a row.
   *
   * @param label the field's name; empty for eg a check box in line with the fields
   * @param hint shown under the field while there is no error to show; may be empty
   * @param error shown under the field when it is not valid after the player edited it
   */
  public FormRow(
      final String label, final JComponent field, final String hint, final String error) {
    this(label, field, field, hint, error);
  }

  /**
   * Creates a row whose field is more than what the player types into, eg a text field with a
   * choice and buttons beside it.
   *
   * @param content what the row shows right of its label
   * @param field the part of the content the player edits, outlined when it is wrong
   */
  public FormRow(
      final String label,
      final JComponent content,
      final JComponent field,
      final String hint,
      final String error) {
    super(new GridBagLayout());
    setOpaque(false);
    this.field = field;
    this.hint = hint;
    this.error = error;
    final JLabel name = new JLabel(label);
    name.setLabelFor(field);
    name.setPreferredSize(
        new Dimension(
            Math.max(LABEL_WIDTH, name.getPreferredSize().width + 8),
            name.getPreferredSize().height));
    add(name, new GridBagConstraintsBuilder(0, 0).anchor(GridBagConstraintsAnchor.WEST).build());
    add(
        content,
        new GridBagConstraintsBuilder(1, 0)
            .weightX(1.0)
            .anchor(GridBagConstraintsAnchor.WEST)
            .fill(GridBagConstraintsFill.HORIZONTAL)
            .build());
    add(
        message,
        new GridBagConstraintsBuilder(1, 1)
            .weightX(1.0)
            .anchor(GridBagConstraintsAnchor.WEST)
            .fill(GridBagConstraintsFill.HORIZONTAL)
            .insets(4, 2, 0, 0)
            .build());
    if (field instanceof JTextComponent textComponent) {
      textComponent.getDocument().addDocumentListener(new EditListener(textComponent));
    }
    showValidity(Validity.VALID);
  }

  /** A row with a field that is always valid, eg a check box, and a hint or none. */
  public FormRow(final String label, final JComponent field, final String hint) {
    this(label, field, hint, "");
  }

  /**
   * Changes the hint and the error, eg of a field whose meaning a choice beside it changes; they
   * show with the next {@link #showValidity}.
   */
  public void setMessages(final String hint, final String error) {
    this.hint = hint;
    this.error = error;
  }

  /** Whether the field's value is valid. */
  public enum Validity {
    VALID,
    INVALID
  }

  /** Shows the hint, or the error if the field is not valid and the player edited it. */
  public void showValidity(final Validity validity) {
    final boolean wrong = edited && validity == Validity.INVALID;
    final String text = wrong ? error : hint;
    message.setText(text);
    message.setForeground(wrong ? errorColor() : LookAndFeel.getSecondaryTextColor());
    message.setVisible(!text.isEmpty());
    field.putClientProperty(
        FlatClientProperties.OUTLINE, wrong ? FlatClientProperties.OUTLINE_ERROR : null);
    field.getAccessibleContext().setAccessibleDescription(text);
  }

  private static Color errorColor() {
    return Optional.ofNullable(UIManager.getColor("Component.error.focusedBorderColor"))
        .orElse(Color.RED);
  }

  @VisibleForTesting
  void markEdited() {
    edited = true;
  }

  @VisibleForTesting
  WrappingText getMessage() {
    return message;
  }

  /**
   * Whether a change of the field's text is the player's: it happened while handling the player's
   * keys or mouse in the field, not eg a loaded value set while the field has the focus.
   */
  @VisibleForTesting
  static boolean isPlayersInput(final @Nullable AWTEvent current, final JComponent field) {
    return (current instanceof InputEvent || current instanceof InputMethodEvent)
        && current.getSource() == field;
  }

  /**
   * A change of the player's marks the field edited; any other value, eg of a loaded game, replaces
   * what the player typed, so the field is untouched again and shows its hint.
   */
  private final class EditListener implements DocumentListener {
    private final JTextComponent textComponent;

    private EditListener(final JTextComponent textComponent) {
      this.textComponent = textComponent;
    }

    @Override
    public void insertUpdate(final DocumentEvent e) {
      changed();
    }

    @Override
    public void removeUpdate(final DocumentEvent e) {
      changed();
    }

    @Override
    public void changedUpdate(final DocumentEvent e) {
      changed();
    }

    private void changed() {
      if (isPlayersInput(EventQueue.getCurrentEvent(), textComponent)) {
        markEdited();
      } else if (edited) {
        edited = false;
        // not edited, the row shows its hint whatever the new value is
        showValidity(Validity.VALID);
      }
    }
  }
}
