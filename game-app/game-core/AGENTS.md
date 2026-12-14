# game-core

The core game engine module. Contains the generic turn-based strategy engine framework, the TripleA-specific game implementation, and shared UI components.

## Package Structure

### `games.strategy.engine` — Generic Game Engine
- **`data/`** — Game data model: `GameData` (central state), `Territory`, `Unit`, `GamePlayer`, `GameMap`, `Route`, `Resource`, `UnitType`, `GameSequence`, `Change`; also `data/properties/GameProperties`
- **`delegate/`** — Delegate framework: `IDelegate`, `IDelegateBridge`, `IPersistentDelegate`. Delegates encapsulate logic for one step of a game turn.
- **`framework/`** — Game lifecycle, startup, map management (see [Engine Framework](#engine-framework) below for details)
- **`player/`** — Player abstraction: `Player` interface, `PlayerBridge`
- **`message/`** — Network messaging and remote method invocation (see [Messaging Layer](#messaging-layer) below for details)
- **`random/`** — Dice rolling and random number generation
- **`history/`** — Game history (`History`) and undo support
- **`posted/`** — Play-by-email (PBEM) and play-by-forum (PBF) support; `OpponentQuestion` posts a decision of the other side to the game's thread with the save and, where the player is signed in on the Play by forum page (`NodeBbGameThreads.withSessionOf`), a picture of what the player sees. `pbf/NodeBbForum` lists the two forums as TripleA Mobile's `Forum` does: forums.triplea-game.org (game category 45, Play by Forum) and www.axisandallies.org/forums (Play Boardgames 16, League 29, Tournaments 25, Team Games 33 below 65, browsed with its sort `newest_to_oldest`), each with the name saves keep in `FORUM_POSTER_NAME` and its session setting; `NodeBbGameThreads` browses a category over up to three pages and starts new games in the forum's first category. Every request to axisandallies.org carries the cookie `nbb_human=1` of its proof-of-life plugin, which its Cloudflare rule asks for (its `NodeBbForum.BotProtection`, sent by `NodeBbHttpClients`, also for the login token's posts); no forum client follows a redirect, and a Cloudflare challenge (`cf-mitigated`) is reported as such

### `games.strategy.triplea` — TripleA Implementation
- **`delegate/`** — Game phase delegates (see below for details); also `delegate/battle/` (see `delegate/battle/AGENTS.md` for the battle subsystem — step-based combat resolution, casualty selection, retreat logic)
  - **Hierarchy:** `IDelegate` → `AbstractDelegate` → `BaseTripleADelegate` (fires `TriggerAttachment` before/after each step). Persistent delegates use `BasePersistentDelegate` instead.
  - **Setup:** `InitializationDelegate` (one-time game init — original owners, tech, transported units), `RandomStartDelegate` (Risk-style random territory assignment)
  - **Movement:** `MoveDelegate` (validate/execute unit moves, undo stack), `SpecialMoveDelegate` (paratroopers/airborne from airbases)
  - **Combat:** `BattleDelegate` (orchestrate all battles via `BattleTracker`, scrambling, rockets, bombardment)
  - **Production:** `PurchaseDelegate` (buy units/repairs with resources), `PlaceDelegate` (place produced units), `TechnologyDelegate` (tech research rolls), `TechActivationDelegate` (apply researched tech advances)
  - **Diplomacy:** `PoliticsDelegate` (political actions, relationship changes, alliance chaining), `UserActionDelegate` (custom user-defined actions)
  - **End of turn:** `EndTurnDelegate` (income collection, national objectives, convoy blockades), `EndRoundDelegate` (round-end bookkeeping)
  - **Administration:** `EditDelegate` (persistent — edit game state: add/remove units, change ownership, modify resources)
  - **Variants:** `BidPurchaseDelegate`, `BidPlaceDelegate` (auction mode), `NoPuPurchaseDelegate`, `NoPuEndTurnDelegate` (non-PU games), `NoAirCheckPlaceDelegate` (skip air landing validation)
- **`delegate/remote/`** — Remote interfaces for network play: `IMoveDelegate`, `IBattleDelegate`, `IPurchaseDelegate`, `IAbstractPlaceDelegate`, `ITechDelegate`, `IPoliticsDelegate`, `IUserActionDelegate`, `IEditDelegate`. Each method annotated with `@RemoteActionCode(n)` for serialization.
- **`ai/`** — AI support (~46 files): `AbstractAi` (base class for all AI players). `ai/pro/` contains the default strategic AI — `ProAi` (hard) and its base `AbstractProAi`, plus supporting data models (`ProData`), simulation, logging, and utility classes. `ai/fast/FastAi` (medium, extends `AbstractProAi` with shared calculator). `ai/weak/WeakAi` (easy, legacy AI). The `ai` module (separate from this package) adds FlowFieldAi and DoesNothingAi.
- **`attachments/`** — Unit/territory/player attachments that customize game rules per map
- **`formatter/`** — Display formatting for game data
- **`odds/calculator/`** — Battle odds simulation, and the calculator's UI `BattleCalculatorPanel`: per side a main nation, "Add ally" for further allied nations (`PlayerUnitsPanel`, a column per nation that scrolls inside the dialog) and a spinner per unit type (`UnitPanel`); results with Calculate, Clear and Swap sides on the right (their column has room for a long result before there is one, so nothing moves when results arrive), the simulation options across the bottom. Both calculators take units of several owners per side; as in a real battle, allies on the attacking side only fire with the game option "Allied Air Independent"
- **`Properties.java`** — Game property constants (single file, not a package)
- **`settings/`** — Client settings management; `SettingsWindow` shows a `SettingsPage` below a `BackBar` (the main window's, back to the main menu, or the game window's, back to the game; both with the note that leaving saves), on the left a search field and one button per `SettingType` (Gameplay, In game, Graphics, Audio, Controls, Hotkeys, Online & multiplayer, Advanced; Hotkeys lists the game window's keyboard shortcuts read-only, by group, from the `Hotkey` enum whose keys the bindings in game-headed use, and the search finds them too; In game gathers the map, status bar and notification settings of a game, which the game window's menus no longer have, and its settings button opens them there, `ClientSetting.showSettingsPage(window, section, mapSettings, whenClosed)`, with the game's `MapSetting`s, eg its zoom, as This map at the top), on the right the chosen section's settings under their `SettingGroup` headings, or the settings matching the search. Each setting, bound in `ClientSettingSwingUiBinding`, is a row with title and description on the left and its control (switch, slider, combo box, ...) on the right; a control of several fields (network proxy, e-mail and forum accounts, dice server) is a `SelectionComponentFactory.newForm`: each label above its field, the same gaps and the same width in every form. Below the settings a footer with Reset <section> to defaults and Save, which saves at once (a value that is not valid keeps its old one and says so); the settings are also saved when they are left, also when a closing game window leaves them (`MainFramePages.leavePage`); they open as a page of the main window (`ClientSetting.showSettingsWindow`), in a game as a page of the game window (`ClientSetting.showSettingsPage`, which runs the game's update once they are left)
- **`ui/`** — Swing UI components for gameplay (see [UI Layer](#ui-layer) below for details)
- **`util/`** — Various utility classes

### `org.triplea` — Modern TripleA Modules
- **`game/`** — Client startup, chat integration
- **`sound/`** — Sound/audio management
- **`debug/`** — Debug and error reporting

### `tools.map` — Map Utilities
- **`making/`** — The map creator tools (`MapCreator`): outlines, centers, placements and tiles from a map's picture

## Key Abstractions

- **GameData**: The central state object. All game state flows through this — territories, units, players, resources, production rules, relationships, and game properties.
- **Delegates**: Each game phase has a delegate with a `start()`/`end()` lifecycle. Delegates are defined in game XML, instantiated by reflection, and connected to the engine via `IDelegateBridge`. They mutate state only via `Change` objects through `bridge.addChange()`. Each delegate exposes an `IRemote` interface (e.g., `IMoveDelegate`, `IBattleDelegate`) with `@RemoteActionCode`-annotated methods for network play. Delegates persist state via `saveState()`/`loadState()` for save games.
- **Change / ChangeFactory**: All state mutations are represented as `Change` objects. This enables network synchronization and undo/redo.
- **Attachments**: Name-value pairs attached to units, territories, players, or resources. Maps use these to define custom rules (attack values, movement points, special abilities). See [Attachment System](#attachment-system) below for details.

## Attachment System

The `attachments/` package (~21 files) implements the property system that lets map XML define game rules — unit stats, territory effects, tech bonuses, political actions, victory conditions, and triggers.

### Class Hierarchy

```
IAttachment (interface, in engine/data/)
└── DefaultAttachment (abstract, in engine/data/)
    ├── UnitAttachment
    ├── TerritoryAttachment
    ├── PlayerAttachment
    ├── TechAttachment
    ├── CanalAttachment
    ├── TerritoryEffectAttachment
    ├── RelationshipTypeAttachment
    ├── UnitSupportAttachment
    ├── TechAbilityAttachment
    └── AbstractConditionsAttachment (implements ICondition)
        ├── AbstractRulesAttachment
        │   └── AbstractPlayerRulesAttachment
        │       └── RulesAttachment
        ├── AbstractTriggerAttachment
        │   └── TriggerAttachment
        └── AbstractUserActionAttachment
            ├── PoliticalActionAttachment
            └── UserActionAttachment
```

### Base Classes

- **`IAttachment`** (in `engine/data/`) — Interface extending `Serializable` and `DynamicallyModifiable`. Methods: `validate()`, `getAttachedTo()`, `setAttachedTo()`, `getName()`.
- **`DefaultAttachment`** (in `engine/data/`) — Abstract base. Provides XML string parsing utilities (`getInt()`, `getBool()`, `splitOnColon()`), null-safe collection accessors (`getListProperty()`, `getSetProperty()`, `getMapProperty()`, `getIntegerMapProperty()`), and property access via `getPropertyOrEmpty()`. Collections default to `null` for memory optimization; getters return unmodifiable empty collections when null.
- **`AbstractConditionsAttachment`** — Adds condition evaluation: `conditions` (list of `RulesAttachment`), `conditionType` (AND/OR/numeric range like "2-4"), `invert`, `chance` ("x:y" format). Uses memoized recursive evaluation via `testAllConditionsRecursive()`.
- **`AbstractRulesAttachment`** — Adds territory-based condition evaluation. `getTerritoryListBasedOnInputFromXml()` parses keywords: "controlled", "original", "enemy", "map", "all", etc.
- **`AbstractPlayerRulesAttachment`** — Adds placement/movement restriction properties.
- **`AbstractTriggerAttachment`** — Adds trigger lifecycle: usage limits, round tracking, notification text, `when` (before/after a game step), chance testing.
- **`AbstractUserActionAttachment`** — Adds user-actionable properties: cost (PUs/resources), attempt limits per turn, action acceptance by players.

### Concrete Attachment Classes

**`UnitAttachment`** — Attaches to `UnitType`. The largest attachment (~1000+ lines). Key property groups:
- **Movement**: `movement`, `isAir`, `isSea`, `canBlitz`, `fuelCost`, `movementLimit`, `canNotMoveDuringCombatMove`
- **Combat**: `attack`, `defense`, `attackRolls`, `defenseRolls`, `isMarine`, `artillery`, `canBombard`, `bombardStrength`
- **First-strike/evasion**: `isFirstStrike`, `canEvade`, `canNotTarget`, `canNotBeTargetedBy`, `isDestroyer`
- **Transport**: `transportCapacity`, `transportCost`, `carrierCapacity`, `carrierCost`, `isAirTransport`, `isLandTransport`
- **AA**: `attackAa`, `offensiveAttackAa`, `maxAaAttacks`, `maxRoundsAa`, `typeAa`, `targetsAa`, `isAaForCombatOnly`, `isAaForBombingThisUnitOnly`
- **Bombing**: `isStrategicBomber`, `bombingMaxDieSides`, `bombingBonus`, `bombingTargets`
- **Damage/HP**: `hitPoints`, `canBeDamaged`, `maxDamage`, `maxOperationalDamage`
- **Production**: `canProduceUnits`, `canProduceXUnits`, `createsUnitsList`, `createsResourcesList`
- **Construction**: `isConstruction`, `constructionType`, `requiresUnits`, `consumesUnits`

**`TerritoryAttachment`** — Attaches to `Territory`. Properties:
- **Production/ownership**: `capital`, `production`, `unitProduction`, `originalOwner`, `originalFactory`
- **Territory type**: `isImpassable`, `navalBase`, `airBase`, `kamikazeZone`, `blockadeZone`, `convoyRoute`
- **Effects**: `territoryEffect` (list), `changeUnitOwners`, `captureUnitOnEnteringBy`, `whenCapturedByGoesTo`
- **Resources**: `resources` (ResourceCollection), `victoryCity`
- Key static: `getFirstOwnedCapitalOrFirstUnownedCapital()`

**`PlayerAttachment`** — Attaches to `GamePlayer`. Properties: `vps`, `captureVps`, `retainCapitalNumber`, `giveUnitControl`, `shareTechnology`, `suicideAttackResources`, `suicideAttackTargets`, `placementLimit`, `movementLimit`, `attackingLimit`.

**`RulesAttachment`** — Attaches to `GamePlayer`. Extends `AbstractPlayerRulesAttachment`. Complex condition checking:
- **Tech conditions**: `techs`, `techCount`
- **Territory ownership**: `alliedOwnershipTerritories`, `directOwnershipTerritories`, `alliedExclusionTerritories`, `directExclusionTerritories`, `enemyExclusionTerritories`
- **Presence**: `directPresenceTerritories`, `alliedPresenceTerritories`, `enemyPresenceTerritories`, `unitPresence`
- **Other**: `relationship`, `isAI`, `atWarPlayers`, `destroyedTuv`, `battle`
- Key static: `getNationalObjectives()` filters by "objectiveAttachment" prefix

**`TriggerAttachment`** — Attaches to `GamePlayer`. Extends `AbstractTriggerAttachment`. The event-driven rules engine. Can modify at runtime:
- **Production**: `frontier`, `productionRule`, `purchase`
- **Technology**: `tech`, `availableTech`
- **Units**: `placement` (territory → unit map), `removeUnits`
- **Properties**: `unitProperty`, `territoryProperty`, `playerProperty`, `relationshipTypeProperty`, `territoryEffectProperty` (each with corresponding `*AttachmentName`)
- **Resources**: `resource`, `resourceCount`
- **Relationships**: `relationshipChange`
- **Victory**: `victory`
- **Chaining**: `activateTrigger` (fires other triggers)
- Key statics: `collectAndFireTriggers()`, `collectForAllTriggersMatching()`

**`TechAttachment`** — Attaches to `GamePlayer`. Hardcoded tech flags: `heavyBomber`, `longRangeAir`, `jetPower`, `rocket`, `industrialTechnology`, `superSub`, `destroyerBombard`, `improvedArtillerySupport`, `paratroopers`, `warBonds`, `mechanizedInfantry`, `aaRadar`, `shipyards`. Also `genericTech` (String→Boolean map), `techCost`.

**`TechAbilityAttachment`** — Attaches to `TechAdvance`. Defines bonuses granted by technologies:
- **Combat bonuses**: `attackBonus`, `defenseBonus`, `attackRollsBonus`, `defenseRollsBonus`, `bombingBonus` (all `IntegerMap<UnitType>`)
- **Movement**: `movementBonus`
- **Production**: `productionBonus`, `repairDiscount`, `minimumTerritoryValueForProductionBonus`
- **Rockets**: `rocketDiceNumber`, `rocketDistance`, `rocketNumberPerTerritory`
- **Airborne**: `airborneForces`, `airborneCapacity`, `airborneTypes`, `airborneDistance`, `airborneBases`
- **Abilities**: `unitAbilitiesGained` (UnitType → Set of ability names like `ABILITY_CAN_BLITZ`, `ABILITY_CAN_BOMBARD`)

**`CanalAttachment`** — Attaches to `Territory`. Properties: `canalName`, `landTerritories` (which land territories the canal connects), `excludedUnits`. Validation requires exactly 2 sea zones with the same canal name.

**`TerritoryEffectAttachment`** — Attaches to `TerritoryEffect`. Properties: `combatDefenseEffect`, `combatOffenseEffect` (both `IntegerMap<UnitType>`), `movementCostModifier`, `noBlitz`, `unitsNotAllowed`.

**`RelationshipTypeAttachment`** — Attaches to `RelationshipType`. Defines relationship archetypes (War, Allied, Neutral) and behavioral flags: `canMoveLandUnitsOverOwnedLand`, `canTakeOverOwnedTerritory`, `canMoveThroughCanals`, `alliancesCanChainTogether`, `upkeepCost`, etc. Uses `PROPERTY_DEFAULT`/`PROPERTY_TRUE`/`PROPERTY_FALSE` values.

**`UnitSupportAttachment`** — Attaches to `UnitType`. Defines support bonuses one unit gives to others: `bonus` (magnitude), `bonusType`, `unitType` (supported types), `dice`/`side`, `allied`/`enemy`, `number`, `impArtTech` (requires improved artillery tech). Has `PropertyName` enum defining 15 mutable properties.

**`PoliticalActionAttachment`** — Attaches to `GamePlayer`. Extends `AbstractUserActionAttachment`. Defines political actions with `relationshipChange` (format: "player1:player2:relationshipType").

**`UserActionAttachment`** — Attaches to `GamePlayer`. Extends `AbstractUserActionAttachment`. Defines custom player actions that can fire triggers via `activateTrigger`.

### Utility Classes

- **`FireTriggerParams`** — Value object for trigger firing parameters (before/after, step name, use/test flags).
- **`UnitTypeComparator`** — Sorts unit types by infrastructure, AA, air, sea, attack power, then name.

### XML Loading & Property Parsing

Attachments are loaded from game XML by the parser:
1. Parser reads attachment elements (name, type, options)
2. Instantiates the attachment class, calls `setOptions()` to populate properties
3. Property setters parse colon-delimited strings (`splitOnColon()`), hyphen-delimited ranges, booleans, integers
4. After all attachments loaded, `validate()` is called on each
5. Attachments stored on `Attachable` objects (Territory, UnitType, GamePlayer, etc.) in a `Map<String, IAttachment>`

**Property naming convention**: setter `setPropertyName(String)` for XML parsing, getter `getPropertyName()`, reset `resetPropertyName()`.

### Retrieval Patterns

Each concrete attachment provides a static `get()` method:
- `UnitAttachment.get(UnitType)` — direct lookup
- `TerritoryAttachment.get(Territory)` — returns Optional
- `TriggerAttachment.getTriggers(GamePlayer, Predicate)` — filtered collection
- `RulesAttachment.getNationalObjectives(GamePlayer)` — prefix-filtered ("objectiveAttachment")

## Test Fixtures

This module exposes **test fixtures** used by other modules (notably `ai`, `game-headed` and `smoke-testing`). Key test support:
- `TestMapGameData` enum — loads predefined test maps
- `TestMapGameDataLoader` — utility to load map XML for tests
- Test map XMLs in `src/testFixtures/resources/`

## Compatibility Warnings

- **Save games**: Do NOT rename/delete private fields or change packages of `GameDataComponent` subclasses (Java serialization).
- **Network**: Methods annotated `@RemoteActionCode` (in remote delegate interfaces like `IBattleDelegate`, `IMoveDelegate`) are called over the network — do not change their signatures or method numbers.

## Messaging Layer

The `message/` package implements transparent remote method invocation (RMI) over a hub-spoke network topology. It provides two communication patterns: **Remotes** (one-to-one RPC with return values) and **Channels** (one-to-many broadcast, fire-and-forget).

### Architecture Overview

```
┌─────────────────┐      ┌──────────────────────────────┐      ┌─────────────────┐
│  Client (Spoke)  │◄────►│  Server (Hub)                │◄────►│  Client (Spoke)  │
│                  │      │                              │      │                  │
│ UnifiedMessenger │      │ UnifiedMessenger              │      │ UnifiedMessenger │
│ RemoteMessenger  │      │ + UnifiedMessengerHub         │      │ RemoteMessenger  │
│ ChannelMessenger │      │ RemoteMessenger               │      │ ChannelMessenger │
└─────────────────┘      │ ChannelMessenger              │      └─────────────────┘
                          └──────────────────────────────┘
```

- **`UnifiedMessenger`** — Core engine for both remotes and channels. Manages local endpoints, sends `HubInvoke` messages to the server, and processes incoming `SpokeInvoke`/`SpokeInvocationResults`. On the server node, it also creates a `UnifiedMessengerHub`.
- **`UnifiedMessengerHub`** (server only) — Routes invocations between spokes. Tracks which nodes have endpoint implementors and forwards calls accordingly.
- **`RemoteMessenger`** — One-to-one RPC. `getRemote(name)` returns a Java dynamic proxy; method calls on the proxy are serialized and sent to the single remote implementor, blocking until results return.
- **`ChannelMessenger`** — One-to-many broadcast. `getChannelBroadcaster(name)` returns a proxy that multicasts to all subscribers. Returns immediately (no return value).
- **`Messengers`** (`games.strategy.net`) — Convenience facade combining `IMessenger`, `IRemoteMessenger`, and `IChannelMessenger`. Used throughout the codebase as the primary messaging API.

### How Remote Invocation Works

1. **Proxy creation**: `RemoteMessenger.getRemote()` / `ChannelMessenger.getChannelBroadcaster()` create a Java `Proxy` with `UnifiedInvocationHandler`.
2. **Method interception**: The handler validates all arguments are `Serializable`, creates a `RemoteMethodCall` (endpoint name + method number from `@RemoteActionCode` + args), and sends a `HubInvoke` to the server.
3. **Hub routing**: `UnifiedMessengerHub` looks up which node(s) have implementors for the endpoint, wraps the call in a `SpokeInvoke`, and forwards it.
4. **Execution**: The target `UnifiedMessenger` retrieves the local `EndPoint`, takes a sequence number for ordering, and executes via thread pool (15 threads).
5. **Result return**: Results flow back as `HubInvocationResults` → hub → `SpokeInvocationResults` → caller. The caller blocks on a `CountDownLatch` until results arrive.

For channels (fire-and-forget), step 5 is skipped — `needReturnValues=false` and the caller returns immediately.

### `@RemoteActionCode` and Serialization

`RemoteMethodCall` implements `Externalizable` for compact binary encoding:
- Method identity is a **single byte** (the `@RemoteActionCode` value), not the method name string.
- Argument types are elided when they match the expected parameter types.
- On deserialization, `RemoteMethodCall.resolve(Class)` reconstructs the `Method` object from the method number.

**Never change** a `@RemoteActionCode` value or reuse a number within the same interface — this breaks network compatibility between different client versions.

### Endpoint Lifecycle

- **Registration**: `RemoteMessenger.registerRemote()` / `ChannelMessenger.registerChannelSubscriber()` → `UnifiedMessenger.addImplementor()` → creates local `EndPoint` → sends `HasEndPointImplementor` to hub.
- **Unregistration**: Removes implementor from `EndPoint`; if none remain, sends `NoLongerHasEndPointImplementor` to hub.
- **`EndPoint`** manages a set of local implementors. For single-threaded endpoints (channels), it enforces execution order via sequential numbering (`takeANumber()` / `waitTillCanBeRun()` / `releaseNumber()`).

### Message Type Hierarchy

```
Serializable
├── RemoteMethodCall              (method number + args)
├── RemoteMethodCallResults       (return value or exception)
├── Invoke (abstract)
│   ├── HubInvoke                 (spoke → hub)
│   └── SpokeInvoke               (hub → spoke)
├── InvocationResults (abstract)
│   ├── HubInvocationResults      (spoke → hub)
│   └── SpokeInvocationResults    (hub → spoke)
├── HasEndPointImplementor        (endpoint registration)
└── NoLongerHasEndPointImplementor (endpoint removal)
```

### Threading and Synchronization

- **`endPointMutex`**: Guards the `localEndPoints` map (brief holds for register/unregister).
- **`pendingLock`**: Guards `pendingInvocations` and `results` maps (brief holds for storing/retrieving results).
- **`numberMutex`** (in `EndPoint`): Enforces sequential execution order for single-threaded endpoints (channels).
- **Thread pool**: 15-thread fixed pool executes incoming `SpokeInvoke` messages asynchronously.
- **EDT warning**: `UnifiedInvocationHandler` logs a warning if a blocking network call is made from Swing's Event Dispatch Thread.
- **Connection loss**: `messengerInvalid()` fails all pending invocations with the connection error, unblocking waiting threads.

### Network Transport Layer (`games.strategy.net`)

The messaging layer sits on top of a lower-level network transport:
- **`IMessenger`** — Send `Serializable` messages between nodes. Delivers messages in order per connection.
- **`INode`** / **`Node`** — Identity of a network participant (address + port + display name).
- **`ServerMessenger`** / **`ClientMessenger`** — Server and client implementations using NIO sockets.
- **`nio/`** — NIO socket implementation: `NioSocket`, `NioReader`, `NioWriter`, `Encoder`, `Decoder`.
- **`QuarantineConversation`** — Login/authentication handshake before a client is accepted.
- **`LocalNoOpMessenger`** — Stub for single-player (no network).

## Engine Framework

The `framework/` package (~110 files) manages the game lifecycle — from startup and game selection through network play to save/load. It contains the core `IGame` hierarchy, the startup subsystem, map download management, and supporting UI utilities.

### IGame Hierarchy (Core Lifecycle)

```
IGame (interface)
└── AbstractGame (shared state: GameData, Messengers, Vault, PlayerManager)
    ├── ServerGame (delegate execution, auto-save, random source, step advancement)
    └── ClientGame (syncs state from server via IGameModifiedChannel)
```

- **`IGame`** — Master interface for a running game. Provides access to `GameData`, `Messengers`, `Vault`, `PlayerManager`, random source, and display/sound channels.
- **`AbstractGame`** — Base implementation managing shared state, player bridge setup, and display/sound channel registration.
- **`ServerGame`** — Runs on the host. Executes delegates via `DelegateExecutionManager`, manages auto-save, provides random number generation (regular and delegate-specific), exposes `IServerRemote` for save-game retrieval.
- **`ClientGame`** — Runs on remote clients. Implements `IGameModifiedChannel` to receive state changes broadcast by the server. Step advancement is handled via `IGameStepAdvancer` remote interface.

### Key Framework Classes

- **`GameDataManager`** — Serializes/deserializes game data to GZIP-compressed save files. Handles delegate state, with options for partial serialization (skip history, attachments). `loadGame` logs a failure (a dialog for the player); `loadGameOrThrow` throws instead, always an `IOException` (also when the read data fails to set itself up, the runtime exception as its cause), for callers that say it themselves, eg the Load game page's preview of saves.
- **`IGameLoader`** — Interface for game-specific initialization: `newPlayers()` creates player instances, `startGame()` begins gameplay.
- **`IGameModifiedChannel`** — Broadcast channel for all state changes: `gameDataChanged(Change)`, `stepChanged(...)`, history events.
- **`HistorySynchronizer`** — Maintains a parallel `GameData` copy synced with game history, allowing the UI to browse history independently of the live game.
- **`SaveCatchUp`** — Brings a `ClientGame`'s data up to a newer save of the same game without replacing the data object: replays what the newer save's history adds (nodes and changes, each only ever added to, `History.getNodesAndChangesInSaveOrder`), as a host would have sent it; refuses a save whose history does not continue the shown one. Used for games a remote server plays (game-headed's cross-platform board).
- **`GameDataUtils`** — Serialization utilities: deep clone, byte array conversion, object translation between `GameData` instances.
- **`GameRunner`** — Static constants: `PORT` (3300), `TRIPLEA_HEADLESS` property, `BOT_GAME_HOST_COMMENT`.
- **`LocalPlayers`** — Tracks which `Player` instances are local to the current node (human or AI).
- **`GameState`** — Simple state holder tracking whether the game has started.
- **`GameShutdownRegistry`** — Manages JVM shutdown hooks.
- **`CliProperties`** — Command-line system property names.
- **`VerifiedRandomNumbers`** — Random number verification/tracking.
- **`AutoSaveFileUtils`** / **`HeadlessAutoSaveFileUtils`** — Auto-save file path management for headed/headless modes.
- **`I18nEngineFramework`** / **`I18nResourceBundle`** — Internationalization support.

### Startup Subsystem (~47 files)

The `startup/` package manages everything from game selection through network setup to game launch.

#### Launchers (`startup/launcher/`)

- **`ILauncher`** — Single-method interface: `launch()`.
- **`LocalLauncher`** — Single-computer game. Creates `ServerGame` with `LocalNoOpMessenger`, sets up local players, uses `PlainRandomSource`, runs game in a background thread.
- **`ServerLauncher`** — Network host. Establishes a `GameRelayServer` on port 6000 for P2P relay, uses `CryptoRandomSource`, tracks remote client connections, optionally integrates with the in-game lobby watcher.
- **`LaunchAction`** — Enum of launch modes.
- **`MapNotFoundException`** — Thrown when map files are unavailable.

#### Server/Client Models (`startup/mc/`)

- **`ServerModel`** — Network server state machine. Manages `ServerMessenger`, player-to-node mappings, player enable/disable states, chat, moderator actions, and lobby watcher connections. Creates `ServerLauncher` when all clients are ready.
- **`ClientModel`** — Network client state machine. Connects via `ClientMessenger`, implements `IMessengerErrorListener`, creates `ClientGame` with remote player data, detects headless bot servers.
- **`GameSelector`** — Game selection state holder.
- **`IClientChannel`** / **`IServerStartupRemote`** — Remote interfaces for client/server startup communication.
- **`IRemoteModelListener`** — Observer for model state changes.
- **`IObserverWaitingToJoin`** — Callback for observer join requests.
- **`PlayerDisconnectAction`** — Handles player disconnection scenarios.
- **`ServerConnectionProps`** — Connection configuration (host, port, name, password).
- **`messages/ModeratorMessage`**, **`messages/ModeratorPromoted`** — Moderator action messages.

#### Login & Authentication (`startup/login/`)

- **`ClientLogin`** — Client-side P2P authentication. Prompts for game password via Swing dialog, sends HMAC-SHA512 response to server challenge, includes engine version in handshake.
- **`ClientLoginValidator`** — Server-side password validation.
- **`HmacSha512Authenticator`** — Cryptographic authentication using HMAC-SHA512 challenge-response.
- **`AuthenticationException`** — Authentication failure.

#### Startup UI (`startup/ui/`)

- **`PlayerTypes`** — Enum of player types (Human, various AIs).
- **`ClientOptions`** / **`ServerOptions`** — Game options dialogs for client/server.
- **`InGameLobbyWatcher`** / **`InGameLobbyWatcherWrapper`** — Posts game status to the lobby while a game is running.
- **`panels/main/game/selector/`** — Game file selection UI: `GameSelectorPanel` (the setup screen's left column of fixed width: the map's card with Change map and Load game, which asks through the chooser it is given, in the game client the saved games page; below the card the Resource Modifiers button and the options changed from the game as loaded ("Changed rules", looked at twice a second while showing, as options have no change events); the game's options are a panel of their own, `getOptionsPanel`, with Reset and Rule sets (a popup: a name and ✓ keep the options as one more set, only when they differ from the map's and the name is new, `whyNotSaved` gives the hint; a click on a saved set loads it, its trash can deletes it; kept by `FileBackedGamePropertiesCache`; "Make default" and loading defaults with a map are gone), which the screen shows on a tab, with their count as the bound property `OPTION_COUNT`: a `PropertiesUi` (`newGrouped`: a card per group like Rules, Victory, Dice & battles, by words of the option names, `GameOptionCategory`, in as many columns of one width as the tab holds, each card below the shortest column; an option with an explanation, its description or else the engine's short text keyed by the option's name in `i18n/games/strategy/engine/data/properties/options*.properties` (`GameOptionDescriptions`; a key "* bid" covers every "<nation> bid", of several such keys the longest; a map's own options have none and no icon), shows swing-lib's `HelpHint` "?" beside its name, and the filter also searches these texts; a loaded rule set or Reset shows its values in the editors already shown, `PropertiesUi.refreshValues`, keeping the scroll position; a new layout comes only with another game or kind of screen); the Resource Modifiers button shows each nation's income fields in its row, `ClientSetting.showResourceModifiers`), `GameSelectorModel`, `GameFileSelector`, `SavedGameLoader` (loads a save behind a wait dialog and shows why one failed).
- **`FileBackedGamePropertiesCache`** / **`IGamePropertiesCache`** — Keeps a player's rule sets of a game: its options under a name, as files "Name.ruleSet" in the folder `optionCache/Game.ruleSets`.

#### PBEM/PBF UI (`startup/ui/posted/`)

- **`FormCard`** / **`FormRow`** — The form look of these screens: a card (`setCardStyle`) with a `newSectionLabel` heading, rows 8 px apart and its buttons at the right; a row has its label in a column of one width, the field (or a field with a choice or buttons beside it, outlining only the field) and under it a hint in the secondary color, which wraps instead of widening the form and may change (`setMessages`), or, only after the player typed into the focused field, the error with FlatLaf's error outline (no red labels on an untouched form).
- **`DiceServerEditor`** — The "Dice server" card: both addresses, Register and Test server; a game whose addresses are both set, eg a save, shows them on one line with Change, which shows the fields and buttons again.
- **`HelpTexts`** — Help texts of these screens; `showPlayByForumHelp` shows how play by forum works (short steps, as HTML in a label, scrolling on a low screen), for the setup's and the Play by forum page's How it works.
- **`pbem/`** — Play-by-email: `EmailSenderEditor` + view model (cards "Email" with the provider combo at the top and Send test email, "Subject and recipients", "Turn summary options"; the last two only while a provider is chosen), `EmailProviderPreset` (pre-configured providers like Gmail), `SendTestEmailAction`.
- **`pbf/`** — Play-by-forum: `ForumPosterEditor` + view model, the "Forum" card of the setup: the forum as a compact choice with How it works beside it and the sign-in on one line under it, the game's thread as one row (a new thread's title with "Use an existing thread", or an existing one's address with Choose game..., View thread and "Start a new thread"), username, password, 2FA code, Remember password and Test Post only for the A&A forum without a session, and what each post includes; `test/post/TestPostAction` + progress display; `ForumChoice`, the choice of the forum wherever one is chosen (this setup and game-headed's Play by forum page): a card per forum with its name, a line about it and the sign-in ("Signed in as Ann"), the chosen one outlined and tinted in the accent color; `ForumChoice.newCompact` shows each forum's name only, for a form that says the sign-in itself.

#### Startup Utilities

- **`LobbyWatcherThread`** / **`WatcherThreadMessaging`** — Background thread and messaging for lobby status updates.
- **`SystemPropertyReader`** — JVM property parser.

### Map Management Subsystem (~19 files)

The `map/` package handles map installation, discovery, and downloading.

#### Installed Maps

- **`InstalledMap`** — Represents one installed map. Wraps `MapDescriptionYaml` metadata. Key operations: `findContentRoot()` (locates `polygons.txt` directory), `getGameXmlFilePath(gameName)`, `readGameNotes(gameName)`, `getLastModifiedDate()` (dates the installed version), `isOutOfDate(download)` (that date is before the download's last commit), `findMapSkin(name)` / `getSkinNames()`.
- **`InstalledMapsListing`** — Aggregates all installed maps. Scans the user maps folder, provides sorted game lists, case-insensitive map lookup, game XML path resolution, and identifies out-of-date maps.
- **`file/system/loader/`** — File system access for map loading (3 files).
- **`listing/MapListingFetcher`** — Retrieves available maps from the server.
- **`ZippedMapsExtractor`** — Extracts downloaded map ZIP files, auto-generates `map.yml` if missing.

#### Map Download System (`map/download/`, 26 files)

- **`DownloadCoordinator`** — Singleton managing concurrent downloads. Queue supports max 3 concurrent downloads. Methods: `accept(MapDownloadItem)`, `cancel(MapDownloadItem)`, `pollTerminatedDownloads()`.
- **`DownloadFile`** — Single download state machine (NOT_STARTED → DOWNLOADING → DONE/CANCELLED/FAILED; a failure tells the `DownloadListener`, and `ManagedMapStore` marks the map ERROR). Downloads to temp, extracts, validates, generates `map.yml` if missing, flattens nested folder structure.
- **`DownloadMapsWindow`** — The map browser: a `BackBar` with the title (its link back to the game closes the window; as a page the main window's bar shows instead), then the tabs "Installed" (its `UpdatesBadge` counts maps with updates; first only when there are updates) and "Get more maps"; `TabMembership` fixes the tab of each map when the window opens, so a map installed or uninstalled in it stays in its tab (with its new status and buttons) until the window opens again. Each tab is a `MapList` of its maps sorted by name, split into the maps (~58%) and `MapDetails` (the rest). Above the maps sit the search (name or tags, shared by both tabs), the `MapTagFilter` and the `MapViewSwitch`, an icon button with a menu as in file managers, for the `MapBrowserView` (List, List with pictures, Tiles; kept in `ClientSetting.mapBrowserView`, default list with pictures). Each map is a `MapRow` in that view: compact (one slim line: name and creator, then status and a small button), with picture (preview, name, creator, first sentence of the description, status, tags, buttons) or a tile (large preview, name, creator, short status, tags, small buttons). Every view and the details show the same buttons: Install, Uninstall, Uninstall + Update for outdated maps, or Cancel. Previews are `MapPreviewBox`es; `MapPreviews` loads them in the background, cuts them to the box shape and shrinks them in halving steps plus a bicubic step to the screen's pixels (eg twice the size at 200 % scaling, never more than the picture has), and keeps the most recent ones per size (`Caches`: 144×81 rows, 256×144 tiles, 960×540 details); a picture with too few pixels is shown centered at its size, not blown up. The creator is read loosely from the description ("Author:"/"Creator:" or the first capitalized "by" name); the server's "No description available" placeholder counts as no description. A click selects a map, ctrl-click toggles, shift-click selects a range (`MapSelection`); the bar above the maps (`games.strategy.engine.framework.ui.SelectionBar`, also above the saved games) says how to select several and then offers "Install selected"/"Update selected" and Clear. `MapDetails` shows the lead map with a preview as wide as the column, its name and buttons, and below them, scrolling on their own, the status, versions, size and tags and the full HTML description in the normal text size. A running download shows as a bar on its map's preview (or at the bottom of a compact row) and as a percent in its status, with a Cancel button that stops just that download; downloads go on when the window closes (Done or title-bar X). The footer opens the map creator tools and Eddie's Map Editor (`EddiesMapEditor`, also in the map creator's side panel: a separate one-screen map editor, started where its installer put it, else its download page opens) and imports a map zip from the computer (`ZippedMapsExtractor.importMapZip` extracts a copy, so the player keeps the file, and never over an installed map of the same name). While the main window is showing, its content opens there as a page instead of in this window.
- **`DownloadMapsWindowModel`** / **`DownloadMapsWindowMapsListing`** — Window logic and display data.
- **`ContentReader`** — HTTP file fetcher.
- **`DownloadFileParser`** / **`DownloadFileDescription`** — Download metadata parsing and container.
- **`FileSizeWatcher`** — Reports download progress by watching the size of the downloading file.
- **`DownloadConfiguration`** / **`DownloadListener`** / **`FileSystemAccessStrategy`** — Configuration, callbacks, and I/O abstraction.

### Network UI Actions (`network/ui/`, 6 files)

Remote actions for host game management:
- **`SetMapClientAction`** — Change the current map.
- **`SetPasswordAction`** — Change game password.
- **`ChangeGameToSaveGameClientAction`** — Load a saved game.
- **`ChangeGameOptionsClientAction`** — Modify game settings.
- **`BanPlayerAction`** / **`BootPlayerAction`** — Moderator actions.

### Other Subsystems

- **`ui/background/`** (5 files) — Background task utilities: `BackgroundTaskRunner`, `TaskRunner`, `WaitDialog`, `WaitPanel`, `WaitWindow` — modal progress dialogs for long operations off the EDT.
- **`ui/`** — `GameChooser` (game selection dialog: a search by game or map name, an order by name, by map or recently updated, and the map browser's view button (`MapViewSwitch`, the same `ClientSetting.mapBrowserView`) above the games, which `GameCellRenderer` draws as lines, rows with the map's picture or tiles, the pictures being the installed maps' `preview.png` loaded through `MapPreviews`; on the right a column like the details of the map browser: the chosen game's picture across its width in a `PreviewSlider`, its name and map, then its notes), `GameNotesView` (game instructions display, with its own style sheet: the interface font a bit larger, margins and paragraph spacing), `DefaultGameChooserEntry` (game list entry), `PageHost` and `MainWindowPages` (screens like Settings and Maps open as pages of the game client's main window while it is showing), `BackBar` (the bar at the top of every screen but the main menu: the link back, a painted ← icon without text whose tool tip and accessible name are "Back to <destination>" from the `startup.BackBar.*` keys of the language files (eg "Back to Main menu", "Zurück zu: Hauptmenü"), always at the same place and at least 44×44 px, the bold title, room for actions or a note on the right; Escape and the mouse's back button run the same back while the bar is showing).
- **`save/game/GameDataWriter`** — Writes game data to file.
- **`message/PlayerListing`** — Serializable snapshot of player status: player-to-node mappings, enabled/disabled states, type assignments, game name, round number, alliance order.
- **`system/HttpProxy`** — HTTP proxy configuration.
- **`lookandfeel/`** (2 files) — `LookAndFeel`, `LookAndFeelSwingFrameListener` — UI theme management. `LookAndFeel.setPrimaryButtonStyle()` marks the main action of a screen (eg "Done"); FlatLaf themes paint it like their default button (a quiet fill in the TripleA themes). `setBorderlessButtonStyle()` (secondary links; a click does not focus them, so no focus ring shows unless Tab reaches them), `setSmallStyle()` (compact controls), `setCardStyle()` (raised, rounded panel), `newSectionLabel()` (small heading), `newFooterBorder()` (separator line above a window's buttons) and `getAccentColor()` complete the shared styles; `primary` and `card` are defined in the game client's `FlatLaf.properties`, `small` is built into FlatLaf. The text size setting (`TextSize`) enlarges FlatLaf's default font and applies at once.

### Game Startup Flows

**Local game:**
```
LocalLauncher.launch()
  → GameDataManager loads game data
  → ServerGame created with LocalNoOpMessenger
  → IGameLoader.startGame() begins delegate execution
  → Delegates run on background thread
```

**Network server:**
```
ServerModel → ServerLauncher created
  → GameRelayServer started on port 6000
  → ServerMessenger listens for clients
  → ServerGame created when all clients ready
  → IGameStepAdvancer registered for remote step control
  → CryptoRandomSource provides verified random numbers
```

**Network client:**
```
ClientModel.connect()
  → ClientLogin authenticates (HMAC-SHA512)
  → ClientMessenger joins server
  → GameData received from server
  → ClientGame created, listens on IGameModifiedChannel
  → Server broadcasts state changes to all clients
```

### State Synchronization

All game state mutations flow through `Change` objects:
1. Server delegate calls `bridge.addChange(change)`
2. `ServerGame` applies change to local `GameData`
3. `IGameModifiedChannel` broadcasts `gameDataChanged(change)` to all clients
4. Each `ClientGame` applies the change to its local `GameData` copy
5. `HistorySynchronizer` maintains a separate history-browsable copy

## UI Layer

The `ui/` package (~99 files) provides shared Swing UI components for gameplay. Game-headed extends these with full desktop UI; game-headless stubs them via `HeadlessDisplay`. The UI is organized into several subpackages.

### UiContext — Central UI State

`UiContext` is the master UI context object, created once per game session. It holds:
- Image factories (units, resources, dice, flags, territory effects, map images)
- `MapData` (territory geometry, rendering properties)
- Scale factor and display preferences
- Current player state
- Resource loader for the active map skin
- Window lifecycle management (`isShutDown()`)

Most UI components receive `UiContext` as a constructor parameter.

### Map Rendering System (`screen/`, `screen/drawable/`)

The map is rendered using a **tile-based, layered architecture**.

**Tile System** (5 files in `screen/`):
- **`TileManager`** — Orchestrates tile rendering. Determines which tiles need redrawing, collects `IDrawable` objects for each tile, and composites them in layer order.
- **`Tile`** — Individual 256×256 pixel map tile with bounds and cached image.
- **`UnitsDrawer`** — Renders unit stacks on tiles (flag icons, unit counts, damage markers).
- **`SmallMapImageManager`** — Generates and caches the minimap image.
- **`TerritoryOverLayDrawable`** — Territory highlighting overlays (selection, mouseover).

**Layer System** (17 files in `screen/drawable/`):
All drawables implement `IDrawable`, which defines a `DrawLevel` enum controlling render order (ascending ordinal):

```
DrawLevel (render order, bottom to top):
  BASE_MAP_LEVEL          — BaseMapDrawable (map background image)
  POLYGONS_LEVEL          — LandTerritoryDrawable, SeaZoneOutlineDrawable (territory fills, sea borders)
  RELIEF_LEVEL            — ReliefMapDrawable (3D relief shading)
  TERRITORY_EFFECT_LEVEL  — TerritoryEffectDrawable (special territory effects)
  CAPITOL_MARKER_LEVEL    — CapitolMarkerDrawable, BlockadeZoneDrawable, ConvoyZoneDrawable, KamikazeZoneDrawable
  VC_MARKER_LEVEL         — VcDrawable (victory condition markers)
  DECORATOR_LEVEL         — DecoratorDrawable (composite wrapper)
  TERRITORY_TEXT_LEVEL    — TerritoryNameDrawable (territory names and PU values)
  BATTLE_HIGHLIGHT_LEVEL  — BattleDrawable (battle location highlights)
  UNITS_LEVEL             — (unit stacks, rendered by UnitsDrawer)
  TERRITORY_OVERLAY_LEVEL — (selection/hover highlights)
```

Other drawables: `AbstractDrawable` (base impl), `TerritoryDrawable` (base territory rendering), `MapTileDrawable` (individual tile rendering).

### Map Panel (`panels/map/`)

- **`MapPanel`** — The main interactive map display (extends `ImageScrollerLargeView`). Manages `TileManager`, handles pan/zoom, unit selection, territory highlighting, and route drawing. It also has a keyboard cursor (`MapCursorKey`, keys from `Hotkey`): the first arrow key or Enter puts it on the territory under the mouse, else the capital of the player whose turn it is; the arrow keys move it to the neighbour (`GameMap` neighbours, land and sea) whose centre lies best in that direction (smallest angle, then distance), scrolling the map to keep it in view; it is outlined in the accent colour over a dark halo while the map has the focus. Moving it notifies the listeners as the mouse entering the territory does (status bar, territory tab, a planned move's route). Enter is a Shift left click at its centre (all units there that can move, the destination, placing), Alt+Enter a plain left click on the player's own units there (one unit more; `MapCursorKey.clickedUnits`), Shift+Enter or the menu key a right click beside the units (deselects one); Ctrl+Enter stays Done. `highlightTerritory` (find territory, the unit scroller's highlight) takes a shown cursor along. The map's accessible name says the cursor's territory and its owner.
- **`MapSelectionListener`** — Territory click/hover events.
- **`UnitSelectionListener`** — Unit click events.
- **`MouseOverUnitListener`** — Unit hover detection.
- **`MapRouteDrawer`** — Draws movement routes on the map.
- **`RouteDescription`** — Route path data.

### Root UI Components (`ui/`)

Key classes by functional area:

**Production & Resources:**
- `ProductionPanel`, `EditProductionPanel`, `TabbedProductionPanel` — Unit purchase UI (the window's footer, `ProductionPanel.newFooter`: the totals on the left, the legend of the unit values, Done at the right); the quantities are `games.strategy.ui.ScrollableTextField`s, a field with one more, one less, as many as possible and none as small buttons whose arrows take the theme's text color
- `ProductionRepairPanel` — Unit repair
- `ProductionTabsProperties` — Tab configuration
- `ResourceBar`, `ResourceChooser` — Resource display (the turn guide's resources, without a frame of their own) and selection

**Battle & Combat Display:**
- `BattleDisplay`, `BattleModel`, `BattleStepsPanel` — Battle visualization
- `CasualtySelection` — Casualty selection UI
- `DicePanel`, `DiceChooser` — Dice display and selection

**Player & Territory Info:**
- `StatPanel`, `ExtendedStats` — Player statistics tables (`StatPanel`: per nation PUs, production, units, TUV, VC, VPs, the nation as its flag alone (the map's flag at about a line's height, the name as tool tip and accessible name, `SidePanelTable.newFlagOnlyRenderer`), then a bold total row per alliance of several nations, named; the columns' titles are short, eg "Prod.", their tool tips say what they mean)
- `EconomyPanel`, `TechnologyPanel` — Resources (per nation and alliance the amount and next turn's income, "12 (+5)", under the resource's icon) and technologies (per technology a painted check (`MarkIcon`, as the ✓ glyph is missing from some fonts) or a quiet – for each nation under its flag; the names in full while the longest takes at most two fifths of the panel's width, else all as abbreviations, eg "LRA" for Long Range Aircraft, the full name as tool tip, `SidePanelTable.newShorteningRenderer`)
- `SidePanelTable` — The one look of these three side panel tables: flag and name on the left (Players: the flag alone), values aligned, short titles with tool tips, comfortable rows with stripes and the row under the mouse in the theme's colors, totals in bold; the columns share the panel's width and grow with their content, and the table only scrolls sideways when the panel is narrower than their minimum widths
- `PlayersPanel` — Player list
- `ObjectivePanel`, `ObjectiveSections`, `ObjectiveProperties`, `ObjectiveDummyDelegateBridge` — The objectives tab: per section of the map's `objectives.properties` (with the nation's flag) a heading with "n of m met" below it (never cut at the side panel's narrowest), then a card per objective with a painted mark (`MarkIcon`: a check in a disc of the accent color when met, else a quiet ring), its text wrapping at the panel's width, its status in words and the PUs it pays; `ObjectiveSections` reads and tests them
- `TerritoryDetailPanel` (game-headed), `AdditionalTerritoryDetails` — Territory information
- `PoliticalStateOverview` — Alliance/war status
- `SelectTerritoryComponent` — Territory picker

**Unit Display:**
- `SimpleUnitPanel`, `IndividualUnitPanel`, `IndividualUnitPanelGrouped` — Unit rendering panels
- `UnitChooser`, `PlayerChooser` — Selection dialogs
- `PlaceData`, `PlacementUnitsCollapsiblePanel` — Placement support
- `MapUnitTooltipManager`, `TooltipProperties`, `UnitIconProperties` — Tooltip and icon configuration

**Utility:**
- `UiContext` — Master UI context (see above)
- `MacOsIntegration`, `QuitHandler` — Platform integration
- `MouseDetails` — Mouse event info
- `NotificationMessages`, `PoliticsText`, `UserActionText` — Localized text
- `BottomBar` — Status bar under the map, about the territory under the mouse: its name, owner, production and units as one group from the left, the zoom and status notes at the right
- `FlagDrawMode` — Flag rendering mode
- `VerifiedRandomNumbersDialog` — Verified dice display

### Unit Scroller (`unit/scroller/`, 5 files)

Navigation widget that helps players "scroll through" units that haven't moved yet:
- **`UnitScroller`** — territory icon and the units that can still move (`build`), with the Previous/Next, skip and wake all buttons apart (`buildButtons`; their tool tips name the keys through `Hotkey.withKeys`, as every tool tip with a key should), skip/sleep functionality
- **`UnitScrollerModel`** — Tracks unmoved units across combat and non-combat phases
- **`UnitScrollerIcon`**, **`AvatarPanelFactory`**, **`AvatarCoordinateCalculator`** — Icon rendering

### History (`history/`, 3 files)

- **`HistoryPanel`** — JTree-based UI showing game history (moves, battles, events). Supports expand/collapse, right-click context menu, and integration with `HistoryDetailsPanel`.
- **`HistoryLog`** — Detailed text view dialog for history nodes. Formats moves, battles, dice rolls, and resource changes. Supports verbose logging toggle.
- **`HistoryDetailsPanel`** — Displays details for the selected history node.

### Statistics (`statistics/`, 1 file)

- **`StatisticsDialog`** — Uses XChart library to display player statistics over time in tabbed graphs.

### Menu Bar (`menubar/`: `help/` and `debug/` subdirs)

**Help submenu** (`menubar/help/`, 6 files): `HelpMenu` (builder), `MoveHelpMenu`, `UnitHelpMenu`, `GameNotesMenu`, `UnitStatsTable`, `InformationDialog` (the help windows: owned by the game window and in its middle, never larger than 80 % of the screen, `games.strategy.ui.Util.fitOnScreen`, which the history log uses too).

**Debug submenu** (`menubar/debug/`, 2 files): `AiPlayerDebugAction`, `AiPlayerDebugOption`.

Note: The game window's menus (`TripleAMenuBar`, `FileMenu`, `GameMenu`, etc., behind the icons of the game window's top bar, `GameToolBar`) live in **game-headed**, not game-core. Game-core only provides the help and debug menu content.

### Map Data (`mapdata/`, 3 files)

- **`MapData`** — Central repository for territory geometry and rendering properties (polygons, colors, placement coordinates, scroll wrapping, island detection).
- **`IslandTerritoryFinder`** — Identifies island territories.
- **`PlayerColors`** — Player color management.

### Other Subpackages

- **`display/`** (1 file) — `HeadlessDisplay`: stub `IDisplay` implementation for headless/bot mode.
- **`logic/`** (2 files) — Utility logic for scrolling and route calculation.
- **`panel/move/`** (1 file) — Move panel filter support (shared with game-headed's `MovePanel`).
