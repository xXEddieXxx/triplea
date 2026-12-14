package games.strategy.triplea.settings;

import static org.triplea.util.Arrays.withSensitiveArray;
import static org.triplea.util.Arrays.withSensitiveArrayAndReturn;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import games.strategy.engine.framework.startup.ui.posted.game.DiceServerEditor;
import games.strategy.engine.framework.startup.ui.posted.game.pbem.EmailProviderPreset;
import games.strategy.engine.framework.system.HttpProxy;
import games.strategy.engine.framework.ui.background.BackgroundTaskRunner;
import games.strategy.engine.posted.game.pbf.NodeBbTokenGenerator;
import games.strategy.engine.posted.game.pbf.NodeBbTokenGenerator.TokenInfo;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.event.ActionListener;
import java.io.Serial;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.text.ParseException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.swing.AbstractButton;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSpinner.DefaultEditor;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JComboBoxBuilder;
import org.triplea.swing.JTextFieldBuilder;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;
import org.triplea.swing.jpanel.JPanelBuilder;

/**
 * Logic for building UI components that "bind" to ClientSettings. For example, if we have a setting
 * that needs a number, we could create an integer text field with this class. This class takes care
 * of the UI code to ensure we render the proper swing component with validation.
 */
final class SelectionComponentFactory {
  private static final int COMBO_BOX_WIDTH = 220;
  @VisibleForTesting static final int FORM_WIDTH = 320;
  @VisibleForTesting static final int LABEL_GAP = 4;
  @VisibleForTesting static final int GROUP_GAP = 12;
  private static final int ROW_GAP = 8;

  private SelectionComponentFactory() {}

