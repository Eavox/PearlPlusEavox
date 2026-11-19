# PearlPlus 1.1.20

Run `pp base crew` and `pp on`. Detection follows the plugin switch, including upgrades from an old configuration with autodetection disabled. Players can use public chat or whisper `load crew`.

After reconnect, saved chambers need six seconds of continuous loaded observations. One settled pearl with unknown ownership uses the last recorded owner at that trigger. Conflicting owners block the trigger. Taking over a vacated chamber sends the new owner a private notice.

A rejected or timed-out pull reports the attempted chamber as occupied, empty or unverified. The bot watches the requesting player's position for arrival near that chamber and waits up to twelve seconds after the loader callback before whispering that it could not confirm arrival. Confirmed arrivals trigger the usual public or anonymous announcement. With refill on, the bot aims one spare from a clear side position toward the player while they are still at the chamber. With empty stock it requests a donation once per player. Empty-chamber reminders restart at one and five minutes of observed emptiness after reconnection.

## Earlier releases

**1.1.19**: After the last observed recorded pearl at this base disappears, the bot whispers its owner at one and five minutes of observed emptiness. An occupied main or backup cancels pending reminders. Reminders use the normal random suffix, independently of refill. Disconnects and base resets clear the timers. Both public and whispered `load crew optional extra words` work automatically.


**1.1.18 chamber handoff:** When a different player settles a pearl in a vacated automatic chamber, they inherit the spot. The previous owner's first remaining backup becomes their main. If both players still have physical pearls on the same trigger, it cannot pull them separately and remains blocked.


**Current behavior in 1.1.17**: Set the bot's base with `pp base crew`. Every identifiable player's settled pearl chamber is recorded automatically; `pp allow` is no longer needed. Management commands still use the regular Zenith client whitelist/owner checks. A player's first chamber stays main. On `load crew`, an empty main can fall back to a verified occupied backup; rethrowing at the main restores first priority. Unloaded or uncertain main chambers are not treated as empty. The first save and extra backups while the original is occupied are silent. A newly registered different chamber can trigger a save whisper when the original spot is empty.

`pp list [page]` shows saved spots, main first, and the last observed pearl count for each. `pp reset all` clears every player's locations for the configured base and ignores pearls currently visible at reset. Keep the base name and throw fresh pearls at the new site. Legacy manual loaders can still be explicitly assigned. `pp deny` clears a binding but is no longer a permanent access ban. Player-name arguments suggest online usernames.

`pp refill on/off` now controls automatic single-item drops and the existing once-per-player empty-stock donation request. No yes/no reply is required. The bot checks its position above the actual trigger before dispensing. If the spot is unreachable it skips the drop. The following older version notes describe previous workflows.


Allow selected players to activate registered ZenithProxy pearl loaders through whispers or public chat, without granting account-owner permissions.

## Compatibility and installation

This release targets the current ZenithProxy **1.21.4** API and Java 21 bytecode. Other Minecraft builds are not advertised as supported until tested. Zenith's own runtime requirements still apply.

Build the current JAR with `./gradlew build` or use the matching release asset when published. Copy `build/libs/PearlPlus-1.1.20.jar` into the ZenithProxy `plugins/` directory and replace the old PearlPlus JAR while Zenith is stopped. Keep the plugin configuration.

Use Zenith's **Java release channel**. Run `plugins on` in the **Zenith console**, then restart Zenith and run `plugins list` to confirm PearlPlus loaded. Remove older PearlPlus JARs before restarting, but keep the config.

Build with `./gradlew build` (Windows: `gradlew.bat build`). Place `build/libs/PearlPlus-1.1.19.jar` in the proxy's plugins directory, replacing the old PearlPlus JAR, and restart Zenith. Do not keep both plugin versions installed.

Configuration remains in `plugins/config/pearl-plus.json`. Existing `allowed` UUID lists and `alias=target` entries are preserved. The new `playerNames` map caches display names; older entries show UUIDs until a name is learned from an authorized request or an allow command. Listing never requires a network lookup.

## Management

Commands are available to the account owner and connected Minecraft clients on Zenith's regular whitelist (controlling or spectating). `pp` is an alias for `pearl+`.

```text
pp status
pp on
pp off
pp allow <playerName> <keyword> [pearlId]
pp deny <playerName-or-UUID> <keyword>
pp list [page]
pp base [name]
pp delay <seconds>
pp message <text>
```

For automatic setup, `pp allow Eavox crewbase` authorizes Eavox at that base **before a pearl or loader exists**. `pp list` shows `crewbase (waiting for pearl)` until registration. This does not allow Eavox to log into or control the Zenith bot.

