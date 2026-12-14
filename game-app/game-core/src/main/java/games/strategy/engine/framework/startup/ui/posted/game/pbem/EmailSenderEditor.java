package games.strategy.engine.framework.startup.ui.posted.game.pbem;

import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.INVALID;
import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.VALID;

import games.strategy.engine.data.properties.GameProperties;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.ui.posted.game.FormCard;
import games.strategy.engine.framework.startup.ui.posted.game.FormRow;
import games.strategy.engine.framework.startup.ui.posted.game.HelpTexts;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.triplea.http.client.lobby.LobbyConstants;
import org.triplea.java.ViewModelListener;
import org.triplea.swing.DocumentListenerBuilder;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JCheckBoxBuilder;
import org.triplea.swing.JComboBoxBuilder;
import org.triplea.swing.JTextFieldBuilder;
import org.triplea.swing.jpanel.JPanelBuilder;

/**
 * An editor for modifying email senders, as cards: "Email" (the provider at the top, the account,
 * Send test email), "Subject and recipients" and "Turn summary options"; the last two show only
 * while a provider is chosen. A field shows as wrong only after the player edited it.
 */
public class EmailSenderEditor implements ViewModelListener<EmailSenderEditorViewModel> {

  private static final int FIELD_LENGTH = 20;
  // 254 * 4 + 3 = 1019 Three max length emails with 3 spaces to separate.
  public static final int TO_ADDRESS_MAX_LENGTH = 1019;
  private final EmailSenderEditorViewModel viewModel = new EmailSenderEditorViewModel(this);

  private boolean syncToModel;

  private final JComboBox<String> emailProviderSelectionBox =
      JComboBoxBuilder.builder()
          .items(EmailSenderEditorViewModel.getProviderOptions())
          .selectedItem(viewModel.getSelectedProvider())
          .itemSelectedAction(
              provider -> {
                if (syncToModel) {
                  viewModel.setSelectedProvider(provider);
                }
              })
          .build();

  private final FormCard emailCard = new FormCard("Email");
  private final FormCard recipientsCard = new FormCard("Subject and recipients");
  private final FormCard optionsCard = new FormCard("Turn summary options");
  private final JPanel contents = FormCard.newColumn(emailCard, recipientsCard, optionsCard);

  private final JButton helpButton =
      new JButtonBuilder("Help")
          .actionListener(
              () ->
                  JOptionPane.showMessageDialog(
                      contents,
                      new JLabel(viewModel.getEmailHelpText()),
                      "Play By Email Help",
                      JOptionPane.INFORMATION_MESSAGE))
          .toolTip("How to set up the chosen provider")
          .build();

  private final JTextField smtpServerField =
      JTextFieldBuilder.builder()
          .text(viewModel.getSmtpServer())
          .textListener(
              server -> {
                if (syncToModel) {
                  viewModel.setSmtpServer(server);
                }
              })
          .columns(FIELD_LENGTH)
          .build();
  private final FormRow smtpServerRow =
      new FormRow("SMTP server", smtpServerField, "", "Enter the server's name");

  private final JTextField smtpPortField =
      JTextFieldBuilder.builder()
          .text(viewModel.getSmtpPort())
          .textListener(
              smtpPort -> {
                if (syncToModel) {
                  viewModel.setSmtpPort(smtpPort);
                }
              })
          .columns(FIELD_LENGTH)
          .build();
  private final FormRow smtpPortRow =
      new FormRow("Port", smtpPortField, "", "Enter a port number, eg 587");

  private final JCheckBox useTlsCheckBox =
      new JCheckBoxBuilder("Use TLS encryption")
          .selected(viewModel.isUseTls())
          .actionListener(
              useTls -> {
                if (syncToModel) {
                  viewModel.setUseTls(useTls);
                }
              })
          .build();
  private final FormRow useTlsRow = new FormRow("", useTlsCheckBox, "");

