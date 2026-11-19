# 🫧 PearlPlus

Left a pearl at base? Type `load crew` in Minecraft and your ZenithProxy bot pulls you home. The bot remembers whose pearl is in each chamber, even after a reconnect.

**Minecraft 1.21.4 · ZenithProxy Java channel**

[Download PearlPlus for your bot](https://github.com/Eavox/PearlPlusEavox/releases/latest)

## Set up your bot

1. Download the **PearlPlus JAR** from the release assets. In the Zenith console, run `plugins on`, then stop the proxy.
2. Put the JAR in your ZenithProxy `plugins/` folder and start the proxy. If you're updating, replace the old PearlPlus JAR and keep your config so your saved chambers carry over.
3. Bring the bot near your pearl chambers. In the **Zenith console**, run these two commands. Replace `crew` with your base name.

   ```text
   pp base crew
   pp on
   ```

## Pull your first pearl

Throw an ender pearl into your chamber's water or bubble column beneath a wooden trapdoor. Give it a few seconds to settle. The bot records it automatically.

| In Minecraft | What happens |
| --- | --- |
| Type `load crew` in public chat | The bot pulls your pearl and announces your name when it sees you arrive. |
| Whisper `/w BotName load crew` | Same pull. The public announcement keeps your name private. Use the bot's Minecraft name. |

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

</details>
