# Changelog

## [0.17.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.16.0...uxm-lib-v0.17.0) (2026-12-14)


Nothing breaks a caller of 0.16.0. Menus look different: tile titles take colours by meaning and by slot.

### Added

- A tile line that names no colour (`tile: @menu.key`) is painted for its slot, so a menu file names no colour for a
  tile. `MenuContext.slot()` says which slot the item being drawn sits in, so a tile built in code can be painted for
  its slot too, and `Theme.isRoleColour(TextColor)` says whether a colour belongs to one of the theme's roles.
- `EditorSpec.Builder.deleteLore(key)` and `EntityEditorView.Builder.deleteLore(key)` put words under an editor's
  delete button title, such as what deleting removes. An editor without a delete button refuses them.

### Changed

- The menu engine paints a tile title by its meaning first, then by its slot. A title wholly in `bad`, `warn`, `good`
  or `money` takes the theme gradient of that name when the theme holds one; a title in any other role colour takes
  the colour wheel's arc at its slot. A title in a colour no role holds, or only partly coloured, keeps its colours.
  Every tile, list entry, grid cell, editor property and bottom-inventory item is drawn with its slot. A theme with no
  wheel and no meaning gradients draws exactly as before.

## [0.16.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.15.2...uxm-lib-v0.16.0) (2026-12-12)


Nothing breaks a caller of 0.15.2.

### Added

- `EditorSpec.Builder.withoutBack()` builds an editor with no back button, for an editor with nothing behind it,
  such as a settings panel a command opens. The back slot shows the frame, and the Bedrock form has no back button.
  `EditorSpec.hasBack()` says which kind a spec is. Such a spec names no back label or callback, and a delete on it
  is gated in the caller's own handler, because the engine's confirm sends "no" to where the back button would be.

## [0.15.2](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.15.1...uxm-lib-v0.15.2) (2026-12-11)


Nothing breaks a caller of 0.15.1.

### Fixed

- A text input in `chat` mode closes the menu before it sends its prompt. A client cannot open chat over a
  container, so the player had to close the menu first. Closing does not cancel the prompt.
- The property, back and delete buttons of an editor hide the client's own tooltip lines, as menu tiles do. An
  armour or tool icon showed its armour points or attack damage under the editor's lines.

## [0.15.1](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.15.0...uxm-lib-v0.15.1) (2026-12-07)


Nothing breaks a caller of 0.15.0.

### Fixed

- A tile title that colours only part of itself, such as `Level <value>3`, paints its bare words in the title colour.
  The word "Level" read in the client's own purple lore colour.
- A window file whose action list holds a confirm or input step no longer warns at start that nothing answers it.
  The check reads the actions the step runs rather than the step's own head.

## [0.15.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.14.0...uxm-lib-v0.15.0) (2026-12-07)


Nothing breaks a caller of 0.14.0. Use this release instead of 0.14.0: the 0.14.0 upload stopped half way, and
`uxmlib-schematic` and `uxmlib-storage` 0.14.0 cannot be resolved.

### Added

- A word no command takes, or extra words after a command that takes no more, now answers with the commands below
  that point as clickable help lines, the same list a command typed short of its end shows. `/plots nosuch` shows
  the first help page (or the list when help is off), `/plots info now please` the usage of `info`. A greedy
  argument still takes the rest of the line.

### Fixed

- The release job publishes one module at a time and goes on past a version the repository already holds, so a
  refused or repeated upload no longer leaves modules without a pom.

## [0.14.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.13.0...uxm-lib-v0.14.0) (2026-12-06)


Nothing breaks a caller of 0.13.0. A player never sees Brigadier's "Unknown or incomplete command" from an annotated
command, and an operator's own lines can use the theme's roles.

### Added

- A word that cannot end a command now runs: `/plots board`, or a command one argument short, lists the commands
  below it that the sender may use, as clickable help lines. The command's own word, when no bare branch exists,
  shows the first help page (or the list when help is off). The list opens with the new catalog key
  `command.usage-header` (`CommandMessages.usageHeader`, default `<yellow>Usage:`); write it in your language files
  in your own style.
