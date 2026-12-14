package games.strategy.engine.framework.startup.ui.posted.game;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.ui.Util;
import java.awt.Component;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import lombok.experimental.UtilityClass;

/**
 * Stores help text constants and helper methods to create help texts used in the PBF and PBEM
 * screens.
 */
@UtilityClass
public class HelpTexts {

  /** How play by forum works: the idea, then short steps, as one HTML text. */
  private static final String PLAY_BY_FORUM =
      """
      <html><head><style>
      body { width: 440px; }
      p { margin-top: 0; margin-bottom: 8px; }
      h3 { margin-top: 10px; margin-bottom: 4px; }
      ol, ul { margin-top: 0; margin-bottom: 8px; margin-left: 20px; }
      li { margin-bottom: 3px; }
      </style></head><body>
      <p>A game runs in a forum thread. Each turn is one post with a short summary and the save
      game. Everyone plays when they have time.</p>
      <h3>Start a game</h3>
      <ol>
      <li>On Multiplayer &gt; Play by forum, choose the forum and sign in on its own page.</li>
      <li>Click New game, choose the map and who plays which nation.</li>
      <li>Click Start Game: TripleA starts the game's thread and posts your first turn.</li>
      </ol>
      <h3>Play a turn</h3>
      <ol>
      <li>When it is your turn, open the newest save of the game from My games.</li>
      <li>Play your turn.</li>
      <li>At its end TripleA posts the summary and the save to the thread.</li>
      </ol>
      <h3>Good to know</h3>
      <ul>
      <li>Browse games lists the forum's games to join or watch.</li>
      <li>In a thread without a save, "Start the game in this thread" sets up its game.</li>
      <li>Answers in the thread can mention players with @, and have pictures and a save.</li>
      <li>The dice server rolls the dice and mails every roll to both players. Register your
      email there once.</li>
      <li>TripleA keeps the forum's sign-in, encrypted, never your password.</li>
      <li>A forum shows the threads of new members once a moderator approved them.</li>
      <li>While you are signed in, TripleA looks for your turns every 30 minutes.</li>
      <li>Players of TripleA Mobile can play the same games.</li>
      </ul>
      </body></html>""";

  /**
   * Shows how play by forum works in a dialog over the parent; on a low screen the dialog fits it
   * and its text scrolls.
   */
  public static void showPlayByForumHelp(final Component parent) {
    final JComponent help = newPlayByForumHelp();
    // room for the scroll bar, which shows only where the dialog is lower than the text
    help.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 16));
    final JScrollPane text = new JScrollPane(help);
    text.setBorder(BorderFactory.createEmptyBorder());
    text.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    final JDialog dialog =
        new JOptionPane(text, JOptionPane.PLAIN_MESSAGE)
            .createDialog(parent, "How play by forum works");
    Util.fitOnScreen(dialog);
    dialog.setLocationRelativeTo(parent);
    dialog.setVisible(true);
    dialog.dispose();
  }

  /**
   * How play by forum works: a label that renders the HTML. A text with line breaks as the message
   * of a {@link JOptionPane} would show one label per line, the tags as text.
   */
  @VisibleForTesting
  static JComponent newPlayByForumHelp() {
    return new JLabel(PLAY_BY_FORUM);
  }

  public static final String SMTP_DISABLED =
      "<html><p style='width: 400px;'>"
          + "Email sender<br/>"
          + "An email sender can email the turn summary and save game to multiple "
          + "recipients at the end of each players turn. This allows two or more "
          + "players to play a game where you don't have to be online at the same "
          + "time.<br/>"
          + "Each email sender may require custom configuration, to learn more "
          + "click help again after selecting a specific email sender."
          + "</p></html>";

  public static final String GENERIC_SMTP_SERVER =
      "<html><p style='width: 400px;'>"
          + "Email through SMTP<br/>"
          + "This email sends email via any generic SMTP service. Configuration:<br/>"
          + "<b>Subject:</b> This will be the subject of the email. In addition to the text "
          + "entered, the player and round number will be appended<br/>"
          + "<b>To:</b> A list of email addresses separated by space. the email will be sent "
          + "to all these users<br/>"
          + "<b>Email Username:</b>: Your login to the SMTP server<br/>"
          + "<b>Email Password:</b> Your password SMTP server<br/>"
          + "<b>SMTP Server:</b> The host address (or ip) of the SMTP server<br/>"
          + "<b>Port:</b> The port of the SMTP server (typically 25 for unencrypted, and 587 "
          + "for TLS encrypted servers)<br/>"
          + "Use TLS encryption: check this if yor server supports the TLS protocol for "
          + "email encryption<br/>"
          + "<i>Note:</i> Your SMTP login and password are not stored as part of the save game, "
          + "but they are stored encrypted in the local file system if you select the "
          + "option to remember your credentials.<br/>"
          + "You may have to enter your login and password again if you open the save "
          + "game on another computer."
          + "</p></html>";

  public static String gmailHelpText() {
    return emailProviderHelpText("Gmail", "Gmails");
  }

  public static String hotmailHelpText() {
    return emailProviderHelpText("Hotmail", "Hotmails (live.com)");
  }

  private static String emailProviderHelpText(final String name, final String possisiveName) {
    return String.format(
        "<html><p style='width: 400px;'>"
            + "Email through %s<br/>"
            + "This email sends email via %s SMTP service. To use this "
            + "you must have a %s account. Configuration:<br/>"
            + "<b>Subject:</b> This will be the subject of the email. In addition to the text "
            + "entered, the player and round number will be appended<br/>"
            + "<b>To:</b> A list of email addresses separated by space. the email will be sent to "
            + "all these users<br/>"
            + "<b>Email Username:</b> Your %s login used to authenticate against the %s SMTP "
            + "service<br/>"
            + "<b>Email Password:</b> Your %s password used to authenticate against the %s "
            + "SMTP service<br/>"
            + "<i>Note:</i> All communication with the %s service uses TLS encryption. Your "
            + "%s login and password are not stored as part of the save game, but "
            + "they are stored encrypted in the local file system if you select the option "
            + "to remember your credentials.<br/>"
            + "You may have to enter your login and password again if you open the save "
            + "game on another computer."
            + "</p></html>",
        name, possisiveName, name, name, name, name, name, name, name);
  }

  public static String rememberPlayByForumPassword() {
    return rememberPassword("play-by-forum");
  }

  public static String rememberPlayByEmailPassword() {
    return rememberPassword("play-by-email");
  }

  private static String rememberPassword(final String playTypeLabel) {
    return String.format(
        "<html>Remembering your password will store your password on your<br>"
            + "computer in an encrypted format. Otherwise you will need to enter your password<br>"
            + "whenever you start a %s game. While difficult, a person or virus<br>"
            + "with full access to your system could decrypt a remembered password.",
        playTypeLabel);
  }
}