  static SelectionComponent<JComponent> proxySettings(
      final ClientSetting<HttpProxy.ProxyChoice> proxyChoiceClientSetting,
      final ClientSetting<String> proxyHostClientSetting,
      final ClientSetting<Integer> proxyPortClientSetting) {
    return new SelectionComponent<>() {
      final HttpProxy.ProxyChoice proxyChoice = proxyChoiceClientSetting.getValueOrThrow();
      final JRadioButton noneButton =
          new JRadioButton("None", proxyChoice == HttpProxy.ProxyChoice.NONE);
      final JRadioButton systemButton =
          new JRadioButton(
              "Use system settings", proxyChoice == HttpProxy.ProxyChoice.USE_SYSTEM_SETTINGS);
      final JRadioButton userButton =
          new JRadioButton(
              "Use these settings", proxyChoice == HttpProxy.ProxyChoice.USE_USER_PREFERENCES);
      final JTextField hostText = new JTextField(proxyHostClientSetting.getValue().orElse(""), 20);
      final JTextField portText =
          new JTextField(proxyPortClientSetting.getValue().map(Object::toString).orElse(""), 6);
      final JPanel radioPanel =
          newForm(
              noneButton,
              systemButton,
              userButton,
              new JLabel("Proxy host"),
              hostText,
              new JLabel("Proxy port"),
              portText);
      final ActionListener enableUserSettings =
          e -> {
            if (userButton.isSelected()) {
              hostText.setEnabled(true);
              portText.setEnabled(true);
            } else {
              hostText.setEnabled(false);
              hostText.setText("");
              portText.setEnabled(false);
              portText.setText("");
            }
          };

      @Override
      public JComponent getUiComponent() {
        SwingComponents.assignToButtonGroup(noneButton, systemButton, userButton);
        enableUserSettings.actionPerformed(null);
        userButton.addActionListener(enableUserSettings);
        noneButton.addActionListener(enableUserSettings);
        systemButton.addActionListener(enableUserSettings);

        return radioPanel;
      }

      @Override
      public void save(final SaveContext context) {
        if (noneButton.isSelected()) {
          context.setValue(proxyChoiceClientSetting, HttpProxy.ProxyChoice.NONE);
          context.setValue(proxyHostClientSetting, null);
          context.setValue(proxyPortClientSetting, null);
        } else if (systemButton.isSelected()) {
          context.setValue(proxyChoiceClientSetting, HttpProxy.ProxyChoice.USE_SYSTEM_SETTINGS);
          context.setValue(proxyHostClientSetting, null);
          context.setValue(proxyPortClientSetting, null);
          HttpProxy.updateSystemProxy();
        } else {
          final String encodedHost = hostText.getText().trim();
          final Optional<String> optionalHost = parseHost(encodedHost);
          if (optionalHost.isEmpty()) {
            context.reportError(
                proxyHostClientSetting,
                "must be a network name or an IP address",
                Strings.emptyToNull(encodedHost));
          }

          final String encodedPort = portText.getText().trim();
          final Optional<Integer> optionalPort = parsePort(encodedPort);
          if (optionalPort.isEmpty()) {
            context.reportError(
                proxyPortClientSetting,
                "must be a positive integer, usually 4 to 5 digits",
                Strings.emptyToNull(encodedPort));
          }

          if (optionalHost.isPresent() && optionalPort.isPresent()) {
            context.setValue(proxyChoiceClientSetting, HttpProxy.ProxyChoice.USE_USER_PREFERENCES);
            context.setValue(proxyHostClientSetting, optionalHost.get());
            context.setValue(proxyPortClientSetting, optionalPort.get());
          }
        }
      }

      private Optional<String> parseHost(final String encodedHost) {
        return !encodedHost.isEmpty() ? Optional.of(encodedHost) : Optional.empty();
      }

      private Optional<Integer> parsePort(final String encodedPort) {
        try {
          final int port = Integer.parseInt(encodedPort);
          return (port > 0) ? Optional.of(port) : Optional.empty();
        } catch (final NumberFormatException e) {
          return Optional.empty();
        }
      }

      @Override
      public void resetToDefault() {
        ClientSetting.flush();
        hostText.setText(proxyHostClientSetting.getDefaultValue().orElse(""));
        portText.setText(proxyPortClientSetting.getDefaultValue().map(Object::toString).orElse(""));
        setProxyChoice(
            proxyChoiceClientSetting.getDefaultValue().orElse(HttpProxy.ProxyChoice.NONE));
      }

      private void setProxyChoice(final HttpProxy.ProxyChoice proxyChoice) {
        noneButton.setSelected(proxyChoice == HttpProxy.ProxyChoice.NONE);
        systemButton.setSelected(proxyChoice == HttpProxy.ProxyChoice.USE_SYSTEM_SETTINGS);
        userButton.setSelected(proxyChoice == HttpProxy.ProxyChoice.USE_USER_PREFERENCES);
        enableUserSettings.actionPerformed(null);
      }
    };
  }

  /**
   * A control of several fields, laid out as all of them on the settings page: each label above its
   * field ({@value #LABEL_GAP} px between them), {@value #GROUP_GAP} px between a field and the
   * next label, {@value #ROW_GAP} px above a row without a label, eg check boxes or a button. Every
   * form is {@value #FORM_WIDTH} px wide at least, so that the forms of a section line up; fields
   * fill that width, buttons keep theirs.
   */
  @VisibleForTesting
  static JPanel newForm(final JComponent... rows) {
    final JPanel form = new JPanel(new GridBagLayout());
    form.setOpaque(false);
    for (int i = 0; i < rows.length; i++) {
      final int top;
      if (i == 0) {
        top = 0;
      } else if (rows[i - 1] instanceof JLabel) {
        top = LABEL_GAP;
      } else {
        top = rows[i] instanceof JLabel ? GROUP_GAP : ROW_GAP;
      }
      form.add(
          rows[i],
          new GridBagConstraintsBuilder(0, i)
              .weightX(1)
              .anchor(GridBagConstraintsAnchor.WEST)
              .fill(
                  rows[i] instanceof AbstractButton
                      ? GridBagConstraintsFill.NONE
                      : GridBagConstraintsFill.HORIZONTAL)
              .insets(top, 0, 0, 0)
              .build());
    }
    form.add(
        Box.createHorizontalStrut(FORM_WIDTH),
        new GridBagConstraintsBuilder(0, rows.length).build());
    return form;
  }

