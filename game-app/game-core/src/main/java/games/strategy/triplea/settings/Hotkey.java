package games.strategy.triplea.settings;

import games.strategy.engine.framework.system.SystemProperties;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Map;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.triplea.swing.key.binding.KeyCode;

/**
 * The keyboard shortcuts of the game window. The code that binds a shortcut takes its key from
 * here, so the Hotkeys section of the settings lists the keys that really work; they cannot be
 * changed yet.
 */
public enum Hotkey {
  SAVE(Group.GAME_WINDOW, "Save the game", Modifier.MENU, KeyCode.S),
  POST_TURN(Group.GAME_WINDOW, "Post the turn (email and forum games)", Modifier.MENU, KeyCode.M),
  // Cmd+Q quits on macOS
  LEAVE(Group.GAME_WINDOW, "Leave the game", Modifier.MENU, KeyCode.Q, KeyCode.W),
  DONE(Group.GAME_WINDOW, "Done: end the phase", Modifier.CTRL, KeyCode.ENTER),
  // Cmd+H hides an app on macOS
  SHOW_HISTORY(Group.GAME_WINDOW, "Show the history", Modifier.MENU, KeyCode.H, KeyCode.Y),
  SHOW_GAME(Group.GAME_WINDOW, "Back to the current game", Modifier.MENU, KeyCode.G),
  FIND_TERRITORY(Group.GAME_WINDOW, "Find a territory", Modifier.MENU, KeyCode.F),
  // Cmd+W closes a window on macOS
  POLITICS(Group.GAME_WINDOW, "Open politics", Modifier.MENU, KeyCode.W, KeyCode.O),
  EDIT_MODE(Group.GAME_WINDOW, "Edit mode on or off", Modifier.MENU, KeyCode.E),
  FILE_MENU(Group.GAME_WINDOW, "Open the save menu", Modifier.ALT, KeyCode.F),
  STATISTICS_MENU(Group.GAME_WINDOW, "Open statistics, dice and exports", Modifier.ALT, KeyCode.S),
  NETWORK_MENU(Group.GAME_WINDOW, "Open the network menu (network games)", Modifier.ALT, KeyCode.N),
  HELP_MENU(Group.GAME_WINDOW, "Open the help", Modifier.ALT, KeyCode.H),

  ACTIONS_TAB(Group.SIDE_PANEL, "Show the Actions tab", Modifier.MENU, KeyCode.C),
  TERRITORY_TAB(Group.SIDE_PANEL, "Show the Territory tab", Modifier.MENU, KeyCode.T),
  PLAYERS_TAB(Group.SIDE_PANEL, "Show the Players tab", Modifier.MENU, KeyCode.P),
  // Cmd+Y shows the history on macOS
  TECHNOLOGY_TAB(
      Group.SIDE_PANEL,
      "Show the Technology tab (games with technology)",
      Modifier.MENU,
      KeyCode.Y,
      KeyCode.I),
  RESOURCES_TAB(Group.SIDE_PANEL, "Show the Resources tab", Modifier.MENU, KeyCode.R),
  // Cmd+O opens politics on macOS
  OBJECTIVES_TAB(
      Group.SIDE_PANEL,
      "Show the objectives tab (games with objectives)",
      Modifier.MENU,
      KeyCode.O,
      KeyCode.J),

  ZOOM_IN(Group.MAP, "Zoom in", Modifier.MENU, KeyCode.EQUALS),
  ZOOM_OUT(Group.MAP, "Zoom out", Modifier.MENU, KeyCode.MINUS),
  LOCK_MAP(Group.MAP, "Lock or unlock the map", Modifier.MENU, KeyCode.L),
  MAP_CURSOR_UP(Group.MAP, "Move the map cursor to the territory above", Modifier.NONE, KeyCode.UP),
  MAP_CURSOR_DOWN(
      Group.MAP, "Move the map cursor to the territory below", Modifier.NONE, KeyCode.DOWN),
  MAP_CURSOR_LEFT(
      Group.MAP, "Move the map cursor to the territory on the left", Modifier.NONE, KeyCode.LEFT),
  MAP_CURSOR_RIGHT(
      Group.MAP, "Move the map cursor to the territory on the right", Modifier.NONE, KeyCode.RIGHT),
  MAP_CURSOR_CLICK(
      Group.MAP,
      "Click the map cursor's territory, eg select all its units that can move, move there,"
          + " place there",
      Modifier.NONE,
      KeyCode.ENTER),
  MAP_CURSOR_CLICK_ONE(
      Group.MAP, "Select one more unit in the map cursor's territory", Modifier.ALT, KeyCode.ENTER),
  MAP_CURSOR_RIGHT_CLICK(
      Group.MAP,
      "Right click the map cursor's territory: deselect a unit",
      Modifier.SHIFT,
      KeyCode.ENTER),
  MAP_CURSOR_CONTEXT_MENU(
      Group.MAP,
      "Right click the map cursor's territory (keyboards with a menu key)",
      Modifier.NONE,
      KeyCode.CONTEXT_MENU),
  SCROLL_MAP_UP(Group.MAP, "Scroll the map up (with Ctrl too faster)", Modifier.SHIFT, KeyCode.UP),
  SCROLL_MAP_DOWN(
      Group.MAP, "Scroll the map down (with Ctrl too faster)", Modifier.SHIFT, KeyCode.DOWN),
  SCROLL_MAP_LEFT(
      Group.MAP, "Scroll the map left (with Ctrl too faster)", Modifier.SHIFT, KeyCode.LEFT),
  SCROLL_MAP_RIGHT(
      Group.MAP, "Scroll the map right (with Ctrl too faster)", Modifier.SHIFT, KeyCode.RIGHT),

