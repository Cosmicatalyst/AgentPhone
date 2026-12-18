# AgentPhone v3.0.0 — Clean Open-Source Minecraft 1.21.11 Fabric Phone, 3D Hacker Laptop, Hitmen & Animated Breach Mod

Built specifically for **Cosmic, Falltolizer, and Kazi's** Hitman-style SMP movie — **100% open-source, zero malware, zero telemetry, zero external network calls.**

## What's New in `v3.0.0`
- **Hard Animated Multi-Stage Hacking Minigame (`ICE Firewall Breach`):**
  - No more 1-click hacks! Every exploit launches an animated cyber-breach with **falling Matrix Hex Rain**, **RSA-4096 handshake bar**, **timed 4×4 Hex Cipher Matrix** (wrong clicks raise ICE Trace % and scramble the grid!), and an **oscillating Signal Timing Lock** (`[SPACE]` inside the shrinking emerald zone!) followed by an animated **`ACCESS GRANTED`** decryption cascade!
  - Difficulty scales from **ICE-1** (CCTV) $\to$ **ICE-2** (ATM Jackpot) $\to$ **ICE-3** (GPS Trace & EMP Blackout) $\to$ **ICE-4** (Bank Siphon, auto-scrambling grid!).
- **Hire Hitmen (`> HITMAN` Contract Dispatch):**
  - **NPC Hitman (`$500`):** Spawns a black-suited **`[ICA HITMAN] Agent 47`** armed with an ICA Combat Blade to stalk and hunt your target, flashing a chilling `CONTRACT OPEN ON YOU` red alert!
  - **Player-Claimable Bounty (`$500` or custom `bounty <player> <amount>`):** Broadcasts an ICA Hit Contract dossier — whoever eliminates the target automatically receives the full bounty wired into their Bank account!
- **True 3D Wall-Mounted Security Cameras + NON-Spectator Live Motorized CCTV:**
  - Rebuilt `agentphone:security_camera` as a sleek **3D angled CCTV camera** (wall bracket, pivot arm, tilted lens housing, sun visor hood, glowing REC LED, directional hitbox).
  - Hijacking a camera **NO LONGER uses Spectator Mode** — locks your view directly to an invisible **motorized panning CCTV lens** while keeping your exact Survival/Creative gamemode (`[H]` or `[SHIFT]` safely returns you!).
- **GPS Trace is Now Laptop-Only:** Removed from Phone `HACK` — Phone handles light field breaches (ATM & CCTV), while **GPS Trace, EMP Blackout, Bank Siphon, and Hitman Contracts** require the **3D Hacker Laptop**!
- **Fixed & Polished Laptop Cyber-Deck UI:** Pixel-accurate non-overlapping header/cards/Darknet descriptions + animated radar scanline + live CPU/TOR telemetry + realistic CLI (`nmap`, `probe`, `breach <target>`, `hitman`, `bounty`, `spoof`)!

## Also Included from `v2.x`
- **NEW! 3D Tactical Hacker Laptop (`agentphone:hacker_laptop`) & Widescreen Cyber-Deck Terminal:**
  - **Custom 3D Open-Laptop Block Model:** Place it on any desk/table (angled glowing green terminal screen, backlit emerald keyboard, metallic hinge, glowing emblem on the back lid!) — right-click the placed laptop **or right-click it in mid-air** to open the widescreen **AGENT-DECK** terminal!
  - **Interactive Hacker Command-Line Shell (`> SHELL`):** Type real working commands (`help`, `scan`, `cctv <CAM-ID>`, `jackpot`, `blackout`, `trace <player>`, `siphon <player>`, `spoof <player> <msg>`, `clear`) or hit 1-click macro buttons!
  - **Laptop-Exclusive Exploits:**
    - **`EMP BLACKOUT (24m)`:** Cuts the local power grid, blasting nearby players within 24 blocks with 5 seconds of dramatic Darkness/Blindness + power-down sound!
    - **`BANK SIPHON ($150)`:** Remotely extracts `$150` from an online player's Bank account via TOR proxy (30s cooldown) and flashes an `INTRUSION ALERT` on the victim's HUD!
    - **`spoof <player> <msg>`:** Sends anonymous proxy SMS directly from the terminal.
  - **Widescreen Surveillance Matrix (`> CCTV`), Classified Intel Archive (`> INTEL`), & Full-Width Darknet (`> DARKNET`)** including the new Laptop-exclusive useless item: **Quantum USB Drive (`$777` — 47 TB of encrypted Rickrolls)**!