  /** Text field that only accepts numbers between a certain range. */
  static SelectionComponent<JComponent> intValueRange(
      final ClientSetting<Integer> clientSetting, final int lo, final int hi) {
    return intValueRange(clientSetting, lo, hi, false);
  }

  /** Text field that only accepts numbers between a certain range. */
  static SelectionComponent<JComponent> intValueRange(
      final ClientSetting<Integer> clientSetting,
      final int lo,
      final int hi,
      final boolean allowUnset) {
    return new SelectionComponent<>() {
      private final JSpinner component =
          new JSpinner(
              new SpinnerNumberModel(
                  toValidIntValue(clientSetting.getValue()), lo - (allowUnset ? 1 : 0), hi, 1));

      @Override
      public JComponent getUiComponent() {
        return component;
      }

      private int toValidIntValue(final Optional<Integer> value) {
        return value.orElseGet(this::unsetValue);
      }

      private int unsetValue() {
        return lo - 1;
      }

      @Override
      public void save(final SaveContext context) {
        // a number typed but not confirmed yet counts too, eg when the settings close by Escape
        try {
          component.commitEdit();
        } catch (final ParseException e) {
          context.reportError(
              clientSetting,
              String.format("must be a number from %d to %d", lo, hi),
              ((DefaultEditor) component.getEditor()).getTextField().getText());
          return;
        }
        context.setValue(clientSetting, getComponentValue());
      }

      private @Nullable Integer getComponentValue() {
        final int value = (int) component.getValue();
        return (allowUnset && (value == unsetValue())) ? null : value;
      }

      @Override
      public void resetToDefault() {
        component.setValue(toValidIntValue(clientSetting.getDefaultValue()));
      }
    };
  }

  /**
   * A slider for a number of a small range, the value and its unit right of it, eg "300 ms"; the
   * unit may be empty. Ranges too large to slide sensibly take {@link #intValueRange} instead.
   */
  static SelectionComponent<JComponent> intSlider(
      final ClientSetting<Integer> clientSetting, final int lo, final int hi, final String unit) {
    // a value saved outside the range, eg by hand, would make the slider throw
    final JSlider slider =
        new JSlider(lo, hi, Math.clamp(clientSetting.getValue().orElse(lo), lo, hi));
    // a wide range moves in round steps, so a value like 600 s can be hit with mouse and keys
    slider.setMinorTickSpacing(sliderStep(hi - lo));
    slider.setSnapToTicks(true);
    final String widestValue = formatSliderValue(hi, unit);
    final JLabel valueLabel =
        new JLabel(formatSliderValue(slider.getValue(), unit)) {
          @Serial private static final long serialVersionUID = 6203372262404871337L;

          // as wide as the largest value, so the slider keeps its place while it moves
          @Override
          public Dimension getPreferredSize() {
            final Dimension size = super.getPreferredSize();
            return new Dimension(
                Math.max(size.width, getFontMetrics(getFont()).stringWidth(widestValue)),
                size.height);
          }
        };
    slider.addChangeListener(e -> valueLabel.setText(formatSliderValue(slider.getValue(), unit)));
    final JPanel panel = new JPanel(new BorderLayout(12, 0));
    panel.setOpaque(false);
    panel.add(slider, BorderLayout.CENTER);
    panel.add(valueLabel, BorderLayout.EAST);
    return new SelectionComponent<>() {
      @Override
      public JComponent getUiComponent() {
        return panel;
      }

      @Override
      public void save(final SaveContext context) {
        context.setValue(clientSetting, slider.getValue());
      }

      @Override
      public void resetToDefault() {
        slider.setValue(clientSetting.getDefaultValue().orElse(lo));
      }
    };
  }