- `LineStyle` and a `Messages` constructor that takes one: `renderLine` paints a line that names no catalog entry
  (a line an operator wrote in a config) with it, in the reader's language, so theme roles such as `<muted>` work in
  operator lines. `Styler::tokens` fits it. Without one a line is drawn as written, as before.

### Fixed

- `DirectBus` no longer closes the socket under a frame it is still writing, so a frame published just before
  `close()` is sent.

## [0.13.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.12.0...uxm-lib-v0.13.0) (2026-11-30)


Nothing breaks a caller of 0.12.0. Region filters and claim gates now see the uxmEssentials guard, the region
protection that replaces WorldGuard on a server running uxmEssentials.

### Added

- `UxmGuardRegionService`: the uxmEssentials guard as a `RegionService`, reached through uxmEssentials' published
  API by reflection. Build is the guard's `break` and `place` actions, interact its `use` and `interact` actions. The
  world-wide region is not a region, as WorldGuard's `__global__` is not, so a point only it covers is wilderness.
  A check that fails while the guard is present answers no.
- `RegionHooks.installed()`: registers WorldGuard, the uxmEssentials guard and Towny when present, so a consumer no
  longer lists providers itself. A plugin whose region names come from staff may want to leave Towny out, since a
  town is named by its founder.
- `UxmGuardClaimProvider`, key `uxmessentials` under `claims.providers`: a guard region whose ground holds the column
  is a claim of its owners and members.

### Fixed

- The build fetches the Treasury API from `repo.codemc.io`; `repo.codemc.org` no longer resolves, so a build with
  no cached copy failed.

## [0.12.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.11.0...uxm-lib-v0.12.0) (2026-11-18)


Nothing breaks a caller of 0.11.0. UXM plugins can now share the `%uxm_<plugin>_<path>%` placeholders side by side.

### Added

- `SharedPlaceholders.join(plugin, prefix, registry)`: one `uxm` PlaceholderAPI expansion that every UXM plugin
  joins with its own prefix (`%uxm_essentials_...%`, `%uxm_chat_...%`). The first plugin registers it and later ones
  join it, across plugins that each shade their own uxmLib. The others keep answering when the plugin that
  registered it is disabled, `/papi reload` keeps it, and a prefix another plugin holds is refused with a log line.
  See `docs/user/integrations.md`.

### Changed

- The direct network's socket threads are platform threads. On Windows, virtual threads that read and write one
  socket could lose a write wakeup, so a frame larger than the socket buffers stalled until the link dropped.
- The direct network broker serves at most 32 connections that have not proved their secret at once, and gives each
  10 seconds to prove it.

### Fixed

- Bedrock form buttons show the texture Bedrock's own pack draws the item with: 1622 of 1658 items are matched from
  a table, where the old name guess missed 1113. Items Bedrock draws as entities (banners, heads, shields) show no
  picture instead of the missing texture.

### Deprecated

- `PlaceholderExpansions.DEFAULT_IDENTIFIER` and `PlaceholderExpansions.register(registry, author, version)`: a
  plugin that registers `uxm` on its own replaces every other UXM plugin's placeholders. Use `SharedPlaceholders`.

## [0.11.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.10.0...uxm-lib-v0.11.0) (2026-11-18)


Nothing breaks a caller of 0.10.0. A board can now draw an offline-mode or Bedrock player's head from the skin the
plugin stored for them.

### Added

- `StoredSkin(value, signature)`: a stored Mojang `textures` value with an optional signature;
  `StoredSkin.unsigned(value)` builds one without a signature.
- A `BoardAnswers` constructor taking `Function<UUID, Optional<StoredSkin>>`, read from memory like the stored heads.
  The existing constructors keep working and pass none.