- **Crisp Pixel-Art Assets:** Rebuilt high-contrast shaded 16×16 pixel-art textures for the **Agent Phone**, **Burner Phone**, **$100 Cash Stack**, **ATM Block**, and **Security Camera Block**.
- **Lock Screen + PIN Password + Live Timing:**
  - Sleek tactical lock screen with live real-world clock (`HH:mm:ss`), date, and **Minecraft World Day & Time** (`DAY X · HH:MM MC`).
  - Default PIN is **`0047`** — change your 4–6 digit PIN or lock/unlock anytime in the **`PIN`** app.
- **ATM Block (`agentphone:atm`) + $100 Cash (`agentphone:cash_bill`) + Banking App (`BANK`):**
  - Place an **ATM** anywhere and right-click it to open the Banking app.
  - **Deposit** held `$100` bills into your account, **Withdraw** to physically dispense `$100` cash stacks out of the ATM (or into your inventory), and **Wire Transfer** money to any online player!
- **Contacts App (`CONTACTS`):** Online agents + custom saved contacts with 1-tap `SMS` and `CALL` buttons.
- **Map & Waypoints App (`MAP`):** Live GPS `(X, Y, Z)` readout, save/delete custom waypoints, persistent HUD distance tracker, and **Share Pin** to send coordinates straight to another player's phone!
- **Tactical Camera App (`CAM`):** Full-screen 4K viewfinder HUD overlay — press **`Y`** to snap a real Minecraft screenshot (with white flash + shutter sound) and **`H`** to exit viewfinder mode.
- **Watch Dogs Hacking Suite (`HACK`) + Security Camera Block (`agentphone:security_camera`):**
  - Place **Security Cameras** anywhere (`CAM-01`, renameable with `/phone camname <name>`).
  - **Hijack CCTV Feed:** Remotely jump into live Spectator CCTV vision inside any placed camera with a green scanline `● REC` HUD overlay (press **`H`** to safely snap back to your body, dimension, and gamemode!).
  - **Jackpot Nearby ATM:** Hack the nearest ATM within 10 blocks (15s cooldown) to spit out **$500** (`5× $100` cash stacks) onto the floor!
  - **Trace Target GPS:** Triangulate an online player's live `(X, Y, Z)` + distance and auto-pin them to your Map.
- **Useless Dark-Web Black Market (`DARKNET`):** Comedic ICA Underground shop that charges real Bank `$` for 6 gloriously useless custom-lore gag items (*Tactical Brick*, *47's Rubber Duck*, *Certified Ping-Pong Paddle*, *Suspiciously Expensive Dirt*, *Broken Invisible Cloak*, and *Fake Resurrection Potion*).
- **Encrypted SMS (`MSG`) + Full Simple Voice Chat `2.6` Calling (`CALL`):**
  - Real-time **300–3,400 Hz telephone bandpass DSP** (`PHONE`/`HD` toggle), **3D Spatial Speakerphone (`SPK:ON`)**, **Call Mute (`MUTE`)**, custom SVC **`AgentPhone Calls`** volume slider, and solo mic test (`/phone loopback`).
- **Classified Intel Dossiers (`INTEL`) & Burner Mode (`BURN`):** Storyline mission briefings + spoofed Caller ID (`GHOST-XXXX` / custom codename) + 1-click self-destruct wipe!

## Keybinds
| Key | Action |
|---|---|
| `P` | Open Agent Phone |
| `Y` | Accept Incoming Call / **Take Photo** (in Camera viewfinder) |
| `H` | Decline or Hang Up Call / **Exit Camera Viewfinder** / **Exit Hacked CCTV Feed** |

## Director & Utility Commands (`/phone ...`)
- `/phone give` — Gives the full filming kit (Agent Phone, Burner Phone, **3D Hacker Laptop**, ATM block, 4× Security Cameras, `$500` Cash).
- `/phone money <player> <amount>` — Grant or deduct Bank `$` from a player.
- `/phone camname <name>` — Rename your most recently placed Security Camera (e.g. `/phone camname VAULT-DOOR`).
- `/phone sms "<FromName>" <target|@a> <message>` — Send a scripted SMS from an NPC/Handler.
- `/phone call "<FromName>" <target>` — Trigger a scripted incoming call from an NPC/Handler.
- `/phone intel <target|@a> <Title> | <Body text>` — Push a live Classified Intel Dossier + HUD banner.
- `/phone burn <target>` — Remotely wipe & shatter a player's Burner Phone mid-scene.
- `/phone loopback` — Solo-test the real-time Simple Voice Chat telephone filter on your own mic.

## Installation (Minecraft 1.21.11 + Fabric)
1. Install **Fabric Loader** (`1.21.11`) and **Fabric API** (`1.21.11`).
2. Drop `agentphone-3.0.0.jar` into the `mods/` folder on **both the server and every player's client**.
3. *(Recommended)* Install **Simple Voice Chat (`2.6.x`)** for real cross-map encrypted voice calls and 3D speakerphone!