  /** About a hundred to a few hundred positions, whatever the range. */
  @VisibleForTesting
  static int sliderStep(final int range) {
    if (range <= 300) {
      return 1;
    }
    if (range <= 600) {
      return 5;
    }
    return range <= 1500 ? 10 : 50;
  }

  private static String formatSliderValue(final int value, final String unit) {
    return unit.isEmpty() ? String.valueOf(value) : value + " " + unit;
  }

  /**
   * An on/off switch, a check box for keyboard and screen readers; the settings window names it by
   * the setting's title next to it.
   */
  static SelectionComponent<JComponent> booleanCheckBox(
      final ClientSetting<Boolean> clientSetting) {
    return new SelectionComponent<>() {
      final JCheckBox checkBox = new ToggleSwitch();

      @Override
      public JComponent getUiComponent() {
        checkBox.setSelected(clientSetting.getValueOrThrow());
        return checkBox;
      }

      @Override
      public void save(final SaveContext context) {
        context.setValue(clientSetting, checkBox.isSelected());
      }

      @Override
      public void resetToDefault() {
        checkBox.setSelected(clientSetting.getDefaultValue().orElse(false));
      }
    };
  }

  /**
   * A button that opens more settings of their own, which save themselves, eg the single sounds;
   * nothing for Done or Reset to do.
   */
  static SelectionComponent<JComponent> button(final String text, final Runnable action) {
    final JButton button = new JButtonBuilder(text).actionListener(action).build();
    return new SelectionComponent<>() {
      @Override
      public JComponent getUiComponent() {
        return button;
      }

      @Override
      public void save(final SaveContext context) {
        // the opened settings save themselves
      }

      @Override
      public void resetToDefault() {
        // the opened settings have their own way back
      }
    };
  }

  private static SelectionComponent<JComponent> selectFile(
      final ClientSetting<Path> clientSetting,
      final SwingComponents.FolderSelectionMode folderSelectionMode) {
    return new SelectionComponent<>() {
      final JTextField field =
          new JTextField(SelectionComponentUiUtils.toString(clientSetting.getValue()), 20);
      final JButton button =
          new JButtonBuilder()
              .title("Change")
              .actionListener(
                  () -> {
                    final String currentValue = field.getText();
                    final Optional<Path> selected =
                        currentValue.isEmpty()
                            ? SwingComponents.showJFileChooser(folderSelectionMode)
                            : SwingComponents.showJFileChooser(
                                folderSelectionMode, Path.of(currentValue));
                    selected.ifPresent(file -> field.setText(file.toAbsolutePath().toString()));
                  })
              .build();

      @Override
      public JComponent getUiComponent() {
        field.setEditable(false);

        return new JPanelBuilder()
            .boxLayoutHorizontal()
            .add(field)
            .addHorizontalStrut(5)
            .add(button)
            .build();
      }

      @Override
      public void save(final SaveContext context) {
        final String value = field.getText();
        context.setValue(clientSetting, value.isEmpty() ? null : Path.of(value));
      }

      @Override
      public void resetToDefault() {
        field.setText(SelectionComponentUiUtils.toString(clientSetting.getDefaultValue()));
      }
    };
  }

  /** Folder selection prompt. */
  static SelectionComponent<JComponent> folderPath(final ClientSetting<Path> clientSetting) {
    return selectFile(clientSetting, SwingComponents.FolderSelectionMode.DIRECTORIES);
  }