  private final JTextField subjectField =
      JTextFieldBuilder.builder()
          .text(viewModel.getSubject())
          .textListener(
              subject -> {
                if (syncToModel) {
                  viewModel.setSubject(subject);
                }
              })
          .columns(FIELD_LENGTH)
          .build();
  private final FormRow subjectRow =
      new FormRow(
          "Subject",
          subjectField,
          "Starts the subject of every turn email, eg the game's name",
          "Enter a subject");

  private final JTextField toAddressField =
      JTextFieldBuilder.builder()
          .text(viewModel.getToAddress())
          .maxLength(TO_ADDRESS_MAX_LENGTH)
          .textListener(
              toAddress -> {
                if (syncToModel) {
                  viewModel.setToAddress(toAddress);
                }
              })
          .columns(FIELD_LENGTH)
          .build();
  private final FormRow toAddressRow =
      new FormRow(
          "To",
          toAddressField,
          "The players' addresses, separated by spaces",
          "Enter valid email addresses, separated by spaces");

  private final JTextField userNameField =
      JTextFieldBuilder.builder()
          .maxLength(LobbyConstants.USERNAME_MAX_LENGTH)
          .text(viewModel.getEmailUsername())
          .textListener(
              fieldValue -> {
                if (syncToModel) {
                  viewModel.setEmailUsername(fieldValue);
                }
              })
          .columns(FIELD_LENGTH)
          .build();
  private final FormRow userNameRow =
      new FormRow(
          "Username", userNameField, "Mostly your email address", "Enter your email username");

  private final JPasswordField passwordField =
      new JPasswordField(viewModel.getEmailPassword(), FIELD_LENGTH);
  private final FormRow passwordRow =
      new FormRow("Password", passwordField, "", "Enter your email password");

  private final JCheckBox rememberPassword =
      new JCheckBoxBuilder("Remember password")
          .actionListener(viewModel::setRememberPassword)
          .bind(ClientSetting.rememberEmailPassword)
          .build();
  private final JButton rememberPasswordHelpButton =
      new JButtonBuilder("Help")
          .actionListener(
              button ->
                  JOptionPane.showMessageDialog(
                      button,
                      HelpTexts.rememberPlayByEmailPassword(),
                      "Remember Password",
                      JOptionPane.INFORMATION_MESSAGE))
          .build();
  private final FormRow rememberPasswordRow =
      new FormRow(
          "",
          new JPanelBuilder()
              .boxLayoutHorizontal()
              .add(rememberPassword)
              .addHorizontalStrut(8)
              .add(rememberPasswordHelpButton)
              .build(),
          "");

  private final JCheckBox sendEmailAfterCombatMoveCheckBox =
      new JCheckBoxBuilder("Also send an email after the combat move")
          .selected(viewModel.isSendEmailAfterCombatMove())
          .actionListener(
              sendEmailAfterCombatMove -> {
                if (syncToModel) {
                  viewModel.setSendEmailAfterCombatMove(sendEmailAfterCombatMove);
                }
              })
          .build();

  private final JButton testEmailButton =
      new JButtonBuilder("Send test email")
          .enabled(viewModel.isTestEmailButtonEnabled())
          .actionListener(viewModel::sendTestEmail)
          .toolTip("Sends a test email to the recipients with this account")
          .build();

  public EmailSenderEditor(final Runnable readyCallback) {
    viewModel.setValidatedFieldsChangedListener(readyCallback);
    this.viewModelChanged(viewModel);

    new DocumentListenerBuilder(() -> viewModel.setEmailPassword(passwordField.getPassword()))
        .attachTo(passwordField);
    syncToModel = true;
  }

