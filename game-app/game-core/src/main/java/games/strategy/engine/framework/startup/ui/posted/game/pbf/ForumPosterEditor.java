package games.strategy.engine.framework.startup.ui.posted.game.pbf;

import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.INVALID;
import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.VALID;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.ui.posted.game.FormCard;
import games.strategy.engine.framework.startup.ui.posted.game.FormRow;
import games.strategy.engine.framework.startup.ui.posted.game.HelpTexts;
import games.strategy.engine.framework.startup.ui.posted.game.pbf.ForumPosterEditorViewModel.ThreadChoice;
import games.strategy.engine.posted.game.pbf.NodeBbForum;
import games.strategy.engine.posted.game.pbf.NodeBbGameThreads;
import games.strategy.engine.posted.game.pbf.NodeBbGameThreads.Player;
import games.strategy.engine.posted.game.pbf.OldForumGames;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.triplea.java.ThreadRunner;
import org.triplea.java.ViewModelListener;
import org.triplea.swing.DocumentListenerBuilder;
import org.triplea.swing.HelpHint;
import org.triplea.swing.JCheckBoxBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;

/**
 * The "Forum" card of the setup: the forum as a small choice with the sign-in on one line under it,
 * the game's thread as one row (a new one's title, or an existing one's address with Choose game
 * and View thread), the login with username and password only for the A&amp;A forum without a
 * session, and what each post includes.
 */
class ForumPosterEditor extends FormCard implements ViewModelListener<ForumPosterEditorViewModel> {
  private static final long serialVersionUID = -6069315084412575053L;

  private final ForumPosterEditorViewModel viewModel;
  private final ForumChoice forums;
  private final FormRow forumRow;

  /**
   * The thread fields' width in columns: empty, a text field is only as wide as its border, and the
   * column of cards takes the widest card's preferred width, which left no room beside the thread's
   * buttons.
   */
  private static final int THREAD_FIELD_COLUMNS = 20;

  private final JTextField titleField = new JTextField(THREAD_FIELD_COLUMNS);
  private final FormRow newThreadRow;
  private final JTextField topicIdField = new JTextField(THREAD_FIELD_COLUMNS);
  private final JButton chooseGameButton = new JButton("Choose game...");
  private final JButton viewPosts = new JButton("View thread");
  private final JButton startNewThread = newLink("Start a new thread");
  private final FormRow threadRow;
  private final JTextField usernameField = new JTextField();
  private final JPasswordField passwordField = new JPasswordField();
  private final JTextField otpField = new JTextField();
  private final JCheckBox rememberPassword =
      new JCheckBoxBuilder("Remember password").bind(ClientSetting.rememberForumPassword).build();
  private final FormRow usernameRow =
      new FormRow("Forum username", usernameField, "", "Enter your forum username");
  private final FormRow passwordRow =
      new FormRow("Forum password", passwordField, "", "Enter your forum password");
  private final List<JComponent> login;
  private final JCheckBox attachSaveGameToSummary = new JCheckBox("Attach the save game");
  private final JCheckBox alsoPostAfterCombatMove = new JCheckBox("Also post after combat move");
  private final FormRow postsRow;
  private final JButton testForum = new JButton("Test Post");

  /** The forum last asked whose its session is, so it is asked once per choice. */
  private String askedForum = "";