- `BoardAnswers.headComponent(reader, readerName, request)` answers `head` and `top_<board>_<period>_<n>_head` as
  a head component for a component placeholder. A player with a stored skin is drawn from that skin alone, with no
  name or id for the client to look up. Anyone else is drawn the way the `<head:...>` tag reads its argument, and a
  place nobody holds is the empty head. `answer` and its text are unchanged. See `docs/user/boards.md`.

## [0.10.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.9.0...uxm-lib-v0.10.0) (2026-11-17)

Nothing breaks a caller of 0.9.0. A menu `input:` step can now ask for a secret, and an action handler can escape
the values a player typed with its own function.

### Added

- `secret = true` on a menu `input:` step: the answer is asked in a dialog or an anvil, never in chat or on a sign,
  and a Bedrock player still gets the form. `Continuation.Input` carries the flag (the four-argument constructor
  stays); the loader reads it and the writer writes it back.
- `TextInput.promptResolved(..., boolean secret, ...)`, a seven-argument `MenuTextPrompt.prompt` and
  `MenuTextPrompt.through(Supplier<TextInput>)`. A prompt that does not override the secret form cancels a secret
  step and logs `event=menu_secret_input_unsupported` rather than asking it in chat.
- `MenuActionContext.args(UnaryOperator<String> typed)` and `ActionArguments.resolve(args, ctx, typed)`: one pass
  that runs only typed arguments and typed locals through the caller's function, for a handler that needs another
  escape than MiniMessage (JSON, legacy text). A context built from already filled arguments answers them as they
  are, so escaping them is the builder's job.

### Fixed

- A menu whose title, item name or lore used `%argument_<name>%`, `%input%`, `%drag_*%` or a form field id was
  skipped at load as referencing unknown ids. Misspelled ids are still reported.

## [0.9.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.8.0...uxm-lib-v0.9.0) (2026-11-17)

Upgrading: a menu argument is now drawn as text in a menu line. A plugin that passed markup in an argument on
purpose names it in the new `Menus.open(viewer, id, subject, page, arguments, markupArguments, passthrough)`.
Create the `board_name` table with `name VARCHAR(SqlBoardStore.NAME_LENGTH)` (64). Mark a PIN or password prompt
with `InputRequest.asSecret()`. See `docs/user/items-and-menus.md` and `docs/user/boards.md`.

### Added

- Bedrock without Floodgate: with only Geyser-Spigot installed, `BedrockScreen.forServer` sends Cumulus forms
  through Geyser and `GeyserBedrockDetector` reads the xuid. Floodgate still wins when both are installed.
- `BedrockDetector.forServer(server, fallback)`, `BedrockScreen.forServer(server, fallback)` and `resolving(...)`:
  a plugin can supply its own Bedrock backend when the server has neither Floodgate nor Geyser.
- A relayable form model: `BedrockFormRequest`, `BedrockFormResponse`, `BedrockFormCodec`,
  `RelayedBedrockScreen` over a plugin `Transport`, and `CumulusForms.toForm` for the proxy side.
- `InputRequest.asSecret()`: a secret is asked in a dialog or an anvil, never in chat or on a sign.
  `TextInput.cancel(Player)` drops a pending prompt.
- `NameFill.intoConnected(line, name)` and `intoConnected(line, name, bedrockPrefix)` accept Floodgate-prefixed
  names; `NameFill.isConnectedName`.
- `BoardAnswers.headOf(UUID, String, String emptyHead)`, the instance `head(UUID, String)` and a constructor taking
  stored heads per player.
- `MenuCloseEvent`, fired when a chest menu closes for good or a Bedrock form is dismissed.
- `render.ValueSpot`, `MenuContext.withTypedLocals` / `withMarkupArguments`, `MenuActionContext.written(...)` with
  `textArg()` / `textArgs()`.

### Changed