  JPanel build() {
    toggleFieldVisibility();

    LookAndFeel.setBorderlessButtonStyle(helpButton);
    LookAndFeel.setBorderlessButtonStyle(rememberPasswordHelpButton);
    final JPanel provider = new JPanel(new BorderLayout(8, 0));
    provider.setOpaque(false);
    provider.add(emailProviderSelectionBox, BorderLayout.CENTER);
    provider.add(helpButton, BorderLayout.EAST);
    emailCard.addLine("Emails each turn's summary and save game to the other players.");
    emailCard.addRow(new FormRow("Provider", provider, ""));
    emailCard.addRow(smtpServerRow);
    emailCard.addRow(smtpPortRow);
    emailCard.addRow(useTlsRow);
    emailCard.addRow(userNameRow);
    emailCard.addRow(passwordRow);
    emailCard.addRow(rememberPasswordRow);
    emailCard.addButtons(testEmailButton);

    recipientsCard.addRow(toAddressRow);
    recipientsCard.addRow(subjectRow);

    optionsCard.addRow(new FormRow("", sendEmailAfterCombatMoveCheckBox, ""));
    return contents;
  }

  @Override
  public void viewModelChanged(final EmailSenderEditorViewModel viewModel) {
    syncToModel = false;
    SwingUtilities.invokeLater(
        () -> {
          toggleFieldVisibility();
          emailProviderSelectionBox.setSelectedItem(viewModel.getSelectedProvider());
          smtpServerRow.showValidity(viewModel.isSmtpServerValid() ? VALID : INVALID);
          updateTextFieldIfNeeded(smtpServerField, viewModel.getSmtpServer());

          smtpPortRow.showValidity(viewModel.isSmtpPortValid() ? VALID : INVALID);
          updateTextFieldIfNeeded(smtpPortField, viewModel.getSmtpPort());
          useTlsCheckBox.setSelected(viewModel.isUseTls());

          toAddressRow.showValidity(viewModel.isToAddressValid() ? VALID : INVALID);
          updateTextFieldIfNeeded(toAddressField, viewModel.getToAddress());

          testEmailButton.setEnabled(viewModel.isTestEmailButtonEnabled());

          subjectRow.showValidity(viewModel.isSubjectValid() ? VALID : INVALID);
          updateTextFieldIfNeeded(subjectField, viewModel.getSubject());

          userNameRow.showValidity(viewModel.isUsernameValid() ? VALID : INVALID);
          updateTextFieldIfNeeded(userNameField, viewModel.getEmailUsername());

          passwordRow.showValidity(viewModel.isPasswordValid() ? VALID : INVALID);

          sendEmailAfterCombatMoveCheckBox.setSelected(viewModel.isSendEmailAfterCombatMove());
          syncToModel = true;
        });
  }

  private static void updateTextFieldIfNeeded(
      final JTextField textField, final String incomingValue) {
    // avoid updating fields to the same value; setting field text
    // resets the carat position to the end, very annoying if a user is
    // editing text. Trim the text before comparing as the model will
    // trim email addresses internally, which breaks typing multiple
    // space-separated emails in the To field.
    if (!textField.getText().trim().equals(incomingValue)) {
      textField.setText(incomingValue);
    }
  }

  private void toggleFieldVisibility() {
    smtpServerRow.setVisible(viewModel.showServerOptions());
    smtpPortRow.setVisible(viewModel.showServerOptions());
    useTlsRow.setVisible(viewModel.showServerOptions());
    userNameRow.setVisible(viewModel.showEmailOptions());
    passwordRow.setVisible(viewModel.showEmailOptions());
    rememberPasswordRow.setVisible(viewModel.showEmailOptions());
    testEmailButton.setVisible(viewModel.showEmailOptions());
    recipientsCard.setVisible(viewModel.showEmailOptions());
    optionsCard.setVisible(viewModel.showEmailOptions());
  }

  void populateFromGameProperties(final GameProperties properties) {
    viewModel.populateFromGameProperties(properties);
  }

  void applyToGameProperties(final GameProperties properties) {
    viewModel.applyToGameProperties(properties);
  }

  boolean areFieldsValid() {
    return viewModel.areFieldsValid();
  }

  boolean isForgetPasswordOnShutdown() {
    return viewModel.isForgetPasswordOnShutdown();
  }
}
