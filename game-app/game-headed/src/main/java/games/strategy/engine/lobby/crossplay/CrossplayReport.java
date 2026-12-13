package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Report;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Report.ReportBuilder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.swing.ButtonGroup;
import javax.swing.ButtonModel;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * The dialog that reports a player to the moderators of the TripleA Mobile server, as the mobile
 * app asks for it: what it is about, a few words if the player likes, and Send. A report is about a
 * chat message, a name or status, or a game.
 */
final class CrossplayReport {
  private static final List<Choice> CATEGORIES =
      List.of(
          new Choice("harassment", "Insult or harassment"),
          new Choice("spam", "Spam"),
          new Choice("name", "Inappropriate name"),
          new Choice("cheating", "Cheating or unfair play"),
          new Choice("other", "Other"));

  /** A report of a player is about the name or about the status; the player says which. */
  private static final List<Choice> TARGETS =
      List.of(new Choice("name", "Name"), new Choice("status", "Status"));

  private CrossplayReport() {}

  /**
   * Asks for the category and an optional reason and sends the report. What the server refuses, eg
   * a second report of a player within a day, shows in the dialog, which stays; a report that was
   * sent is confirmed.
   *
   * @param prefilled Who and what the report is about: the username, the target and, for a message
   *     or a game, its id.
   */
  static void show(
      final Component parent, final CrossplaySession session, final ReportBuilder prefilled) {
    ask(parent, session, new Form(prefilled.build()));
  }

  private static void ask(final Component parent, final CrossplaySession session, final Form form) {
    final String[] answers = {"Send report", "Cancel"};
    final int answer =
        JOptionPane.showOptionDialog(
            parent,
            form.panel,
            "Report " + form.prefilled.username(),
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE,
            null,
            answers,
            answers[0]);
    if (answer != 0) {
      return;
    }
    send(session, form.report())
        .whenComplete(
            (sent, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (failure == null) {
                        JOptionPane.showMessageDialog(
                            parent,
                            "Report sent. A moderator will look at it.",
                            "Report sent",
                            JOptionPane.INFORMATION_MESSAGE);
                      } else {
                        // with what the player wrote, to send again or to give up
                        form.refusal.setText(CrossplaySession.describe(failure));
                        ask(parent, session, form);
                      }
                    }));
  }

  @VisibleForTesting
  static CompletableFuture<Void> send(final CrossplaySession session, final Report report) {
    return CompletableFuture.runAsync(() -> session.run((api, token) -> api.report(token, report)));
  }

  /**
   * @param value What the server calls it.
   */
  private record Choice(String value, String label) {}

  /** What the player fills in. */
  @VisibleForTesting
  static final class Form {
    final JPanel panel = new JPanel(new BorderLayout(0, 10));
    private final Report prefilled;
    private final ButtonGroup targets = new ButtonGroup();
    private final ButtonGroup categories = new ButtonGroup();
    private final JTextArea reason = new JTextArea(3, 30);
    private final JLabel refusal = new JLabel();

    Form(final Report prefilled) {
      this.prefilled = prefilled;
      final JPanel choices = new JPanel(new GridLayout(0, 1));
      if (TARGETS.stream().anyMatch(target -> target.value().equals(prefilled.target()))) {
        final JPanel nameOrStatus = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        newButtons(TARGETS, prefilled.target())
            .forEach(
                button -> {
                  targets.add(button);
                  nameOrStatus.add(button);
                });
        choices.add(nameOrStatus);
      }
      newButtons(CATEGORIES, "name".equals(prefilled.target()) ? "name" : "harassment")
          .forEach(
              button -> {
                categories.add(button);
                choices.add(button);
              });

      reason.setLineWrap(true);
      reason.setWrapStyleWord(true);
      // the server's words
      refusal.putClientProperty("html.disable", Boolean.TRUE);
      refusal.setForeground(LookAndFeel.getSecondaryTextColor());
      final JPanel details = new JPanel(new BorderLayout(0, 4));
      // the server takes up to 1000 characters and says so for more
      details.add(new JLabel("Details (optional)"), BorderLayout.NORTH);
      details.add(new JScrollPane(reason), BorderLayout.CENTER);
      details.add(refusal, BorderLayout.SOUTH);
      panel.add(choices, BorderLayout.NORTH);
      panel.add(details, BorderLayout.CENTER);
    }

    private static List<JRadioButton> newButtons(final List<Choice> choices, final String chosen) {
      return choices.stream()
          .map(
              choice -> {
                final JRadioButton button =
                    new JRadioButton(choice.label(), choice.value().equals(chosen));
                button.setActionCommand(choice.value());
                return button;
              })
          .toList();
    }

    /** The report as the player filled it in. */
    Report report() {
      return new Report(
          prefilled.username(),
          reason.getText().strip(),
          prefilled.chatMessageId(),
          categories.getSelection().getActionCommand(),
          Optional.ofNullable(targets.getSelection())
              .map(ButtonModel::getActionCommand)
              .orElse(prefilled.target()),
          prefilled.gameId());
    }
  }
}
