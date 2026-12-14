# swing-lib

Swing UI utilities and reusable components. Provides builder-pattern classes for
constructing Swing interfaces, layout helpers, thread-safe dialog utilities, and
a presentation-model event queue. No external Swing dependencies — uses only JDK
(`javax.swing`, `java.awt`) plus `lib/java-extras`.

Consumed by `game-core` and `game-headed`.

## Package Layout

```
org.triplea.swing/           – Builders, utility classes, custom components
org.triplea.swing.jpanel/    – JPanel layout builders (Flow, Border, Grid, BoxLayout, GridBag)
org.triplea.swing.key.binding/ – Key binding system with modifier support
org.triplea.swing.gestures/  – macOS magnification gesture support
org.triplea.ui.events.queue/ – Presentation-model event queue (MVVM-like)
org.triplea.awt/             – OpenFileUtility (desktop URL/file opener)
```

## Builder Pattern

All 20+ builder classes follow a consistent fluent API:

- Setter methods return `this` for chaining.
- Components are created lazily in `build()`.
- `Preconditions` checks validate state before building.
- Optional fields use `Optional.ofNullable()` for conditional application.

Component builders: `JButtonBuilder`, `JLabelBuilder`, `JTextFieldBuilder`,
`JTextAreaBuilder`, `JComboBoxBuilder<E>`, `JTableBuilder<T>`, `JCheckBoxBuilder`,
`JFrameBuilder`, `JDialogBuilder`, `JScrollPaneBuilder`, `JSplitPaneBuilder`,
`JTabbedPaneBuilder`, `JMenuBuilder`, `JMenuItemBuilder`, `JMenuItemCheckBoxBuilder`.

`JDialogBuilder` builds a dialog owned by its parent and places it in the parent's middle once
its size is known.

`DialogBuilder` uses a nested-builder pattern for type-safe confirmation/info dialogs.

`JPanelBuilder` delegates to layout-specific builders (`FlowLayoutBuilder`,
`BorderLayoutBuilder`, `GridLayoutBuilder`, `BoxLayoutBuilder`,
`GridBagLayoutBuilder`) selected by calling the corresponding method
(e.g., `JPanelBuilder.borderLayout()`).

## EDT and Thread Safety

Several classes handle Event Dispatch Thread (EDT) concerns:

- **SwingAction** — `invokeAndWait()`, `invokeAndWaitResult()`, and
  `invokeNowOrLater()` wrap EDT invocation. `of()` factory methods create
  `AbstractAction` instances.
- **EventThreadJOptionPane** — Shows blocking dialogs from non-EDT threads
  using `CountDownLatch`. Handles interrupt cleanup.
- **ViewControllerSwingEventQueue** — UI events publish off-EDT (spawns a new
  thread if called from EDT); controller events publish on-EDT via
  `SwingUtilities.invokeLater()`. Uses `CopyOnWriteArrayList` for listeners.

## Key Binding System (`swing/key/binding/`)

`SwingKeyBinding.addKeyBinding()` registers hotkeys on JFrame/JDialog/JComponent
using `WHEN_IN_FOCUSED_WINDOW` scope. `addKeyBindingWithMetaAndCtrlMasks()` binds
both CTRL+key and META+key for cross-platform support.

Key bindings automatically disable when a text component has focus (tracked via
`KeyboardFocusManager` + `AtomicBoolean` flag) to prevent hotkey triggers during
typing.

Supporting types: `KeyCode` (enum of VK_* constants), `ButtonDownMask` (modifier
enum), `KeyCombination` (immutable KeyCode + ButtonDownMask pair).

## Event Queue (`ui/events/queue/`)

Implements a presentation-model (MVVM-like) pattern with bidirectional
communication between View and Controller:

- **UI → Controller**: publishes full `ViewData` state snapshots.
- **Controller → UI**: publishes `UnaryOperator<ViewData>` mutation functions
  (partial updates without full state replacement).

Interfaces: `ViewClass<>` (UI side), `ViewClassController<>` (controller side),
`ViewData` (marker for immutable presentation models).

`ViewControllerSwingEventQueue` is the concrete implementation managing thread
dispatch.

## Notable Utility Classes

| Class | Purpose |
|---|---|
| `SwingComponents` | Static helpers: dialogs, combo/list models, progress bars, HTML panes, button groups; `newJScrollPane`/`setScrollSpeed` scroll plain panels a text line per wheel notch instead of Swing's 1 px |
| `HelpHint` | The app's one help icon: a small circled "?" in the theme's secondary text colour beside a name; its tool tip shows at once on hover (the app's tool tip delays come back when the pointer leaves or the hint is removed under it), a click or Space shows the text in a popup; accessible name "Help: <topic>", the text as accessible description |
| `TrashIcon` | A small trash can in the button's text color, for an icon button that deletes (rule sets, saved games) |
| `WrappingText` | Read-only label-like text that wraps at the width its layout gives it, never widening the window (preferred width 0) and never higher than its text (maximum height); a font or border set on it stays after a theme change, a font style given to it (eg bold and 2 points larger for a heading) is applied to the new label font, so it follows the text size; setting its text never scrolls a surrounding scroll pane (the caret stays put) |
| `FileChooser` | Native `FileDialog` wrapper (prefers OS-native over `JFileChooser`); auto-appends extensions, overwrite confirmation |
| `AutoCompletion` | Case-insensitive autocomplete for editable `JComboBox`; extends `PlainDocument` with Unicode normalization |
| `DocumentListenerBuilder` | Debounced (100ms) document change listener; ignores paste events |
| `MouseListenerBuilder` | Fluent builder for all 5 mouse events |
| `KeyTypeValidator` | Real-time text field validation with 200ms debounce; runs validation off-EDT, applies result on-EDT |
| `IntTextField` | Integer-only input with range validation and auto-correction on focus loss |
| `Toast` | Fade-out notification window (1s default); checks translucency support |
| `WindowAttention` | Asks for attention to a window while no window of TripleA is active, via `java.awt.Taskbar`: the task bar entry flashes (where windows cannot, the application asks, eg the dock icon bounces) and, where windows have icon badges (Windows), a dot until the window has the focus again; nothing without a task bar. Used for a chat message from another player (game-core `ChatMessagePanel`, game-headed `ChatTabs`) and the start of the player's turn (`TripleAFrame`, setting `alertOnMyTurn`) |
| `CollapsiblePanel` | Expandable/collapsible container with toggle button; Mac-specific UI tweaks |
| `WrapLayout` | `FlowLayout` subclass that wraps components to fit container width |
| `ScrollableJPanel` | `Scrollable` JPanel that stretches horizontally but not vertically (pairs with `WrapLayout`) |
| `ButtonColumn` | Renders a table column as clickable buttons (implements both `TableCellRenderer` and `TableCellEditor`) |
| `JEditorPaneWithClickableLinks` | HTML editor pane that opens hyperlinks via `OpenFileUtility` |
| `SettingPersistence` | Interface contract for boolean setting storage; a `JMenuItemCheckBoxBuilder` check box bound to one always shows the stored value, also after something else changed it |
| `BorderBuilder` | `EmptyBorder` creation with top/left/bottom/right |
| `ProgressDialog` / `ProgressWindow` | Modal and non-modal indeterminate progress indicators |

## Platform-Specific Behavior

- `CollapsiblePanel` adjusts button appearance for native Mac look-and-feel.
- `FileChooser` uses `FileDialog` (native) instead of `JFileChooser`.
- `SwingKeyBinding` binds both CTRL and META modifiers for Mac compatibility.
- `Gestures` provides macOS magnification (pinch-to-zoom) listener support.
