package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.ui.Pill;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Account;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Code;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Features;
import games.strategy.engine.lobby.crossplay.CrossplayClient.NewEmail;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Notifications;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Password;
import games.strategy.engine.lobby.crossplay.CrossplayProfiles.Requests;
import java.awt.BorderLayout;
import java.io.Serial;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import org.triplea.swing.SwingComponents;

/**
 * The player's own account, as the TripleA Mobile app shows it: the confirmed e-mail address or the
 * way to one (a code is mailed to the address and typed in here) and whether open battle decisions
 * are mailed, both only on a server that sends mail; a new password; deleting the account. A new
 * name is not offered: the server takes one only after its moderators ordered it, which the sign-in
 * handles. Passwords go from their fields into the request and are not kept. Reads the account when
 * it is created.
 */
final class CrossplayAccount extends JPanel {
  @Serial private static final long serialVersionUID = -7719204665380172515L;

  private static final int AVATAR_SIZE = 40;

  private final transient CrossplaySession session;
  private final transient CrossplayPlayerIcons icons;
  private final transient Runnable deleted;
  private final transient Requests requests = new Requests();
  private final JScrollPane scroll = SwingComponents.newJScrollPane(new JPanel());

  /** What the server knows of the account and whether it sends mail. */
  private record Details(Features features, Account account) {}

  /**
   * @param deleted Runs on the event thread after the account was deleted: the sign-in is over.
   */
  CrossplayAccount(
      final CrossplaySession session, final CrossplayPlayerIcons icons, final Runnable deleted) {
    super(new BorderLayout());
    this.session = session;
    this.icons = icons;
    this.deleted = deleted;
    requests.message().setBorder(BorderFactory.createEmptyBorder(8, 20, 0, 20));
    add(requests.message(), BorderLayout.NORTH);
    add(scroll, BorderLayout.CENTER);
    requests.ask(
        () ->
            new Details(
                session.call((api, token) -> api.features()),
                session.call(CrossplayClient::account)),
        this::showDetails);
  }

  private void showDetails(final Details details) {
    showColumn(details, newEmailRequest(details));
  }

  /** The address is the account's once the code of the mail was typed in. */
  private void showCodeEntry(final Details details, final String sentTo) {
    showColumn(details, newEmailConfirmation(details, sentTo));
  }

  private void showColumn(final Details details, final List<JComponent> emailStep) {
    final String username = details.account().username();
    final List<JComponent> rows = new ArrayList<>();
    rows.add(
        CrossplayProfiles.newLine(
            new JLabel(icons.avatar(username, AVATAR_SIZE)),
            CrossplayProfiles.newTitle(username, 2)));
    if (details.features().email()) {
      rows.addAll(newEmail(details));
      rows.addAll(emailStep);
    }
    rows.addAll(newPassword());
    rows.add(CrossplayProfiles.newSection("Delete account"));
    rows.add(
        CrossplayProfiles.newLine(
            CrossplayProfiles.newButton("Delete account...", this::confirmDelete)));
    scroll.setViewportView(CrossplayProfiles.newPage(CrossplayProfiles.newColumn(rows)));
  }

  private List<JComponent> newEmail(final Details details) {
    final String email = details.account().email();
    final JCheckBox notify =
        new JCheckBox("Battle decisions by e-mail", details.account().notifyByEmail());
    notify.setEnabled(email != null);
    notify.addActionListener(
        e -> {
          // it shows what the server has: the new state once the server took it
          final boolean wanted = notify.isSelected();
          notify.setSelected(!wanted);
          setNotifications(details, wanted);
        });
    return List.of(
        CrossplayProfiles.newSection("E-mail"),
        email == null
            ? CrossplayProfiles.newText("No e-mail")
            : CrossplayProfiles.newLine(
                CrossplayProfiles.newText(email), Pill.newQuiet("Confirmed")),
        CrossplayProfiles.newNote(
            "With a confirmed e-mail address you can reset a forgotten password."),
        notify,
        CrossplayProfiles.newNote(
            email == null
                ? "Needs a confirmed e-mail address"
                : "One mail when a decision waits an hour (10 minutes without a clock)"));
  }

  private void setNotifications(final Details details, final boolean notifyByEmail) {
    requests.tell(
        () ->
            session.run(
                (api, token) -> api.setNotifications(token, new Notifications(notifyByEmail))),
        () ->
            showDetails(
                new Details(
                    details.features(),
                    new Account(
                        details.account().username(), details.account().email(), notifyByEmail))));
  }

