package org.triplea.debug.error.reporting;

import games.strategy.triplea.EngineImageLoader;
import java.awt.Component;
import javax.annotation.Nullable;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import org.triplea.http.client.error.report.ErrorReportClient;
import org.triplea.swing.HelpHint;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JFrameBuilder;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.JTextAreaBuilder;
import org.triplea.swing.jpanel.JPanelBuilder;

class StackTraceReportSwingView implements StackTraceReportView {

  private static final String HELP_TEXT =
      "Any data entered is optional, please use this form to help TripleA support know precisely"
          + " where and how the error occurred. Uploaded data will be used to create a publicly"
          + " visible bug report.";

  private final JFrame window =
      JFrameBuilder.builder()
          .title("Upload Error Report to TripleA Support")
          .iconImage(EngineImageLoader.loadFrameIcon())
          .size(600, 450)
          .minSize(300, 350)
          .alwaysOnTop()
          .build();

  private final JTextArea userDescriptionField = JTextAreaBuilder.builder().build();

  private final JButton submitButton =
      new JButtonBuilder()
          .title("Upload")
          .biggerFont()
          .toolTip("Uploads error report to TripleA support")
          .build();

  private final JButton previewButton =
      new JButtonBuilder().title("Preview").toolTip("Shows a preview of the error report").build();

  private final JButton cancelButton =
      new JButtonBuilder().title("Cancel").toolTip("Closes this window").build();

  StackTraceReportSwingView(@Nullable final Component parentWindow) {
    window.setLocationRelativeTo(parentWindow);
    window
        .getContentPane()
        .add(
            new JPanelBuilder()
                .borderLayout()
                .addNorth(
                    new JPanelBuilder()
                        .borderLayout()
                        .addWest(
                            JLabelBuilder.builder()
                                .border(5)
                                .html(
                                    "You may submit up to "
                                        + ErrorReportClient.MAX_REPORTS_PER_DAY
                                        + " error reports per day.<br/>"
                                        + "Please describe the error, where and how it happened:")
                                .build())
                        .addEast(
                            new JPanelBuilder()
                                .add(new HelpHint("Error report", HELP_TEXT))
                                .build())
                        .build())
                .addCenter(userDescriptionField)
                .addSouth(buttonPanel())
                .build());
  }

  private JPanel buttonPanel() {
    return new JPanelBuilder()
        .border(10)
        .add(
            new JPanelBuilder()
                .borderLayout()
                .addWest(
                    new JPanelBuilder()
                        .boxLayoutHorizontal()
                        .add(submitButton)
                        .add(Box.createHorizontalStrut(30))
                        .add(previewButton)
                        .build())
                .addEast(
                    new JPanelBuilder()
                        .boxLayoutHorizontal()
                        .add(Box.createHorizontalStrut(70))
                        .add(cancelButton)
                        .build())
                .build())
        .build();
  }

  @Override
  public void bindActions(final StackTraceReportModel viewModel) {
    submitButton.addActionListener(e -> viewModel.submitAction());
    previewButton.addActionListener(e -> viewModel.previewAction());
    cancelButton.addActionListener(e -> viewModel.cancelAction());
  }

  @Override
  public void show() {
    window.setVisible(true);
  }

  @Override
  public void close() {
    window.dispose();
  }

  @Override
  public String readUserDescription() {
    return userDescriptionField.getText();
  }
}