For a manual assignment, register the loader with `pearlLoader add <id> <x> <y> <z>`, then use the explicit third argument: `pp allow Alex Spawn AlexBase`. Omitting the target ID now grants automatic base access instead of assuming a loader ID. Keywords are case-insensitive; target IDs retain their exact case and must already exist. Neither may contain whitespace, control characters or `=`; the maximum is 128 characters.

`pp deny <UUID> <keyword>` works even when profile services are unavailable. `pp list` includes UUIDs and shows five players per page. Very long per-player lists are shortened in the display; the stored permissions are unaffected.

## Loading

Both public chat and whispers work whenever PearlPlus is enabled (`pp on`). Whisper examples:

```text
/w <botName> load
/w <botName> load Spawn
```

Without a keyword, the first valid assigned entry is used. An unassigned keyword is always rejected. Public and whispered load commands accept trailing words after a valid keyword.

Public chat examples (no prefix):

```text
load Spawn
load Spawn randomText
```

Public commands always allow trailing anti-spam text. The old `publicChatEnabled` setting is ignored, and the `pp publicchat` mode switch has been removed. No prefix is required: type `load Spawn` directly. The old `publicChatAffix` setting is ignored, so existing installations need no config edit. Prefixed commands such as `!load Spawn` are no longer accepted.

## Spare pearl after a pull

If the bot has ender pearls when Zenith reports a successful pull, it privately asks that player whether they need one to reset their pearl. Reply `/w <botName> yes` within 60 seconds to drop **one pearl** on the ground at the bot, or `/w <botName> no` to decline. After a drop request, the bot reports whether a matching server inventory decrease was observed, or asks the player to check the ground when confirmation is unavailable; both finish with `stay safe !`. Declining replies `stay safe !`. It never retries an uncertain drop automatically. Public yes/no messages are ignored. Stand near the bot to collect the dropped pearl; it is not placed directly in your inventory.

Offers are single-use and tied to the requesting player. Disable, disconnect or permission revocation cancels them. If inventory is busy, a container is open, someone is controlling the bot, or no pearl remains, it sends a private failure message instead of claiming a drop. Drops use Zenith's inventory manager and recheck the item at execution.

## Completion and request limits

- A load rejection never schedules a completion announcement.
- Announcements begin only after Zenith reports its `Pearl Loaded!` callback. This reports the loader interaction, not independent proof that a player teleported.
- `pp delay 7` waits seven seconds after that callback. The supported range is 0-300 seconds; values outside that range in existing JSON are clamped.
- `pp message Pearl interaction completed for {player} at {time}` accepts spaces. Placeholders: `{player}`, `{pearl}`, `{time}` (proxy host local time). Messages are limited to 256 characters after expansion.
- Whisper-triggered completion announces exactly `Member of Divinity have been pulled` in public chat, without a name or pearl ID. Public-chat requests announce `{player} has been pulled !`.
- `pp message` customizes only the public-request announcement. The old `publicChatSuccessMessage` setting is replaced by `publicPullMessage` so upgrades receive the new default. Whisper announcements stay anonymous.
- Only one PearlPlus request, including its pending public announcement, is active at a time. There is a three-second global request cooldown. Busy/cooldown requests are silently ignored to avoid reply spam.
- Requests expire after 120 seconds without a completion callback and log a timeout. Late callbacks from expired or cancelled requests are ignored.
- Disable, disconnect and permission revocations cancel pending callbacks/announcements immediately. Cancellation does not stop an already-started upstream Baritone operation.
- Completion matching follows the current Zenith callback titles and fails closed if an upstream update changes them.

## Validation

`./gradlew build` compiles, packages and runs regression tests for parsing, permissions, exact target case, request limits and stale-callback invalidation. Live Minecraft/server behavior still needs a smoke test on your proxy: successful load, active-player rejection, missing loader, delayed announcement, and disconnect/disable while waiting.

## Automatic pearl setup (no player command or clicking)

The owner names the bot's current base once and grants access through **PearlPlus's own allow list**. Zenith's login/control whitelist is separate and is never used or modified for this access. For example, in the Zenith console:

```text
pp base Crewbase
pp allow Eavox crewbase
pp on
```

The bot now uses the keyword `crewbase` for each player's own automatically detected pearl. Eavox and another player allowed at that base can both say `load crewbase`; each activates only their assigned chamber. Names are case-insensitive and must be single words (for example `Crewbase` or `Crew_Base`). `pp base` shows the current name. No random/generated player-facing keywords are assigned.

Automatic detection is enabled by default, but waits until a base name has been configured. There is one current base name per bot instance; the bot does not infer base names or geographic regions. Existing manual permissions keep their names. PearlPlus checks visible ender pearls once per second without adding a separate scanning thread.