  ForumPosterEditor(final ForumPosterEditorViewModel viewModel) {
    super("Forum");
    this.viewModel = viewModel;
    viewModel.setView(this);
    // If password is already stored we already remember
    if (viewModel.isForumPasswordValid()) {
      rememberPassword.setSelected(true);
    }
    rememberPassword.addActionListener(
        e -> viewModel.setRememberPassword(rememberPassword.isSelected()));

    forums = ForumChoice.newCompact(NodeBbForum.ALL, viewModel.getForum(), this::chooseForum);
    final JButton howItWorks = newLink("How it works");
    howItWorks.addActionListener(e -> HelpTexts.showPlayByForumHelp(this));
    // the forum's own sign-in under the choice: the one line that tells it
    forumRow =
        new FormRow("Forum", withButtons(besideEachOther(forums), howItWorks), forums, "", "");
    addRow(forumRow);

    new DocumentListenerBuilder(
            () -> afterTyping(() -> viewModel.setNewThreadTitle(titleField.getText())))
        .attachTo(titleField);
    final JButton useExistingThread = newLink("Use an existing thread");
    useExistingThread.addActionListener(e -> chooseThread(ThreadChoice.EXISTING));
    newThreadRow =
        new FormRow(
            "Game thread",
            withButtons(titleField, useExistingThread),
            titleField,
            "",
            "Enter a title for the game's thread");
    addRow(newThreadRow);

    new DocumentListenerBuilder(
            () -> afterTyping(() -> viewModel.setTopicId(topicIdField.getText())))
        .attachTo(topicIdField);
    viewPosts.addActionListener(e -> viewModel.viewForumButtonClicked());
    chooseGameButton.addActionListener(e -> chooseGame());
    startNewThread.addActionListener(e -> chooseThread(ThreadChoice.NEW));
    threadRow =
        new FormRow(
            "Game thread",
            withButtons(topicIdField, chooseGameButton, viewPosts, startNewThread),
            topicIdField,
            "Paste the thread's address from your browser, or type its number",
            "Paste the address of a thread on this forum, or type its number");
    addRow(threadRow);

    new DocumentListenerBuilder(
            () -> afterTyping(() -> viewModel.setForumUsername(usernameField.getText().trim())))
        .attachTo(usernameField);
    addRow(usernameRow);
    new DocumentListenerBuilder(
            () -> afterTyping(() -> viewModel.setForumPassword(passwordField.getPassword())))
        .attachTo(passwordField);
    addRow(passwordRow);
    new DocumentListenerBuilder(() -> viewModel.setOtpCode(otpField.getText())).attachTo(otpField);
    final FormRow otpRow =
        new FormRow("2FA code", otpField, "Only if your forum account asks for one");
    addRow(otpRow);
    testForum.addActionListener(e -> viewModel.testPostButtonClicked());
    final FormRow rememberRow =
        new FormRow(
            "",
            withButtons(
                besideEachOther(
                    rememberPassword,
                    new HelpHint("Remember password", HelpTexts.rememberPlayByForumPassword())),
                testForum),
            "");
    addRow(rememberRow);
    login = List.of(usernameRow, passwordRow, otpRow, rememberRow);

    attachSaveGameToSummary.addActionListener(
        e -> viewModel.setAttachSaveGameToSummary(attachSaveGameToSummary.isSelected()));
    alsoPostAfterCombatMove.addActionListener(
        e -> viewModel.setAlsoPostAfterCombatMove(alsoPostAfterCombatMove.isSelected()));
    postsRow =
        new FormRow(
            "Each post", besideEachOther(attachSaveGameToSummary, alsoPostAfterCombatMove), "");
    addRow(postsRow);
    viewModelChanged(viewModel);
  }

  /** A borderless button, eg to switch between a new and an existing thread. */
  private static JButton newLink(final String text) {
    final JButton link = new JButton(text);
    LookAndFeel.setBorderlessButtonStyle(link);
    return link;
  }

  /**
   * The parts at their size side by side from the left, 12 px apart; the first lines up with the
   * fields of the other rows.
   */
  private static JComponent besideEachOther(final JComponent... parts) {
    final JPanel line = new JPanel(new GridBagLayout());
    line.setOpaque(false);
    for (int i = 0; i < parts.length; i++) {
      line.add(
          parts[i],
          new GridBagConstraintsBuilder(i, 0)
              .anchor(GridBagConstraintsAnchor.WEST)
              .insets(0, i == 0 ? 0 : 12, 0, 0)
              .build());
    }
    // the room left stays empty, right of the parts
    line.add(
        Box.createHorizontalGlue(),
        new GridBagConstraintsBuilder(parts.length, 0).weightX(1).build());
    return line;
  }

  /** The field taking the room left, the buttons right of it. */
  private static JComponent withButtons(final JComponent field, final JComponent... buttons) {
    final JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
    right.setOpaque(false);
    for (final JComponent button : buttons) {
      right.add(button);
    }
    final JPanel row = new JPanel(new BorderLayout(4, 0));
    row.setOpaque(false);
    row.add(field, BorderLayout.CENTER);
    row.add(right, BorderLayout.EAST);
    return row;
  }

  /** The player chose a forum: its login and thread show. */
  private void chooseForum(final NodeBbForum forum) {
    if (!viewModel.getForumSelection().equals(forum.name())) {
      viewModel.setForumSelection(forum.name());
      usernameField.setText(viewModel.getForumUsername());
      passwordField.setText(viewModel.getForumPassword());
      refresh();
    }
  }

  private void chooseThread(final ThreadChoice choice) {
    viewModel.setThreadChoice(choice);
    refresh();
  }

  /** Hands what the player typed on to the view model, off the EDT, then shows its state. */
  private void afterTyping(final Runnable update) {
    update.run();
    SwingUtilities.invokeLater(this::refresh);
  }