- Menu arguments, prompt answers, Bedrock form values and `drag_*` values are escaped where they go into a menu line
  and are never read again as a placeholder. They stay raw where they are read as data (materials, amounts,
  conditions, action arguments). Actions resolve in one pass; open actions now also see menu locals.
- The built-in `message:` action draws its argument as text; `command:` is unchanged.
- `LastMenu.LastOpen` gains a `markupArguments` component; the three-argument constructor stays.
- Chat input capture listens to both chat events at the lowest priority, takes the line from the first, then
  cancels and empties both. It is best-effort hiding: use `asSecret()` for a real secret.
- A tap on a Bedrock form view can refresh it, refresh a slot or reset pagination, as a chest view can.
- The two-argument `BoardAnswers.headOf` is deprecated and returns Steve for accounts that are not Mojang accounts.

### Fixed

- Boards drew a stranger's head for an offline-mode or Bedrock holder.
- `SqlBoardStore` kept names over 32 characters only if the column allowed it, and could store a uuid as a name;
  it now keeps names of 1 to 64 characters and skips anything else.
- A skull built by name blocked a server thread on an uncached Mojang lookup, and showed Steve on offline-mode
  servers.
- A captured chat line (a PIN, for example) reached legacy `AsyncPlayerChatEvent` listeners.
- A packet write was left incomplete when a listener cancelled it.

## [0.8.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.7.0...uxm-lib-v0.8.0)

Upgrading: replace `requires(Cmd.permission(node))` and `requires(Cmd.visibility(node))` with `Gate.permission`
and `Gate.visibility`. A tree you register through `CommandRegistrar` is sealed for you; one you hand Paper yourself
goes through `CommandGates.seal` and one `GateVisibility` per plugin. Code that walks a tree to list what a sender
may see asks `CommandGates.shows`, not `canUse`. See `docs/user/commands.md`.

### Added

- `Gate`: who sees a command node and who may use it, kept apart. `Gate.permission`, `Gate.visibility`,
  `Gate.shownTo` (a word for some readers, usable by everyone), `Gate.when` (a condition that is not a permission)
  and `Gate.open`, joined with `and` and `or`. As a requirement a gate always passes, so a player who types a word
  they may not use is answered with the plugin's line instead of Brigadier's "Incorrect argument for command".
- `CommandGates.seal`: every executor and suggestion below a gate asks the gates on its path first and answers a
  refusal with a `CommandGates.Refusal`. `CommandGates.prune`, `visibleSuggestions` and `shows`.
- `GateVisibility`: one listener per plugin that trims each player's command list and the completions the server
  sends of what a gate hides from them.
- `CommandRegistrar.register` with a `Refusal`.

### Changed

- `CommandRegistrar` seals every tree it registers; without a `Refusal` the server's permission message answers.
- The annotation layer renders `@Permission` as gates and refuses with `CommandMessages.noPermission`; a branch's
  executor checks the class node as well as its own.
- A tree with a gate may not redirect: registering one throws.

### Deprecated

- `Cmd.permission` and `Cmd.visibility`: native requirements that answer with Brigadier's text.

## [0.7.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.6.0...uxm-lib-v0.7.0)

### Added

- `BedrockClient` and `BedrockDetector.client(player)`: a Bedrock player's device, input, UI layout, game version
  and language, read from Floodgate or Geyser. `BedrockDetector.namePrefix()` gives the Floodgate name prefix.
- `BedrockScreen.sendSimpleForm` takes an `onClose` callback, and `BedrockScreen.available()` tells whether
  Floodgate or Geyser can send a form at all.
- `PacketPipeline.receive(player, packet)`: hand the server a packet as if the client sent it. It returns false
  when the player has no channel, nothing reads after the pipeline's handler, or the event loop refuses the task.
- `BedrockMenuChoice`: a Bedrock player may choose chest menus over forms, and every plugin on uxmLib reads the
  same choice from the player's data. A write runs on the player's own thread, so it is safe on Folia.

### Changed