1. Keep the bot nearby and online while the player throws their pearl into the chamber.
2. The pearl must settle in water or a bubble column beneath a manually usable trapdoor. The trigger must be in the same X/Z block column, at the pearl's block height or up to two blocks higher.
3. With two trapdoors above the pearl, detection selects the **lowest/closest trapdoor**, not the higher one. Solid obstructions and iron trapdoors are rejected.
4. After five seconds of stable observations, the bot saves that trigger in Zenith's pearl-loader config and assigns its owner the configured base keyword, such as `crewbase`. It privately confirms registration. No blocks are clicked during registration.
5. The player can say `load crewbase` in public chat or whisper `/w BotName load crewbase`. Bare `load` still uses their first valid permission, including any older manual entries.

Ownership comes from the server's projectile owner entity ID, matched to a visible player. Unknown owners are never inferred from the nearest player. An old pearl with unavailable ownership cannot be registered automatically; the bot should witness the owner throwing a new pearl. If different owners or an unidentified pearl share the same detected trigger, registration is skipped.

Detection preserves manual permission aliases. It reuses an existing automatic loader at the exact detected spot when no other player owns or has access to it, recovering automatic loaders left behind by older configurations. Manual loaders and conflicting ownership remain protected. The first assigned chamber stays pinned for that player and base, including after loading, rethrowing, and restarting. Later pearls in other chambers are ignored. With no saved assignment, detection considers settled chambers in first-observed order; pearls already present when the bot connects have no known historical throw order. A chamber already registered manually is left alone. Automatic entries are tied to their owner, the configured server address/port and dimension; loading is refused in a different location scope, after removal from the PearlPlus allow list, or when the stored trigger is missing/changed. This does not prove the pearl is still present or that a teleport succeeded.

In releases before 1.1.20, detection had a separate toggle. `pp off` disables both detection and loading. `pp deny` revokes a keyword; access and the remembered automatic registration are removed. An owner can restore automatic access with `pp allow PlayerName crewbase`. The explicit third target-ID argument remains available for manual assignment. Revoking a base keyword also blocks new chambers from automatically restoring that base permission.

To bound work and storage, detection skips scans with more than 256 visible pearls and stores at most 256 automatic chamber registrations. It saves at most one new chamber per second. Automated tests simulate the described layout; the actual chamber still needs an in-game smoke test.

### Upgrading from 1.1.5

Run `pp base Crewbase` after upgrading. Active automatically generated permissions such as `pearl1` are renamed to the base keyword when their chamber is observed again. A revoked permission is not restored. If multiple eligible legacy chambers for one player are visible, choose the intended target explicitly with `pp allow PlayerName crewbase <targetId>` from `pp list`.

### Access changes in 1.1.14

Automatic setup and loading use PearlPlus permissions only. Players do not need to be on Zenith's whitelist, and being on Zenith's whitelist alone grants no pearl access. Existing saved PearlPlus permissions remain valid. `pp deny PlayerName crewbase` (or UUID) removes pending base access and the assigned keyword together. To use manual two-argument grants from older versions, now supply the target explicitly: `pp allow PlayerName keyword targetId`.

### Detection troubleshooting

Run `pp status` to see the configured base, enable flags, visible pearls, visible players with PearlPlus base access, and settled/eligible candidates. `pp base Crewbase` and `pp allow Player Crewbase` must use the same base name. No Zenith login whitelist entry is required. Version 1.1.14 preserves base grants when replacing assignments and uses cached allow-list names when a visible player has no tab-list entry. Optional refill errors no longer block completion cleanup.

Version 1.1.10 added per-player registration blockers to `pp status`: ambiguous chambers, existing loader conflicts, missing saved loaders, capacity limits, busy loading, and registration exceptions. Candidate counts mean the scan passed, not that assignments were saved. Existing loader conflicts remain protected from automatic overwrites.

Version 1.1.11 pins the first assignment and recovers unclaimed automatic loaders at the detected spot. Existing assigned spots take priority over later pearls. No pearl-refill or chat commands changed.

### Outgoing messages

All PearlPlus setup, refill and pull messages share a queue with at least three seconds between submissions. Redundant loading/completion replies were removed. The refill reply window starts when the prompt is submitted. `pp delay` still controls the minimum wait before the public announcement; other queued messages can delay it further. Public-request templates must include `{player}` or fall back to the named default. Whisper pulls announce exactly `Member of Divinity have been pulled`.

`pp status` and console `[Pearl+ chat]` lines show the last message submitted, or a local send failure. Submission is not confirmation that the Minecraft server delivered it: server mute, chat restrictions and spam filters still apply. No automatic retries are added. Since 1.1.16, outgoing PearlPlus chat and whispers receive a random ten-character alphanumeric suffix.