  NEXT_UNITS(Group.MOVING, "Next units that can move", Modifier.NONE, KeyCode.PERIOD),
  PREVIOUS_UNITS(Group.MOVING, "Previous units that can move", Modifier.NONE, KeyCode.COMMA),
  SKIP_UNITS(Group.MOVING, "Skip these units", Modifier.NONE, KeyCode.S),
  HIGHLIGHT_MOVABLE(Group.MOVING, "Highlight the units that can move", Modifier.NONE, KeyCode.F),
  UNDO_MOVES(Group.MOVING, "Undo the moves of the highlighted units", Modifier.NONE, KeyCode.U),
  CANCEL_MOVE(Group.MOVING, "Cancel the move being made", Modifier.NONE, KeyCode.ESCAPE),

  CONTINUE_BATTLE(Group.BATTLE, "Continue the battle", Modifier.NONE, KeyCode.SPACE),

  BATTLE_CALCULATOR(
      Group.BATTLE_CALCULATOR, "Open the battle calculator", Modifier.MENU, KeyCode.B),
  ADD_ATTACKERS(
      Group.BATTLE_CALCULATOR,
      "Add the territory's attackers to the calculator, opening it if needed",
      Modifier.MENU,
      KeyCode.A),
  ADD_DEFENDERS(
      Group.BATTLE_CALCULATOR,
      "Add the territory's defenders to the calculator, opening it if needed",
      Modifier.MENU,
      KeyCode.D);

  // the keys with a name in English, as the rest of the list, not in the system's language
  private static final Map<KeyCode, String> SYMBOLS =
      Map.ofEntries(
          Map.entry(KeyCode.PERIOD, "."),
          Map.entry(KeyCode.COMMA, ","),
          Map.entry(KeyCode.EQUALS, "="),
          Map.entry(KeyCode.MINUS, "-"),
          Map.entry(KeyCode.ENTER, "Enter"),
          Map.entry(KeyCode.SPACE, "Space"),
          Map.entry(KeyCode.ESCAPE, "Escape"),
          Map.entry(KeyCode.UP, "Up"),
          Map.entry(KeyCode.DOWN, "Down"),
          Map.entry(KeyCode.LEFT, "Left"),
          Map.entry(KeyCode.RIGHT, "Right"),
          Map.entry(KeyCode.CONTEXT_MENU, "Menu key"));

  @Getter(AccessLevel.PACKAGE)
  private final Group group;

  @Getter(AccessLevel.PACKAGE)
  private final String action;

  private final Modifier modifier;
  private final KeyCode key;
  private final KeyCode macKey;

  Hotkey(final Group group, final String action, final Modifier modifier, final KeyCode key) {
    this(group, action, modifier, key, key);
  }

  Hotkey(
      final Group group,
      final String action,
      final Modifier modifier,
      final KeyCode key,
      final KeyCode macKey) {
    this.group = group;
    this.action = action;
    this.modifier = modifier;
    this.key = key;
    this.macKey = macKey;
  }

  /** The key to bind on this platform; the modifier is the binding's, as {@link #getKeys} says. */
  public KeyCode getKey() {
    return SystemProperties.isMac() ? macKey : key;
  }

  /** Whether the event is this key with exactly this modifier, for code that reads key events. */
  public boolean matches(final KeyEvent event) {
    final int modifiers =
        event.getModifiersEx()
            & (InputEvent.SHIFT_DOWN_MASK
                | InputEvent.CTRL_DOWN_MASK
                | InputEvent.ALT_DOWN_MASK
                | InputEvent.META_DOWN_MASK);
    return event.getKeyCode() == getKey().getInputEventCode() && modifiers == modifier.getMask();
  }

  /**
   * A tool tip naming the keys after what they do, eg "Open the battle calculator (Ctrl+B)": the
   * keys that really work on this platform, never a text of their own that can be wrong.
   */
  public String withKeys(final String text) {
    return text + " (" + getKeys() + ")";
  }

  /** The key combination as players read it on this platform, eg "Ctrl+B", on macOS "Cmd+B". */
  String getKeys() {
    final KeyCode platformKey = getKey();
    final String keyText =
        SYMBOLS.getOrDefault(platformKey, KeyEvent.getKeyText(platformKey.getInputEventCode()));
    final String modifierText = modifier.getText();
    return modifierText.isEmpty() ? keyText : modifierText + "+" + keyText;
  }

  /** The headings of the Hotkeys section, in this order. */
  @AllArgsConstructor
  @Getter
  enum Group {
    GAME_WINDOW("Game window"),
    SIDE_PANEL("Tabs of the side panel"),
    MAP("Map"),
    MOVING("Moving units"),
    BATTLE("Battle"),
    BATTLE_CALCULATOR("Battle calculator");

    private final String title;
  }

  private enum Modifier {
    NONE,
    /** The platform's menu shortcut key: Ctrl, Cmd on macOS. */
    MENU,
    CTRL,
    ALT,
    SHIFT;

    String getText() {
      return switch (this) {
        case NONE -> "";
        case MENU -> SystemProperties.isMac() ? "Cmd" : "Ctrl";
        case CTRL -> "Ctrl";
        case ALT -> "Alt";
        case SHIFT -> "Shift";
        default -> throw new IllegalStateException("unknown modifier " + this);
      };
    }

    int getMask() {
      return switch (this) {
        case NONE -> 0;
        case MENU ->
            SystemProperties.isMac() ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
        case CTRL -> InputEvent.CTRL_DOWN_MASK;
        case ALT -> InputEvent.ALT_DOWN_MASK;
        case SHIFT -> InputEvent.SHIFT_DOWN_MASK;
        default -> throw new IllegalStateException("unknown modifier " + this);
      };
    }
  }
}
