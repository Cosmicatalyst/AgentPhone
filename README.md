# AgentPhone — Clean Open-Source Minecraft 1.21.11 Fabric Phone Mod

Built specifically for **Cosmic, Falltolizer, and Kazi's** Hitman-style SMP movie — **100% open-source, zero malware, zero telemetry, zero external network calls.**

## Features
- **Tactical Agent Phone (`agentphone:agent_phone`) & Burner Phone (`agentphone:burner_phone`)** — custom pixel-art items + right-click or press **`P`** anytime!
- **Encrypted SMS (`MSG`):** Real-time player-to-player messaging, conversation history, unread counter, and crisp top-right **HUD pop-up toast notifications** + chime sound.
- **Voice Calling (`CALL`) + Full Simple Voice Chat `2.6` Integration:**
  - Dial any online player $\to$ pulsing **Incoming Call HUD banner** (`[Y] Accept`, `[H] Decline`) + ringtone audio + animated ICA waveform + live `MM:SS` call timer!
  - **Real Telephone DSP Filter (`PHONE` / `HD`):** Real-time 300–3,400 Hz bandpass + earpiece compression so callers genuinely sound like a tactical cell phone across any distance or dimension!
  - **3D Spatial Speakerphone (`SPK:ON`):** Radiates the caller's filtered voice around you in 3D positional audio (`14`-block radius) so nearby players can literally overhear the phone call mid-scene!
  - **Call Mute (`MUTE`):** Mutes your outgoing phone mic while keeping normal local proximity chat.
  - **Custom Volume Slider:** Adds an **`AgentPhone Calls`** slider inside Simple Voice Chat's **`V`** menu.
  - **Solo Mic Test (`/phone loopback`):** Test the real telephone filter on your own mic solo before filming!
- **Classified Intel Dossiers (`INTEL`):** Dark ICA-style mission briefing viewer for storyline reveals.
- **Burner Mode (`BURN`):** Spoof your outgoing Caller ID & SMS handle (`GHOST-XXXX` or custom codename like `THE HANDLER`) + 1-click **`WIPE LOGS & BURN DEVICE`** (destroys held Burner Phone with shatter sound and purges local chats!).

## Keybinds
| Key | Action |
|---|---|
| `P` | Open Agent Phone |
| `Y` | Quick-Accept Incoming Call |
| `H` | Quick-Decline / Hang Up Call |

## Director / Filming Commands (`/phone ...`)
- `/phone give` — Gives yourself both the Tactical Agent Phone and Burner Phone.
- `/phone sms "<FromName>" <target|@a> <message>` — Send a scripted SMS from an NPC/Handler!
  - Example: `/phone sms "THE HANDLER" Cosmic Target has acquired the resurrection core.`
- `/phone call "<FromName>" <target>` — Trigger a dramatic scripted incoming call from an NPC/Handler!
- `/phone intel <target|@a> <Title> | <Body text>` — Push a live Classified Intel Dossier + HUD banner!
  - Example: `/phone intel @a OPERATION LAZARUS | Falltolizer was last seen near the containment vault.`
- `/phone burn <target>` — Remotely wipe & shatter a player's Burner Phone mid-scene!

## Installation (Minecraft 1.21.11 + Fabric)
1. Install **Fabric Loader** (`1.21.11`) and **Fabric API** (`1.21.11`).
2. Drop `agentphone-1.0.0.jar` into the `mods/` folder on **both the server and every player's client**.
3. *(Optional, recommended)* Install **Simple Voice Chat** for real cross-map encrypted voice calls!