  /** Lists the forum's current games; the one the player picks becomes the game's thread. */
  private void chooseGame() {
    final Set<String> old = OldForumGames.keys();
    final String forumUrl = viewModel.getForumUrl();
    viewModel
        .newSessionClient()
        .flatMap(
            forum ->
                GameThreadChooser.choose(
                    this,
                    forum,
                    // as on the Play by forum page: finished games the player moved away stay away
                    thread -> old.contains(OldForumGames.keyOf(forumUrl, thread.topicId())),
                    // as when the screen asked: signed out, so no turn goes out with the session
                    () -> {
                      viewModel.sessionRanOut();
                      refresh();
                    }))
        .ifPresent(thread -> viewModel.chooseExistingThread(String.valueOf(thread.topicId())));
  }

  @Override
  public void viewModelChanged(final ForumPosterEditorViewModel forumPosterEditorViewModel) {
    forums.setChosen(forumPosterEditorViewModel.getForum());
    titleField.setText(forumPosterEditorViewModel.getNewThreadTitle());
    topicIdField.setText(forumPosterEditorViewModel.getTopicId());
    usernameField.setText(forumPosterEditorViewModel.getForumUsername());
    passwordField.setText(String.valueOf(forumPosterEditorViewModel.getForumPassword()));
    alsoPostAfterCombatMove.setSelected(forumPosterEditorViewModel.isAlsoPostAfterCombatMove());
    attachSaveGameToSummary.setSelected(forumPosterEditorViewModel.isAttachSaveGameToSummary());
    refresh();
  }

  /**
   * Shows what fits the forum and the sign-in: signed in, the game's thread and the options; on the
   * A&amp;A forum without a session also the login; on forums.triplea-game.org without one only the
   * hint to sign in first. Asks the forum whose the session is once per forum.
   */
  private void refresh() {
    final boolean password = viewModel.usesPassword();
    // with a token kept from before the turns go out too: to the thread the screen shows
    final boolean thread = viewModel.isSignedIn() || password || viewModel.hasKeptToken();
    final boolean newOne = viewModel.isNewThread();
    forumRow.setMessages(viewModel.getSignInText(), "");
    forumRow.showValidity(VALID);
    newThreadRow.setVisible(thread && newOne);
    if (viewModel.canStartThread()) {
      newThreadRow.setMessages(
          "TripleA starts it in "
              + viewModel.getForum().gameCategories().getFirst().label()
              + " when the game starts",
          "Enter a title for the game's thread");
    }
    newThreadRow.showValidity(viewModel.isNewThreadTitleValid() ? VALID : INVALID);
    threadRow.setVisible(thread && !newOne);
    threadRow.showValidity(viewModel.isTopicIdValid() ? VALID : INVALID);
    startNewThread.setVisible(viewModel.canStartThread());
    // the forum shows its games only to a signed-in player; the state is known, so no slow read
    chooseGameButton.setEnabled(viewModel.isSignedIn());
    chooseGameButton.setToolTipText(
        viewModel.isSignedIn()
            ? "Your games and the forum's newest games: take one instead of pasting its address"
            : "Sign in on Multiplayer > Play by forum to choose from your games");
    login.forEach(component -> component.setVisible(password));
    usernameRow.showValidity(viewModel.isForumUsernameValid() ? VALID : INVALID);
    passwordRow.showValidity(viewModel.isForumPasswordValid() ? VALID : INVALID);
    postsRow.setVisible(thread);
    viewPosts.setEnabled(viewModel.isViewForumPostButtonEnabled());
    testForum.setEnabled(viewModel.isTestForumPostButtonEnabled());
    if (!askedForum.equals(viewModel.getForumSelection())) {
      askedForum = viewModel.getForumSelection();
      viewModel.newSessionClient().ifPresent(this::askWhoIsSignedIn);
    }
    revalidate();
    repaint();
  }

  /** Asks the forum in the background whose the session is; the answer shows if still current. */
  private void askWhoIsSignedIn(final NodeBbGameThreads forum) {
    final String asked = askedForum;
    ThreadRunner.runInNewThread(
        () -> {
          final Runnable answer = answerOf(forum);
          SwingUtilities.invokeLater(
              () -> {
                if (asked.equals(viewModel.getForumSelection())) {
                  answer.run();
                  refresh();
                }
              });
        });
  }

  private Runnable answerOf(final NodeBbGameThreads forum) {
    try {
      final Optional<Player> player = forum.signedInPlayer();
      return () -> player.ifPresentOrElse(viewModel::signedInAs, viewModel::sessionRanOut);
    } catch (final IOException e) {
      return () -> viewModel.signInCheckFailed(e.getMessage());
    }
  }

  boolean shouldRevokeTokenOnShutdown() {
    return viewModel.shouldRevokeTokenOnShutdown();
  }

  void revokeToken() {
    viewModel.revokeToken();
  }

  void requestToken() {
    viewModel.acquireTokenAndDeletePassword();
  }
}