- `Menus` and `TextInput` open a form for a Bedrock player only when a form can be sent and the player has not
  chosen chests; otherwise they open the chest or anvil a Java player gets.

## [0.6.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.5.0...uxm-lib-v0.6.0)

### Added

- `FeatureFiles`: a large feature keeps its block in `<block>.conf` beside `config.conf`. `moveOut` takes the
  block out of an older `config.conf` as text with its comment, `bringUpToDate` merges each file's shipped keys
  (catalogues still honoured), and `readInto` lays the files under the config so every key keeps its path.
- `ConfigBackups`: the copy a merge keeps before it writes a file again goes to
  `backups/<name>-<yyyy-MM-dd-HHmmss>.conf` beside the file, the last five of each file.
- `DataFiles.resolve(folder, name)`: what a plugin writes for itself lives under `data/`; an old copy in the
  plugin's folder moves there the first time, with SQLite journal files.
- `StorageSettings.sqliteFile(folder)`: where the SQLite file of a block is.
- `MoneyText.of(money, lines)`: a `format`, `format-one` or short suffix may name an `@` line, drawn in the
  reader's language.

### Changed

- A merge no longer writes `<name>.bak` beside the file; the copy is in `backups/`, and an old `.bak` moves
  there the next time the file is merged. Breaking for a plugin whose log line names `config.conf.bak`.
- A SQLite file named by a `StorageSettings` block lives under `data/` and moves there on the next open. Breaking
  for a plugin that resolves the file path itself: use `StorageSettings.sqliteFile`.

### Fixed

- A command answers in the language the player chose, not the client's (#82).

## [0.5.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.4.0...uxm-lib-v0.5.0) (2026-10-30)


### Changed

- A board word may hold `_` as well: 1 to 32 of `a-z`, `0-9`, `-` and `_`, so a plugin whose ids hold an
  underscore (a job such as `deep_miner`) can name a board after them.
- `BoardAnswers` reads a key from its end: the field, the place and the period are its last parts and the board is
  everything before them. Keys of boards without an underscore answer exactly as before.

## [0.4.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.3.0...uxm-lib-v0.4.0) (2026-10-30)

### Added

- `Leaderboard` takes a `Supplier<List<Board>>` as well as a list, for boards that change while the plugin runs,
  such as one per track an operator configures. A board a reload adds shows from the next refresh; one it takes
  away stops answering at once.
- `BoardText.score(Board, BoardPeriod, long, UUID)`, a default method, so a plugin can show all time another way
  than the periods. `BoardAnswers` asks it for `top_..._value` and `value_...`.

### Changed

- A board word takes 1 to 32 characters (was 16). The plugin's `board_name` column must hold the longest.

## [0.3.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.2.0...uxm-lib-v0.3.0) (2026-10-30)

### Added

- `uxmlib-board`: leaderboards in the grammar every UXM plugin shares. `Board.counter`, `Board.record` and
  `Board.snapshot` (all time only), and `withAllTime` for a counter whose all-time board reads a snapshot.
  `BoardSettings.read(config, "leaderboard")` reads the standard `leaderboard` block. `SqlBoardStore` keeps
  boards in the plugin's own `{prefix}board` and `{prefix}name` tables on SQLite, MySQL, MariaDB and
  PostgreSQL, adding in the database itself so an event for a player who is away is kept. `Leaderboard`,
  `Standings`, `BoardRecorder`, `BoardAnswers` (the `top_`, `rank_`, `value_`, `resets_` and `head`
  placeholders, worded through `BoardText`) and `BoardPresence` (loads scores on pre-login). The module is in
  the BOM and in `uxmlib-all`. See `docs/user/boards.md`.

## [0.2.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.1.0...uxm-lib-v0.2.0) (2026-10-29)

Upgrading: change the imports of `RegionCall`, `GlobalCall`, `OnlinePlayers` and `Hop` to
`com.uxplima.uxmlib.scheduler`, and a `PlaceholderWallet.Reader` of your own to `read(UUID, String)`.
Callers of `CurrencyBuilder` need no change.