  static <T, E> SelectionComponent<JComponent> selectionBox(
      final ClientSetting<T> clientSetting,
      final Class<E> comboBoxItemType,
      final Collection<E> comboBoxItems,
      final Function<T, Optional<E>> convertSettingValueToComboBoxItem,
      final Function<E, T> convertComboBoxItemToSettingValue,
      final Function<E, ?> convertComboBoxItemToDisplayValue) {
    return new SelectionComponent<>() {
      private final JComboBox<E> comboBox = newComboBox();

      private JComboBox<E> newComboBox() {
        final JComboBox<E> comboBox =
            new JComboBox<>() {
              @Serial private static final long serialVersionUID = -2398265713590231245L;

              // all choices of the settings equally wide
              @Override
              public Dimension getPreferredSize() {
                final Dimension size = super.getPreferredSize();
                return new Dimension(Math.max(size.width, COMBO_BOX_WIDTH), size.height);
              }
            };
        comboBoxItems.forEach(comboBox::addItem);
        setComboBoxSelectedItem(comboBox, clientSetting::getValue);
        comboBox.setRenderer(
            new DefaultListCellRenderer() {
              private static final long serialVersionUID = -3094995494539073655L;

              @Override
              public Component getListCellRendererComponent(
                  final JList<?> list,
                  final @Nullable Object value,
                  final int index,
                  final boolean isSelected,
                  final boolean cellHasFocus) {
                return super.getListCellRendererComponent(
                    list,
                    Optional.ofNullable(value)
                        .map(comboBoxItemType::cast)
                        .map(convertComboBoxItemToDisplayValue)
                        .orElse(null),
                    index,
                    isSelected,
                    cellHasFocus);
              }
            });
        return comboBox;
      }

      private void setComboBoxSelectedItem(
          final JComboBox<E> comboBox, final Supplier<Optional<T>> settingValueSupplier) {
        comboBox.setSelectedItem(
            settingValueSupplier.get().flatMap(convertSettingValueToComboBoxItem).orElse(null));
      }

      @Override
      public JComponent getUiComponent() {
        return comboBox;
      }

      @Override
      public void save(final SaveContext context) {
        // nothing is selected when the stored value is not among the items, eg a theme of an
        // older version; closing the settings must not change it then
        Optional.ofNullable(comboBox.getSelectedItem())
            .map(comboBoxItemType::cast)
            .map(convertComboBoxItemToSettingValue)
            .ifPresent(value -> context.setValue(clientSetting, value));
      }

      @Override
      public void resetToDefault() {
        setComboBoxSelectedItem(comboBox, clientSetting::getDefaultValue);
      }
    };
  }

  static SelectionComponent<JComponent> diceRollerOverrideSelection() {
    final JTextField uriField = new JTextFieldBuilder().build();

    final JRadioButton production = new JRadioButton("Production (default)");
    final ActionListener disableCustomField =
        e -> {
          uriField.setText("");
          uriField.setEnabled(false);
        };
    production.addActionListener(disableCustomField);

    final JRadioButton custom = new JRadioButton("Custom");
    custom.addActionListener(e -> uriField.setEnabled(true));

    // set radio button selections
    production.setSelected(
        ClientSetting.diceRollerUri.getValueOrThrow().equals(DiceServerEditor.PRODUCTION_URI));
    custom.setSelected(!production.isSelected());

    uriField.setEnabled(custom.isSelected());
    uriField.setText(
        custom.isSelected() ? ClientSetting.diceRollerUri.getValueOrThrow().toString() : "");

    final ButtonGroup buttonGroup = new ButtonGroup();
    buttonGroup.add(production);
    buttonGroup.add(custom);

    final JPanel choices = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    choices.setOpaque(false);
    choices.add(production);
    choices.add(Box.createHorizontalStrut(GROUP_GAP));
    choices.add(custom);
    final var selectionPanel = newForm(choices, new JLabel("Custom server address"), uriField);

    return new SelectionComponent<>() {
      @Override
      public JComponent getUiComponent() {
        return selectionPanel;
      }

      @Override
      public void save(final SaveContext context) {
        // if custom selected, read a value from the input field
        // an invalid address is reported, so the settings window says so before closing
        if (custom.isSelected()) {
          try {
            final URI uri = new URI(uriField.getText().trim());
            if (!uri.isAbsolute() || uriField.getText().isBlank()) {
              context.reportError(
                  ClientSetting.diceRollerUri, "not a valid address", uriField.getText());
            } else {
              context.setValue(ClientSetting.diceRollerUri, uri);
            }
          } catch (final URISyntaxException e) {
            context.reportError(ClientSetting.diceRollerUri, e.getMessage(), uriField.getText());
          }
        } else {
          context.setValue(ClientSetting.diceRollerUri, DiceServerEditor.PRODUCTION_URI);
        }
      }

      @Override
      public void resetToDefault() {
        production.setSelected(true);
        uriField.setText("");
        uriField.setEnabled(false);
      }
    };
  }