  /** The first step to an address: where to mail the code, and the password, which proves it. */
  private List<JComponent> newEmailRequest(final Details details) {
    final JTextField address = new JTextField(24);
    final JPasswordField password = new JPasswordField(24);
    return List.of(
        newField(
            details.account().email() == null ? "E-mail address" : "New e-mail address", address),
        newField("Current password", password),
        CrossplayProfiles.newLine(
            CrossplayProfiles.newButton(
                "Send code",
                () ->
                    requestEmail(
                        details, address.getText().strip(), new String(password.getPassword()))),
            // the code mailed for a new account, or one asked for before this window closed
            CrossplayProfiles.newButton(
                "I have a code", () -> showCodeEntry(details, "the address you gave"))));
  }

  private void requestEmail(final Details details, final String address, final String password) {
    if (!address.contains("@") || password.isEmpty()) {
      requests.say("Enter the e-mail address and your current password.");
      return;
    }
    requests.tell(
        () -> session.run((api, token) -> api.requestEmail(token, new NewEmail(address, password))),
        () -> showCodeEntry(details, address));
  }

  private List<JComponent> newEmailConfirmation(final Details details, final String sentTo) {
    final JTextField code = new JTextField(8);
    final JButton confirm =
        CrossplayProfiles.newButton("Confirm", () -> confirmEmail(details, code.getText().strip()));
    LookAndFeel.setPrimaryButtonStyle(confirm);
    return List.of(
        CrossplayProfiles.newText("Code sent to " + sentTo),
        newField("6-digit code", code),
        CrossplayProfiles.newLine(
            confirm, CrossplayProfiles.newButton("Cancel", () -> showDetails(details))));
  }

  private void confirmEmail(final Details details, final String code) {
    if (!code.matches("\\d{6}")) {
      requests.say("Enter the 6-digit code of the mail.");
      return;
    }
    requests.ask(
        () -> {
          session.run((api, token) -> api.confirmEmail(token, new Code(code)));
          return session.call(CrossplayClient::account);
        },
        account -> {
          showDetails(new Details(details.features(), account));
          requests.say("E-mail confirmed.");
        });
  }

  private List<JComponent> newPassword() {
    final JPasswordField current = new JPasswordField(24);
    final JPasswordField replacement = new JPasswordField(24);
    return List.of(
        CrossplayProfiles.newSection("Password"),
        newField("Current password", current),
        newField("New password (8+ characters)", replacement),
        CrossplayProfiles.newLine(
            CrossplayProfiles.newButton(
                "Change password", () -> changePassword(current, replacement))));
  }

  private void changePassword(final JPasswordField current, final JPasswordField replacement) {
    final String oldPassword = new String(current.getPassword());
    final String newPassword = new String(replacement.getPassword());
    if (oldPassword.isEmpty() || newPassword.length() < 8) {
      requests.say("Enter your current password and a new one of 8 or more characters.");
      return;
    }
    requests.tell(
        () -> session.changePassword(oldPassword, newPassword),
        () -> {
          current.setText("");
          replacement.setText("");
          requests.say("Password changed. Other devices logged out.");
        });
  }

  /** A field under what it is for, as wide as it needs. */
  private static JComponent newField(final String name, final JTextField field) {
    final JLabel label = new JLabel(name);
    label.setLabelFor(field);
    final JPanel named = new JPanel(new BorderLayout(0, 3));
    named.add(label, BorderLayout.NORTH);
    named.add(CrossplayProfiles.newLine(field), BorderLayout.CENTER);
    return named;
  }

  private void confirmDelete() {
    final JPasswordField password = new JPasswordField(20);
    final Object[] message = {
      "<html><div style='width:320px'>Your account is anonymised, friends and blocks are deleted,"
          + " and your seats become AI. This cannot be undone.</div></html>",
      "Password",
      password
    };
    final Object[] choices = {"Delete", "Cancel"};
    final int choice =
        JOptionPane.showOptionDialog(
            this,
            message,
            "Delete account",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.WARNING_MESSAGE,
            null,
            choices,
            choices[1]);
    if (choice == 0) {
      delete(new String(password.getPassword()));
    }
  }

  /** A wrong password keeps everything; the server says so. */
  @VisibleForTesting
  void delete(final String password) {
    if (password.isEmpty()) {
      requests.say("Enter your password to delete the account.");
      return;
    }
    requests.tell(
        () -> session.run((api, token) -> api.deleteAccount(token, new Password(password))),
        deleted);
  }
}
