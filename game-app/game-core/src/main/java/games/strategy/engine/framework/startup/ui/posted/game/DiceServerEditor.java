package games.strategy.engine.framework.startup.ui.posted.game;

import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.INVALID;
import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.VALID;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.data.properties.GameProperties;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.random.IRemoteDiceServer;
import games.strategy.engine.random.MartiDiceRoller;
import games.strategy.engine.random.PbemDiceRoller;
import games.strategy.triplea.UrlConstants;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.triplea.awt.OpenFileUtility;
import org.triplea.domain.data.PlayerEmailValidation;
import org.triplea.swing.DocumentListenerBuilder;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JTextFieldBuilder;

/**
 * The card to configure the dice server of the game: both players' addresses, Register and Test
 * server. An address shows as wrong only after the player edited it.
 */
public class DiceServerEditor extends FormCard {
  public static final URI PRODUCTION_URI = URI.create("https://dice.triplea-game.org");

  private static final long serialVersionUID = -451810815037661114L;
  public static final int ADDRESS_FIELD_MAX_LENGTH = 512;
  private static final String INVALID_ADDRESS = "Enter a valid email address";
  private final JButton registerButton =
      new JButtonBuilder("Register")
          .actionListener(() -> OpenFileUtility.openUrl(this, UrlConstants.MARTI_REGISTRATION))
          .toolTip(
              "<html>Opens email registration page to register with MARTI dice-roller.<br>"
                  + "Needs to be done once before MARTI dice server can be used.</html>")
          .build();
  private final JButton testDiceButton = new JButton("Test server");
  private final JTextField toAddress =
      JTextFieldBuilder.builder().maxLength(ADDRESS_FIELD_MAX_LENGTH).columns(20).build();
  private final JTextField ccAddress =
      JTextFieldBuilder.builder().maxLength(ADDRESS_FIELD_MAX_LENGTH).columns(20).build();
  private final FormRow toRow = new FormRow("Your email", toAddress, "", INVALID_ADDRESS);
  // the dice server mails a second address only, not a list
  private final FormRow ccRow =
      new FormRow(
          "Other player's email",
          ccAddress,
          "One address. Register both once before your first game.",
          INVALID_ADDRESS);
  private final Runnable readyCallback;

  /** Both addresses on one line, for a game whose dice server is set up already, eg a save. */
  private final JLabel summary = new JLabel();

  private final JPanel folded = new JPanel(new BorderLayout(8, 0));

  /** What the card shows unfolded: the line about the dice server, addresses and buttons. */
  private final List<JComponent> form = new ArrayList<>();

  public DiceServerEditor(final Runnable readyCallback) {
    super("Dice server");
    this.readyCallback = readyCallback;
    form.add(
        addLine("Rolls the dice and mails every roll to both of you, so each can check them."));

    // the addresses are the players': never read as HTML
    summary.putClientProperty("html.disable", Boolean.TRUE);
    final JButton change = new JButton("Change");
    LookAndFeel.setBorderlessButtonStyle(change);
    change.setToolTipText("Change the addresses, register them or test the dice server");
    change.addActionListener(e -> unfold());
    folded.setOpaque(false);
    folded.add(summary, BorderLayout.CENTER);
    folded.add(change, BorderLayout.EAST);
    addRow(folded);

    // Show the dice server URI only if it is set to a non-default value.
    if (!ClientSetting.diceRollerUri
        .getValueOrThrow()
        .equals(ClientSetting.diceRollerUri.getDefaultValue().orElseThrow())) {
      final FormRow server =
          new FormRow(
              "Dice server",
              new JLabel(ClientSetting.diceRollerUri.getValueOrThrow().toString()),
              "");
      addRow(server);
      form.add(server);
    }
    addRow(toRow);
    addRow(ccRow);

    testDiceButton.addActionListener(
        e -> {
          final PbemDiceRoller random = new PbemDiceRoller(newDiceServer());
          random.test();
        });
    form.add(toRow);
    form.add(ccRow);
    form.add(addButtons(registerButton, testDiceButton));
    unfold();

    new DocumentListenerBuilder(this::checkFieldsAndNotify).attachTo(toAddress, ccAddress);
  }

  /** Shows the addresses to edit and the buttons. */
  private void unfold() {
    folded.setVisible(false);
    form.forEach(part -> part.setVisible(true));
    revalidate();
  }

  /** Shows both addresses on one line with Change, eg of a game whose dice server is set up. */
  private void fold() {
    summary.setText("Mails every roll to " + toAddress.getText() + " and " + ccAddress.getText());
    summary.setToolTipText(summary.getText());
    form.forEach(part -> part.setVisible(false));
    folded.setVisible(true);
    revalidate();
  }

  @VisibleForTesting
  boolean isFolded() {
    return folded.isVisible();
  }

  private void checkFieldsAndNotify() {
    areFieldsValid();
    readyCallback.run();
  }

  public boolean areFieldsValid() {
    final boolean toValid =
        !toAddress.getText().isEmpty() && PlayerEmailValidation.isValid(toAddress.getText());
    final boolean ccValid =
        !ccAddress.getText().isEmpty() && PlayerEmailValidation.isValid(ccAddress.getText());

    final boolean allValid = toValid && ccValid;
    testDiceButton.setEnabled(allValid);
    testDiceButton.setToolTipText(
        allValid ? "Send a verified dice roll test email" : "First enter both email addresses");

    SwingUtilities.invokeLater(
        () -> {
          toRow.showValidity(toValid ? VALID : INVALID);
          ccRow.showValidity(ccValid ? VALID : INVALID);
        });
    return allValid;
  }

  public void applyToGameProperties(final GameProperties properties) {
    properties.set(IRemoteDiceServer.EMAIL_1, toAddress.getText());
    properties.set(IRemoteDiceServer.EMAIL_2, ccAddress.getText());
  }

  /** Shows the game's addresses: on one line when both are set up, else to enter them. */
  public void populateFromGameProperties(final GameProperties properties) {
    toAddress.setText(properties.get(IRemoteDiceServer.EMAIL_1, ""));
    ccAddress.setText(properties.get(IRemoteDiceServer.EMAIL_2, ""));
    if (areFieldsValid()) {
      fold();
    } else {
      unfold();
    }
  }

  public IRemoteDiceServer newDiceServer() {
    return MartiDiceRoller.builder()
        .diceRollerUri(ClientSetting.diceRollerUri.getValueOrThrow())
        .toAddress(toAddress.getText())
        .ccAddress(ccAddress.getText())
        .build();
  }
}