## Refill and donation controls

Owner commands: `pp refill on`, `pp refill off`, `pp refill reset`, and `pp stock`.
The refill switch is saved independently on each bot/base and defaults to on. Off cancels offers, queued refill whispers, and unexecuted drops; pearl loading and public announcements continue.

At zero pearls, a successful pull requests a donation privately instead of offering a spare pearl. A no reply requests a donation when fewer than five remain; a yes reply also requests one if stock is empty (including after dispensing the last pearl). The exact request is `Im low on pearl can you drop me some.` Each player's UUID is asked only once, saved across restarts and on/off toggles. `pp refill reset` clears that history and pending refill interactions. No proximity check is added. `pp stock` counts individual pearls in main inventory, hotbar and offhand, and shows enabled state and the number of players already asked. Offline stock is unavailable.

## Clearing a chamber (1.1.14)

`pp reset PlayerName crew` clears the player's saved location and keeps existing access. `pp deny PlayerName crew` now clears both the saved location and access. After `pp allow PlayerName crew`, throw a fresh pearl while the bot is nearby. Both commands accept UUIDs. Other bases and players stay unchanged. Existing physical pearls and Zenith loader definitions are not deleted. Pearls visible at reset/deny are excluded from re-registration for that player/base, persisted across restarts, so an old pearl cannot immediately undo the reset. A fresh identifiable pearl is required. `pp refill reset` remains a separate donation-history reset.

## Audit fixes (1.1.15)

- Reset/deny now cancels only that player/base's request, queued messages and refill state. Unrelated ownership observations and conversations survive. Already-started upstream loader actions cannot be undone by cancelling callbacks.
- Safe shared-chamber grouping considers all owners before choosing a non-ignored pearl. A fresh pearl no longer gets hidden behind an ignored old pearl belonging to the same player.
- Packet handlers capture ownership evidence at pearl spawn and clear observations on entity removal/disconnect. Names can refresh only when UUID identity matches. Unknown ownership is never inferred from distance or a reused entity ID; old pearls with no reliable owner still need a fresh throw. `pp status` reports unknown owner count.
- Loader recovery requires the saved coordinates for known automatic loaders. Orphan automatic loaders remain recoverable when otherwise safe.
- Each scan builds permission and loader indexes once, skips expensive binding checks for assigned players, and revalidates a candidate before committing. No CPU saving percentage is claimed without live profiling.
- Chat uses a bounded 32-message priority queue (confirmations before optional donations), prunes invalid entries before the cooldown, and exposes discard/rejection counts. A full accepted queue can drain within its 120-second expiry without new traffic. Same-session cancellation does not reset the three-second cooldown.
- Transport write failures are reported; offers/donation history advance only on successful local writes. Writes do not prove server delivery. Inventory receipts use server-originated slot/content updates, not optimistic local cache edits; matching decreases do not prove recipient pickup. No automatic uncertain-drop retries.
- **The 256-pearl cutoff is unchanged.** Detection still stops above it, now with explicit status. The saved-chamber limit is also unchanged.

Validation includes mixed old/new pearls, reset isolation, stale messages, queue overload/priorities, loader movement, ownership continuity, inventory receipt matching and the unchanged cutoff. Live 2b2t verification remains necessary.

## Chat suffixes and client permissions (1.1.16)

Every outgoing PearlPlus public message and whisper ends with a fresh random 10-character alphanumeric string, e.g. `Member of Divinity have been pulled K7mP2xR9aQ`. This includes setup, offers, donation requests, confirmations and rejection whispers. Long bodies are shortened to preserve the command prefix and full suffix within the 256-character protocol limit. The three-second queue cooldown stays active. Zenith may additionally apply its own chat formatting settings.

Players connected to the proxy through Minecraft and present on Zenith's **regular whitelist** can now run every PearlPlus management command, including allow, deny, reset, base, toggles and message settings. This works while controlling or spectating. A spectator-only whitelist entry or a PearlPlus base-access entry alone does not grant management permission. Public server chat and incoming whispers do not execute management commands. Existing terminal, Discord and account-owner checks remain, and permissions for other Zenith commands are unchanged.

Use `/pp allow Player crew`, `/pp deny Player crew`, or `/pp base crew` when Zenith slash commands are enabled; otherwise use your configured Zenith in-game command prefix. This change does not enable Zenith's global setting that lets whitelisted players use all account-owner commands.

Zenith in-game commands must be enabled. Spectator clients also remain subject to Zenith's existing spectator command-routing settings. This release changes PearlPlus authorization, not those global settings.
