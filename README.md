# 🫧 PearlPlus

Left a pearl at base? Type `load <base-name>` in Minecraft and your ZenithProxy bot pulls your pearl to bring you back to that base. The bot remembers whose pearl is in each chamber, even after a reconnect.

**Minecraft 1.21.4 · ZenithProxy Java channel**

[Download PearlPlus for your bot](https://github.com/Eavox/PearlPlusEavox/releases/latest)

## Set up your bot

1. Download the **PearlPlus JAR** from the release assets. In the Zenith console, run `plugins on`, then stop the proxy.
2. Put the JAR in your ZenithProxy `plugins/` folder and start the proxy. If you're updating, replace the old PearlPlus JAR and keep your config so your saved chambers carry over.
3. Bring the bot near your pearl chambers. In the **Zenith console**, run these two commands. Choose a one-word name for your base. Wherever a command shows `<base-name>`, type that name without the angle brackets.

   ```text
   pp base <base-name>
   pp on
   ```

## Pull your first pearl

Throw an ender pearl into your chamber's water or bubble column beneath a wooden trapdoor. Give it a few seconds to settle. Anyone can register their own chamber this way. The bot records the pearl for the player who threw it.

| In Minecraft | What happens |
| --- | --- |
| Type `load <base-name>` in public chat | The bot pulls your pearl and announces your name when it sees you arrive. |
| Whisper `/w <bot-name> load <base-name>` | Same pull. The public announcement keeps your name private. Replace `<bot-name>` with the bot's Minecraft username. |

**Example:** If the admin runs `pp base outpost` in the Zenith console, players type `load outpost` in public chat. If the bot is named `PearlBot`, they can also whisper `/w PearlBot load outpost`.

Your first chamber is your main. If you set a second pearl, it becomes a backup for when the main is empty.

<details>
<summary><strong>Handy bot commands</strong></summary>

Run these in the Zenith console.

| Command | Use it to… |
| --- | --- |
| `pp list` | See whose pearls are saved and which chamber is main. |
| `pp status` | Check what the bot can see if a pearl hasn't registered. |
| `pp refill on` / `pp refill off` | Choose whether the bot drops a spare pearl for arriving players when it has one. |
| `pp stock` | Check how many spare pearls the bot is carrying. |
| `pp reset <player> <base>` | Clear one player's chamber so they can register a fresh pearl. Tells you if nothing was found. |
| `pp reset all` | Clear every player's chamber at the current base. |

</details>

> **Upgrading from 1.1.20:** the `baseAccess` grants are removed, `pp allow` and `pp deny` no longer exist, and any player can register a chamber by throwing a pearl.