  /**
   * Returns an unscrubbable string containing sensitive data. Use only when absolutely required.
   */
  private static String credentialToString(final Supplier<Optional<char[]>> credentialSupplier) {
    return withSensitiveArrayAndReturn(
        () -> credentialSupplier.get().orElseGet(() -> new char[0]), String::new);
  }

  static SelectionComponent<JComponent> emailSettings(
      final ClientSetting<String> hostSetting,
      final ClientSetting<Integer> portSetting,
      final ClientSetting<Boolean> tlsSetting,
      final ClientSetting<char[]> usernameSetting,
      final ClientSetting<char[]> passwordSetting) {
    return new SelectionComponent<>() {

      private final List<EmailProviderPreset> knownProviders =
          List.of(EmailProviderPreset.GMAIL, EmailProviderPreset.HOTMAIL);

      private final JTextField serverField = new JTextField(hostSetting.getValue().orElse(""), 20);

      private final JSpinner portSpinner =
          new JSpinner(
              new SpinnerNumberModel((int) portSetting.getValue().orElse(465), 0, 65_535, 1));

      private final JCheckBox tlsCheckBox =
          new JCheckBox("SSL/TLS", tlsSetting.getValue().orElse(true));

      private final JTextField usernameField =
          new JTextField(credentialToString(usernameSetting::getValue), 20);

      private final JPasswordField passwordField =
          new JPasswordField(credentialToString(passwordSetting::getValue), 20);

      private final JPanel panel =
          newForm(
              new JLabel("Email server"),
              serverField,
              new JLabel("Port"),
              new JPanelBuilder()
                  .boxLayoutHorizontal()
                  .addLeftJustified(portSpinner)
                  .addHorizontalStrut(GROUP_GAP)
                  .addLeftJustified(tlsCheckBox)
                  .build(),
              new JButtonBuilder()
                  .title("Presets...")
                  .actionListener(
                      () -> {
                        final List<String> selections =
                            knownProviders.stream()
                                .map(EmailProviderPreset::getName)
                                .collect(Collectors.toList());
                        final JComboBox<String> comboBox =
                            JComboBoxBuilder.builder().items(selections).build();
                        if (JOptionPane.showConfirmDialog(
                                this.panel.getParent(),
                                new JPanelBuilder().add(comboBox).build(),
                                "Select a Preset",
                                JOptionPane.OK_CANCEL_OPTION)
                            == JOptionPane.OK_OPTION) {

                          EmailProviderPreset.lookupByName((String) comboBox.getSelectedItem())
                              .ifPresent(
                                  preset -> {
                                    ClientSetting.emailProvider.setValue(preset.getName());

                                    serverField.setText(preset.getServer());
                                    ClientSetting.emailServerHost.setValue(preset.getServer());

                                    portSpinner.setValue(preset.getPort());
                                    ClientSetting.emailServerPort.setValue(preset.getPort());

                                    tlsCheckBox.setSelected(preset.isUseTlsByDefault());
                                    ClientSetting.emailServerSecurity.setValueAndFlush(
                                        preset.isUseTlsByDefault());
                                  });
                        }
                      })
                  .build(),
              new JLabel("Username"),
              usernameField,
              new JLabel("Password"),
              passwordField);

      @Override
      public JComponent getUiComponent() {
        return panel;
      }

      @Override
      public void save(final SaveContext context) {
        context.setValue(hostSetting, Strings.emptyToNull(serverField.getText()));
        context.setValue(portSetting, (Integer) portSpinner.getValue());
        context.setValue(tlsSetting, tlsCheckBox.isSelected());
        final String username = usernameField.getText();
        context.setValue(usernameSetting, username.isEmpty() ? null : username.toCharArray());
        withSensitiveArray(
            passwordField::getPassword,
            password ->
                context.setValue(
                    passwordSetting,
                    (password.length == 0) ? null : password,
                    SaveContext.ValueSensitivity.SENSITIVE));
      }

      @Override
      public void resetToDefault() {
        serverField.setText(hostSetting.getDefaultValue().orElse(""));
        portSpinner.setValue(portSetting.getDefaultValue().orElse(465));
        tlsCheckBox.setSelected(tlsSetting.getDefaultValue().orElse(true));
        usernameField.setText(credentialToString(usernameSetting::getDefaultValue));
        passwordField.setText(credentialToString(passwordSetting::getDefaultValue));
      }
    };
  }