### Changed

- `RegionCall`, `GlobalCall`, `OnlinePlayers` and `Hop` moved from `com.uxplima.uxmlib.condition.currency`
  to `com.uxplima.uxmlib.scheduler` in `uxmlib-common`, beside `Scheduler`.
- `PlaceholderWallet.Reader` reads by player id: `read(UUID player, String placeholder)`, so a balance can
  be read for a player who is offline. `ServerPlaceholders` does the same.
- The placeholder, experience and Treasury currencies are built on the wallets of the same name, so a fix
  to a wallet reaches the currency too.
- `TreasuryWallet` never opens an account to read a balance or take; only a payment opens one. A move
  Treasury leaves unanswered within the bound reads as not taken, or as paid, and is logged with the
  account.

### Added

- `PlaceholderWallet` and `TreasuryWallet` take a player id and a `BigDecimal`: `balanceExact`,
  `withdrawExact`, `depositExact` and `reaches`, as `BridgedWallet` already did.
- `PlaceholderWallet.Names`, for a console line that needs the player's name.
- `TakeLocks`: one take at a time per player. A worker thread waits up to 30 seconds; a server thread is
  refused rather than kept waiting.
- `KnownPlayers.ofServer()`: online players first, then the ones on disk, never Mojang.

### Fixed

- Two takes from the same player at once could both pass the balance check on an economy that cannot
  refuse an overdraft itself (EcoBits, a console line). The wallets now take one at a time per player.
- The Treasury currency and wallet had drifted: the wallet opened an account to read a balance and read
  an unanswered payment as refused, so a caller could pay twice.
- The Redis bus opened a connection per subscription; it now shares one.
- The direct bus logs the broker as `host:port`, as the operator wrote it.

## [0.1.0](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.0.2...uxm-lib-v0.1.0) (2026-10-29)

### Added

- Currencies in `uxmlib-condition`: a plugin that prices in several balances at once (Vault, VaultUnlocked, PlayerPoints, EcoBits, Treasury, items, experience, a PlaceholderAPI value or a bridge to another plugin's economy) reads them from a `currencies.conf` the operator writes, in the operator's order, with each currency's own display format (`MoneyText`). A currency whose plugin is missing is listed as not ready instead of failing. See the Currencies section of `docs/user/conditions.md`.
- `uxmlib-network`, a new module that carries messages between the servers of a proxy network: straight through the proxy with a secret per server and every message signed (`DirectBus`, `DirectBroker`), or over Redis (`RedisNetworkBus`). It is part of `uxmlib-all` and `uxmlib-bom`.

### Fixed

- Two takes from one player's balance can no longer both pass when together they are more than the player has, and a server thread never waits on another take. A Treasury call that gets no answer in time is logged with the account and is never paid twice.
- A repeating task's handle now equals the other handles on the same task, so a plugin that removes its task from a map by handle finds it again.
- A nametag goes only to clients that see its player, so it is no longer left floating where a player stood.

## [0.0.2](https://github.com/UXPLIMA/uxm-lib/compare/uxm-lib-v0.0.1...uxm-lib-v0.0.2) (2026-10-27)

### Fixed

- `uxmlib-all` is complete again: 0.0.1 lacks its standalone, sources and javadoc jars because their upload was cut off. The code is the same as 0.0.1; use 0.0.2.

## 0.0.1 (2026-10-27)

### Changed

- Versions restart at 0.0.1. Gradle and Maven order 0.0.1 below the old 0.x releases, so a plugin moving to this line names the version exactly instead of taking the newest.
- The build comes from `uxm-gradle`: every module is published from `repo.uxplima.com` with sources and javadoc jars, and `uxmlib-bom` aligns them.
- The modules emit Java 21 bytecode and compile against Paper 26.3.

### Removed

- The old test suite and the JitPack build. Nothing in the published API changed.