  /**
   * Creates UI Controls to fetch a login token and safely store it in the ClientSettings.
   *
   * @param uidSetting The uid setting used to potentially revoke old tokens
   * @param usernameSetting The setting that stores the username being displayed to the user
   * @param tokenSetting The setting that stores the actual token.
   * @return A SelectionComponent that allows users to easily store their token.
   */
  static SelectionComponent<JComponent> forumPosterSettings(
      final String forumUrl,
      final ClientSetting<Integer> uidSetting,
      final ClientSetting<char[]> usernameSetting,
      final ClientSetting<char[]> tokenSetting) {
    return new SelectionComponent<>() {

      private final JTextField usernameField =
          new JTextFieldBuilder()
              .columns(20)
              .text(usernameSetting.getValue().map(String::new).orElse(""))
              .build();
      private final JPasswordField passwordField = new JPasswordField(20);
      private final JTextField otpField = new JTextField(20);

      private final JPanel mainPanel =
          newForm(
              new JLabel("Username"),
              usernameField,
              new JLabel("Password"),
              passwordField,
              new JLabel("Two-factor code (if the account uses it)"),
              otpField);

      @Override
      public JComponent getUiComponent() {
        return mainPanel;
      }

      @Override
      public void save(final SaveContext context) {
        // Only save when value changed
        if (usernameField
            .getText()
            .equals(usernameSetting.getValue().map(String::new).orElse(""))) {
          return;
        }
        BackgroundTaskRunner.runInBackground(
            "Fetching Login Token...",
            () -> {
              final NodeBbTokenGenerator tokenGenerator = new NodeBbTokenGenerator(forumUrl);
              final Optional<Integer> oldUserId = uidSetting.getValue();
              final Optional<char[]> oldToken = tokenSetting.getValue();
              if (!usernameField.getText().isBlank()) {
                final TokenInfo tokenInfo =
                    tokenGenerator.generateToken(
                        usernameField.getText(),
                        new String(passwordField.getPassword()),
                        Strings.emptyToNull(otpField.getText()));
                context.setValue(uidSetting, tokenInfo.getUserId());

                context.setValue(tokenSetting, tokenInfo.getToken().toCharArray());

                context.setValue(usernameSetting, usernameField.getText().toCharArray());
                // TODO error reporting
              } else {
                context.setValue(usernameSetting, null);
                context.setValue(uidSetting, null);
                context.setValue(tokenSetting, null);
              }

              oldUserId.ifPresent(
                  userId ->
                      oldToken.ifPresent(
                          token -> tokenGenerator.revokeToken(new String(token), userId)));
            });
      }

      @Override
      public void resetToDefault() {
        usernameField.setText("");
        passwordField.setText("");
      }
    };
  }
}
