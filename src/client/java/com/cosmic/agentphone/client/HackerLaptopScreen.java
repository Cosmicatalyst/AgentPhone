package com.cosmic.agentphone.client;

import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Widescreen Cyber-Deck / Kali Hacker Laptop OS (v3.0):
 *  - Pixel-accurate non-overlapping layout + animated scanline & telemetry
 *  - Hard animated BreachMinigame required for all exploits
 *  - Laptop-exclusive GPS Trace, EMP Blackout, Bank Siphon, and ICA Hitman Contracts
 */
public class HackerLaptopScreen extends Screen {
    private enum Module { SHELL, CCTV, EXPLOIT, HITMAN, INTEL, DARKNET }

    private static final int LAPTOP_W = 376;
    private static final int LAPTOP_H = 232;
    private static final int SIDEBAR_W = 74;

    private Module currentModule = Module.SHELL;
    private int lx, ly;
    private EditBox cmdInput;
    private int intelIndex = 0;

    public HackerLaptopScreen() {
        super(Component.literal("Tactical Hacker Laptop"));
    }

    public void refreshIfOpen() {
        if (this.minecraft != null && this.minecraft.screen == this) {
            String prev = cmdInput != null ? cmdInput.getValue() : "";
            this.rebuildWidgets();
            if (cmdInput != null && !prev.isEmpty()) {
                cmdInput.setValue(prev);
            }
        }
    }

    private void launchBreach(String title, String action, String target, int difficulty) {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new BreachMinigameScreen(title, action, target, difficulty, this));
        }
    }

    @Override
    protected void init() {
        super.init();
        lx = (this.width - LAPTOP_W) / 2;
        ly = (this.height - LAPTOP_H) / 2;
        cmdInput = null;

        // Top-right Close [X]
        this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.onClose())
                .bounds(lx + LAPTOP_W - 22, ly + 5, 16, 15).build());

        // Left sidebar module buttons (6 crisp modules)
        int sx = lx + 6;
        int sy = ly + 30;
        addSideBtn(sx, sy,       "> SHELL",   Module.SHELL);
        addSideBtn(sx, sy + 22,  "> CCTV",    Module.CCTV);
        addSideBtn(sx, sy + 44,  "> EXPLOIT", Module.EXPLOIT);
        addSideBtn(sx, sy + 66,  "> HITMAN",  Module.HITMAN);
        addSideBtn(sx, sy + 88,  "> INTEL",   Module.INTEL);
        addSideBtn(sx, sy + 110, "> DARKNET", Module.DARKNET);

        // Quick switch to Phone UI
        this.addRenderableWidget(Button.builder(Component.literal("PHONE OS"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new AgentPhoneScreen("HOME", false));
            }
        }).bounds(sx, ly + LAPTOP_H - 24, SIDEBAR_W - 10, 18).build());

        int cx = lx + SIDEBAR_W + 10;
        int cy = ly + 30;
        int cw = LAPTOP_W - SIDEBAR_W - 18;

        switch (currentModule) {
            case SHELL -> initShell(cx, cy, cw);
            case CCTV -> initCctv(cx, cy, cw);
            case EXPLOIT -> initExploit(cx, cy, cw);
            case HITMAN -> initHitman(cx, cy, cw);
            case INTEL -> initIntel(cx, cy, cw);
            case DARKNET -> initDarknet(cx, cy, cw);
        }
    }

    private void addSideBtn(int x, int y, String label, Module target) {
        String text = (currentModule == target) ? ("[" + label.substring(2) + "]") : label;
        this.addRenderableWidget(Button.builder(Component.literal(text), b -> {
            currentModule = target;
            this.rebuildWidgets();
        }).bounds(x, y, SIDEBAR_W - 10, 19).build());
    }

    // -----------------------------------------------------------------------
    // 1. REALISTIC HARD HACKER TERMINAL SHELL
    // -----------------------------------------------------------------------
    private void initShell(int cx, int cy, int cw) {
        int bw = (cw - 12) / 4;
        this.addRenderableWidget(Button.builder(Component.literal("NMAP"), b -> runCommand("nmap"))
                .bounds(cx, cy, bw, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("BREACH ATM"), b -> runCommand("breach atm"))
                .bounds(cx + bw + 4, cy, bw, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("EMP"), b -> runCommand("breach blackout"))
                .bounds(cx + (bw + 4) * 2, cy, bw, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("HELP"), b -> runCommand("help"))
                .bounds(cx + (bw + 4) * 3, cy, bw, 16).build());

        cmdInput = new EditBox(this.font, cx, ly + LAPTOP_H - 25, cw - 42, 18, Component.literal("Command"));
        cmdInput.setMaxLength(180);
        cmdInput.setHint(Component.literal("root@ica:~# nmap | breach <target> | hitman <user>"));
        this.addRenderableWidget(cmdInput);
        this.setInitialFocus(cmdInput);

        this.addRenderableWidget(Button.builder(Component.literal("EXEC"), b -> submitShellCommand())
                .bounds(cx + cw - 38, ly + LAPTOP_H - 25, 38, 18).build());
    }

    private void submitShellCommand() {
        if (cmdInput == null) return;
        String raw = cmdInput.getValue().trim();
        if (raw.isEmpty()) return;
        cmdInput.setValue("");
        runCommand(raw);
    }

    private void runCommand(String raw) {
        PhoneClientState.appendTerminal("root@ica:~# " + raw);
        String[] parts = raw.split("\\s+");
        String cmd = parts[0].toLowerCase();

        switch (cmd) {
            case "help", "?" -> {
                PhoneClientState.appendTerminal("  nmap                    - scan subnet for agents & CCTV");
                PhoneClientState.appendTerminal("  vpn boost               - 3-hop TOR mask (-50% trace, +6s)");
                PhoneClientState.appendTerminal("  difficulty easy|normal|hard - adjust breach difficulty");
                PhoneClientState.appendTerminal("  mode realistic|arcade   - root-shell vs spacebar timing");
                PhoneClientState.appendTerminal("  breach cctv <CAM-ID>    - crack ICE-1 & hijack camera");
                PhoneClientState.appendTerminal("  breach atm              - crack ICE-2 & jackpot $500");
                PhoneClientState.appendTerminal("  breach trace <player>   - crack ICE-3 & lock GPS");
                PhoneClientState.appendTerminal("  breach blackout         - crack ICE-3 & 24m EMP cut");
                PhoneClientState.appendTerminal("  breach siphon <player>  - crack ICE-4 & steal $150");
                PhoneClientState.appendTerminal("  hitman <player>         - dispatch $500 ICA Hitman");
                PhoneClientState.appendTerminal("  bounty <player> <amt>   - post player-claimable hit");
                PhoneClientState.appendTerminal("  spoof <player> <msg>    - anonymous proxy SMS");
                PhoneClientState.appendTerminal("  clear                   - wipe terminal log");
            }
            case "difficulty", "diff", "ice" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[CFG] Current difficulty: " + PhoneClientState.hackDifficulty + " (usage: difficulty easy|normal|hard)");
                } else {
                    String d = parts[1].toUpperCase();
                    if (d.equals("EASY") || d.equals("NORMAL") || d.equals("HARD")) {
                        PhoneClientState.hackDifficulty = d;
                        PhoneClientState.appendTerminal("[CFG] Firewall breach difficulty set to: " + d);
                    } else {
                        PhoneClientState.appendTerminal("[ERR] Choose: easy, normal, or hard.");
                    }
                }
            }
            case "mode" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[CFG] Current breach mode: " + PhoneClientState.hackMode + " (usage: mode realistic|arcade)");
                } else {
                    String m = parts[1].toUpperCase();
                    if (m.equals("REALISTIC") || m.equals("ARCADE")) {
                        PhoneClientState.hackMode = m;
                        PhoneClientState.appendTerminal("[CFG] Breach mode switched to: " + m
                                + (m.equals("REALISTIC") ? " (Hexdump + Root Shell Override)" : " (Hexdump + Spacebar Lock)"));
                    } else {
                        PhoneClientState.appendTerminal("[ERR] Choose: realistic or arcade.");
                    }
                }
            }
            case "vpn", "proxy" -> {
                PhoneClientState.vpnBoostActive = true;
                PhoneClientState.appendTerminal("[TOR] 3-HOP ONION PROXY ARMED! Next breach: -50% ICE trace & +6s TTL.");
            }
            case "clear", "cls" -> PhoneClientState.laptopTerminalLog.clear();
            case "nmap", "scan" -> {
                PhoneClientState.appendTerminal("[NMAP] Scanning 192.168.47.0/24 via TOR relay...");
                PhoneClientState.appendTerminal("[HOST] ONLINE AGENTS (" + PhoneClientState.contacts.size() + "): "
                        + (PhoneClientState.contacts.isEmpty() ? "NONE" : String.join(", ", PhoneClientState.contacts)));
                if (PhoneClientState.cameras.isEmpty()) {
                    PhoneClientState.appendTerminal("[PORT 554/RTSP] NO CCTV CAMERAS DETECTED");
                } else {
                    for (PhoneClientState.CameraEntry c : PhoneClientState.cameras) {
                        PhoneClientState.appendTerminal("[PORT 554/RTSP] " + c.id() + " @ " + c.x() + "," + c.y() + "," + c.z() + " [ICE-1]");
                    }
                }
            }
            case "probe" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[ERR] Usage: probe <atm|cctv|player>");
                } else {
                    String t = parts[1];
                    if (t.equalsIgnoreCase("atm")) {
                        PhoneClientState.appendTerminal("[PROBE] BANK ATM :: AES-256 + Timing Lock [ICE LEVEL 2]");
                    } else if (t.toLowerCase().startsWith("cam")) {
                        PhoneClientState.appendTerminal("[PROBE] RTSP FEED " + t.toUpperCase() + " :: Hex Cipher [ICE LEVEL 1]");
                    } else {
                        PhoneClientState.appendTerminal("[PROBE] TARGET " + t + " :: GPS [ICE-3] | BANK [ICE-4]");
                    }
                }
            }
            case "breach" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[ERR] Usage: breach <atm|blackout|cctv <id>|trace <user>|siphon <user>>");
                    return;
                }
                String sub = parts[1].toLowerCase();
                switch (sub) {
                    case "atm", "jackpot" -> launchBreach("ATM JACKPOT ($500)", "HACK_ATM", "", 2);
                    case "blackout", "emp" -> launchBreach("24m EMP BLACKOUT", "EMP_BLACKOUT", "", 3);
                    case "cctv", "cam" -> {
                        if (parts.length < 3) {
                            PhoneClientState.appendTerminal("[ERR] Usage: breach cctv <CAM-ID>");
                        } else {
                            String camId = raw.substring(raw.toLowerCase().indexOf(sub) + sub.length()).trim();
                            launchBreach("CCTV HIJACK: " + camId, "HACK_CAM", camId, 1);
                        }
                    }
                    case "trace", "gps" -> {
                        if (parts.length < 3) {
                            PhoneClientState.appendTerminal("[ERR] Usage: breach trace <player>");
                        } else {
                            launchBreach("GPS SIGNAL TRACE: " + parts[2], "TRACE_PLAYER", parts[2], 3);
                        }
                    }
                    case "siphon", "bank" -> {
                        if (parts.length < 3) {
                            PhoneClientState.appendTerminal("[ERR] Usage: breach siphon <player>");
                        } else {
                            launchBreach("BANK SIPHON: " + parts[2], "SIPHON_BANK", parts[2], 4);
                        }
                    }
                    default -> PhoneClientState.appendTerminal("[ERR] Unknown breach target '" + sub + "'. Type 'help'.");
                }
            }
            // Aliases still require full breach!
            case "jackpot", "atm" -> launchBreach("ATM JACKPOT ($500)", "HACK_ATM", "", 2);
            case "blackout", "emp" -> launchBreach("24m EMP BLACKOUT", "EMP_BLACKOUT", "", 3);
            case "cctv", "cam" -> {
                if (parts.length < 2) PhoneClientState.appendTerminal("[ERR] Usage: breach cctv <CAM-ID>");
                else launchBreach("CCTV HIJACK: " + parts[1], "HACK_CAM", raw.substring(parts[0].length()).trim(), 1);
            }
            case "trace", "gps" -> {
                if (parts.length < 2) PhoneClientState.appendTerminal("[ERR] Usage: breach trace <player>");
                else launchBreach("GPS SIGNAL TRACE: " + parts[1], "TRACE_PLAYER", parts[1], 3);
            }
            case "siphon", "steal" -> {
                if (parts.length < 2) PhoneClientState.appendTerminal("[ERR] Usage: breach siphon <player>");
                else launchBreach("BANK SIPHON: " + parts[1], "SIPHON_BANK", parts[1], 4);
            }
            case "hitman" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[ERR] Usage: hitman <player> (Costs $500)");
                } else {
                    PhoneClientState.appendTerminal("[ICA] Contracting Agent 47 for " + parts[1] + "...");
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HIRE_HITMAN", parts[1]));
                }
            }
            case "bounty" -> {
                if (parts.length < 3) {
                    PhoneClientState.appendTerminal("[ERR] Usage: bounty <player> <amount>");
                } else {
                    PhoneClientState.appendTerminal("[ICA] Posting $" + parts[2] + " hit contract on " + parts[1] + "...");
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("POST_BOUNTY", parts[1] + "|" + parts[2]));
                }
            }
            case "spoof", "sms" -> {
                if (parts.length < 3) {
                    PhoneClientState.appendTerminal("[ERR] Usage: spoof <player> <message>");
                } else {
                    String target = parts[1];
                    int idx = raw.indexOf(target) + target.length();
                    String msg = raw.substring(idx).trim();
                    ClientPlayNetworking.send(new PhonePayloads.SendSmsC2S(target, "ANONYMOUS", msg));
                    PhoneClientState.appendTerminal("[OK] Spoofed SMS routed to " + target + " as ANONYMOUS.");
                }
            }
            default -> PhoneClientState.appendTerminal("[ERR] Unknown command '" + cmd + "'. Type 'help'.");
        }
    }

    // -----------------------------------------------------------------------
    // 2. WIDESCREEN CCTV SURVEILLANCE MATRIX (NON-SPECTATOR MOTORIZED FEED)
    // -----------------------------------------------------------------------
    private void initCctv(int cx, int cy, int cw) {
        if (PhoneClientState.cctvActive) {
            this.addRenderableWidget(Button.builder(Component.literal("DISCONNECT ACTIVE CCTV FEED"), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("EXIT_CAM", ""))
            ).bounds(cx, cy + 12, cw, 18).build());
            cy += 22;
        }
        int shown = 0;
        for (PhoneClientState.CameraEntry cam : PhoneClientState.cameras) {
            if (shown >= 6) break;
            int col = shown % 2;
            int row = shown / 2;
            int cardW = (cw - 6) / 2;
            int bx = cx + col * (cardW + 6);
            int by = cy + 16 + row * 48;
            this.addRenderableWidget(Button.builder(Component.literal("BREACH [ICE-1]"), b ->
                    launchBreach("CCTV HIJACK: " + cam.id(), "HACK_CAM", cam.id(), 1)
            ).bounds(bx + 5, by + 23, cardW - 10, 17).build());
            shown++;
        }
    }

    // -----------------------------------------------------------------------
    // 3. HARD EXPLOIT DECK (ALL REQUIRE ANIMATED BREACH MINIGAME!)
    // -----------------------------------------------------------------------
    private void initExploit(int cx, int cy, int cw) {
        int half = (cw - 6) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("ATM JACKPOT [ICE-2]"), b ->
                launchBreach("ATM JACKPOT ($500)", "HACK_ATM", "", 2)
        ).bounds(cx, cy + 14, half, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("EMP BLACKOUT [ICE-3]"), b ->
                launchBreach("24m EMP BLACKOUT", "EMP_BLACKOUT", "", 3)
        ).bounds(cx + half + 6, cy + 14, half, 20).build());

        List<String> targets = getTargetList();
        int y = cy + 52;
        int shown = 0;
        for (String target : targets) {
            if (shown >= 5) break;
            this.addRenderableWidget(Button.builder(Component.literal("TRACE [L3]"), b ->
                    launchBreach("GPS TRACE: " + target, "TRACE_PLAYER", target, 3)
            ).bounds(cx + cw - 138, y, 66, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("SIPHON [L4]"), b ->
                    launchBreach("BANK SIPHON: " + target, "SIPHON_BANK", target, 4)
            ).bounds(cx + cw - 68, y, 68, 18).build());
            y += 22;
            shown++;
        }
    }

    // -----------------------------------------------------------------------
    // 4. ICA HITMAN & BOUNTY CONTRACT BOARD
    // -----------------------------------------------------------------------
    private void initHitman(int cx, int cy, int cw) {
        List<String> targets = getTargetList();
        int y = cy + 32;
        int shown = 0;
        for (String target : targets) {
            if (shown >= 5) break;
            this.addRenderableWidget(Button.builder(Component.literal("NPC HIT ($500)"), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HIRE_HITMAN", target))
            ).bounds(cx + cw - 154, y, 78, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("BOUNTY $500"), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("POST_BOUNTY", target + "|500"))
            ).bounds(cx + cw - 72, y, 72, 18).build());
            y += 23;
            shown++;
        }
    }

    // -----------------------------------------------------------------------
    // 5. WIDESCREEN CLASSIFIED INTEL ARCHIVE
    // -----------------------------------------------------------------------
    private void initIntel(int cx, int cy, int cw) {
        if (PhoneClientState.intelList.size() > 1) {
            this.addRenderableWidget(Button.builder(Component.literal("< PREV"), b -> {
                intelIndex = Math.max(0, intelIndex - 1);
                this.rebuildWidgets();
            }).bounds(cx, ly + LAPTOP_H - 25, 76, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("NEXT >"), b -> {
                intelIndex = Math.min(PhoneClientState.intelList.size() - 1, intelIndex + 1);
                this.rebuildWidgets();
            }).bounds(cx + cw - 76, ly + LAPTOP_H - 25, 76, 18).build());
        }
    }

    // -----------------------------------------------------------------------
    // 6. FULL-WIDTH USELESS DARKNET BLACK MARKET
    // -----------------------------------------------------------------------
    private void initDarknet(int cx, int cy, int cw) {
        String[][] items = {
                {"quantum_usb", "$777"},
                {"tactical_brick", "$250"},
                {"rubber_duck", "$470"},
                {"ping_pong", "$500"},
                {"luxury_dirt", "$999"},
                {"broken_cloak", "$1500"},
                {"fake_resurrection", "$2500"}
        };
        int y = cy + 16;
        for (String[] it : items) {
            this.addRenderableWidget(Button.builder(Component.literal("BUY " + it[1]), b ->
                    ClientPlayNetworking.send(new PhonePayloads.BlackMarketBuyC2S(it[0]))
            ).bounds(cx + cw - 62, y, 62, 18).build());
            y += 22;
        }
    }

    private List<String> getTargetList() {
        String self = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.getGameProfile().name() : "";
        List<String> targets = new ArrayList<>();
        for (String p : PhoneClientState.contacts) {
            if (!p.equals(self)) targets.add(p);
        }
        if (targets.isEmpty() && !self.isEmpty()) targets.add(self);
        return targets;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (currentModule == Module.SHELL && cmdInput != null && cmdInput.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                submitShellCommand();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();
        g.fill(0, 0, this.width, this.height, 0x9E030712);

        // Outer metallic laptop bezel + emerald cyber glow
        g.fill(lx - 4, ly - 4, lx + LAPTOP_W + 4, ly + LAPTOP_H + 6, 0xFF1F2937);
        g.fill(lx - 2, ly - 2, lx + LAPTOP_W + 2, ly + LAPTOP_H + 2, 0xFF065F46);
        g.fill(lx, ly, lx + LAPTOP_W, ly + LAPTOP_H, 0xFF050A0E);

        // Animated faint green scanline gliding down screen
        int scanY = ly + 26 + (int) ((now / 28L) % (LAPTOP_H - 30));
        g.fill(lx + SIDEBAR_W + 5, scanY, lx + LAPTOP_W, scanY + 2, 0x1A10B981);

        // Laptop bottom hinge lip
        g.fill(lx - 14, ly + LAPTOP_H + 4, lx + LAPTOP_W + 14, ly + LAPTOP_H + 10, 0xFF334155);
        g.fill(lx + LAPTOP_W / 2 - 24, ly + LAPTOP_H + 4, lx + LAPTOP_W / 2 + 24, ly + LAPTOP_H + 7, 0xFF10B981);

        // Top cyber telemetry bar (STRICT non-overlapping spacing!)
        g.fill(lx, ly, lx + LAPTOP_W, ly + 24, 0xFF0B1319);
        g.fill(lx, ly + 24, lx + LAPTOP_W, ly + 25, 0xFF10B981);

        boolean blink = ((now / 500L) % 2L) == 0;
        g.fill(lx + 8, ly + 9, lx + 14, ly + 15, blink ? 0xFF10B981 : 0xFF065F46);
        g.drawString(this.font, "AGENT-DECK v3.1", lx + 18, ly + 8, 0xFF34D399, false);

        String rightInfo = "$" + PhoneClientState.bankBalance + " | " + PhoneClientState.nowClock();
        int rightW = this.font.width(rightInfo);
        g.drawString(this.font, rightInfo, lx + LAPTOP_W - 28 - rightW, ly + 8, 0xFF38BDF8, false);

        // Left sidebar background & animated CPU/VPN telemetry bar
        g.fill(lx, ly + 25, lx + SIDEBAR_W + 2, ly + LAPTOP_H, 0xFF071014);
        g.fill(lx + SIDEBAR_W + 2, ly + 25, lx + SIDEBAR_W + 3, ly + LAPTOP_H, 0xFF134E4A);

        int cpuPct = 34 + (int) (Math.abs(Math.sin(now / 650.0)) * 48);
        g.drawString(this.font, "TOR: ON", lx + 8, ly + LAPTOP_H - 54, 0xFF10B981, false);
        g.drawString(this.font, "CPU " + cpuPct + "%", lx + 8, ly + LAPTOP_H - 43, 0xFF64748B, false);
        g.fill(lx + 8, ly + LAPTOP_H - 32, lx + SIDEBAR_W - 6, ly + LAPTOP_H - 29, 0xFF1E293B);
        g.fill(lx + 8, ly + LAPTOP_H - 32, lx + 8 + (int) ((SIDEBAR_W - 14) * (cpuPct / 100.0)), ly + LAPTOP_H - 29, 0xFF10B981);

        int cx = lx + SIDEBAR_W + 10;
        int cy = ly + 30;
        int cw = LAPTOP_W - SIDEBAR_W - 18;

        switch (currentModule) {
            case SHELL -> renderShell(g, cx, cy, cw);
            case CCTV -> renderCctv(g, cx, cy, cw);
            case EXPLOIT -> renderExploit(g, cx, cy, cw);
            case HITMAN -> renderHitman(g, cx, cy, cw);
            case INTEL -> renderIntel(g, cx, cy, cw);
            case DARKNET -> renderDarknet(g, cx, cy, cw);
        }

        super.render(g, mouseX, mouseY, delta);
    }

    private void renderShell(GuiGraphics g, int cx, int cy, int cw) {
        int boxTop = cy + 20;
        int boxBot = ly + LAPTOP_H - 31;
        g.fill(cx, boxTop, cx + cw, boxBot, 0xFF020806);
        g.fill(cx, boxTop, cx + cw, boxTop + 1, 0xFF065F46);
        g.fill(cx, boxBot - 1, cx + cw, boxBot, 0xFF065F46);

        int maxLines = (boxBot - boxTop - 8) / 11;
        List<String> log = PhoneClientState.laptopTerminalLog;
        int start = Math.max(0, log.size() - maxLines);
        int y = boxTop + 5;
        for (int i = start; i < log.size(); i++) {
            String line = log.get(i);
            int col = 0xFF34D399;
            if (line.startsWith("[ERR]") || line.startsWith("[BREACH FAILED]")) col = 0xFFF87171;
            else if (line.startsWith("[NMAP]") || line.startsWith("[HOST]") || line.startsWith("[PORT") || line.startsWith("[PROBE]") || line.startsWith("[CFG]") || line.startsWith("[TOR]") || line.startsWith("  ")) col = 0xFF38BDF8;
            else if (line.startsWith("root@ica") || line.startsWith("[ICA]")) col = 0xFFFBBF24;
            g.drawString(this.font, clip(line, cw - 10), cx + 5, y, col, false);
            y += 11;
        }
    }

    private void renderCctv(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, clip("SURVEILLANCE MATRIX (" + PhoneClientState.cameras.size() + " CAMS · NON-SPECTATOR)", cw), cx, cy, 0xFF34D399, false);
        if (PhoneClientState.cctvActive) cy += 22;
        if (PhoneClientState.cameras.isEmpty()) {
            g.fill(cx, cy + 18, cx + cw, cy + 70, 0xFF0B1319);
            g.drawString(this.font, "NO SECURITY CAMERAS ONLINE.", cx + 8, cy + 30, 0xFF94A3B8, false);
            g.drawString(this.font, "Place 3D Security Cameras to hijack them!", cx + 8, cy + 46, 0xFF64748B, false);
            return;
        }
        int shown = 0;
        for (PhoneClientState.CameraEntry cam : PhoneClientState.cameras) {
            if (shown >= 6) break;
            int col = shown % 2;
            int row = shown / 2;
            int cardW = (cw - 6) / 2;
            int bx = cx + col * (cardW + 6);
            int by = cy + 16 + row * 48;
            g.fill(bx, by, bx + cardW, by + 44, 0xFF0B1917);
            g.fill(bx, by, bx + cardW, by + 1, 0xFF10B981);
            g.drawString(this.font, clip("● " + cam.id(), cardW - 10), bx + 5, by + 4, 0xFF34D399, false);
            g.drawString(this.font, clip("XYZ: " + cam.x() + ", " + cam.y() + ", " + cam.z(), cardW - 10), bx + 5, by + 13, 0xFF94A3B8, false);
            shown++;
        }
    }

    private void renderExploit(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, clip("WATCH DOGS EXPLOIT SUITE (LAPTOP EXCLUSIVE)", cw), cx, cy, 0xFF34D399, false);
        g.drawString(this.font, clip("TARGETS (GPS TRACE = LAPTOP ONLY | SIPHON = $150):", cw), cx, cy + 40, 0xFF38BDF8, false);

        List<String> targets = getTargetList();
        int y = cy + 52;
        int shown = 0;
        for (String target : targets) {
            if (shown >= 5) break;
            g.fill(cx, y, cx + cw - 142, y + 18, 0xFF0B1319);
            g.drawString(this.font, clip("> " + target, cw - 150), cx + 5, y + 5, 0xFFE2E8F0, false);
            y += 22;
            shown++;
        }

        g.fill(cx, ly + LAPTOP_H - 25, cx + cw, ly + LAPTOP_H - 7, 0xFF0A1914);
        g.drawString(this.font, clip("STATUS: " + PhoneClientState.lastHackStatus, cw - 10), cx + 5, ly + LAPTOP_H - 20, 0xFFFBBF24, false);
    }

    private void renderHitman(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, clip("ICA CONTRACT DISPATCH // HIRE HITMEN", cw), cx, cy, 0xFFEF4444, false);
        g.drawString(this.font, clip("NPC HIT: Spawns Agent 47 | BOUNTY: Pays player killer", cw), cx, cy + 13, 0xFF94A3B8, false);

        List<String> targets = getTargetList();
        int y = cy + 32;
        int shown = 0;
        for (String target : targets) {
            if (shown >= 5) break;
            g.fill(cx, y, cx + cw - 158, y + 18, 0xFF1A0B0E);
            g.drawString(this.font, clip("TARGET: " + target, cw - 166), cx + 5, y + 5, 0xFFFCA5A5, false);
            y += 23;
            shown++;
        }

        g.fill(cx, ly + LAPTOP_H - 25, cx + cw, ly + LAPTOP_H - 7, 0xFF1A0B0E);
        g.drawString(this.font, clip("TIP: Terminal 'bounty <user> <amount>' sets custom reward!", cw - 10), cx + 5, ly + LAPTOP_H - 20, 0xFFFBBF24, false);
    }

    private void renderIntel(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, "ICA CLASSIFIED INTEL ARCHIVE", cx, cy, 0xFFF59E0B, false);
        if (PhoneClientState.intelList.isEmpty()) {
            g.drawString(this.font, "No dossiers archived.", cx, cy + 20, 0xFF94A3B8, false);
            return;
        }
        intelIndex = Math.max(0, Math.min(intelIndex, PhoneClientState.intelList.size() - 1));
        PhoneClientState.IntelEntry entry = PhoneClientState.intelList.get(intelIndex);

        g.fill(cx, cy + 14, cx + cw, ly + LAPTOP_H - 32, 0xFF0B1319);
        g.fill(cx, cy + 14, cx + cw, cy + 16, 0xFFF59E0B);
        g.drawString(this.font, clip(entry.classification() + " [" + entry.time() + "]", cw - 14), cx + 6, cy + 22, 0xFFF59E0B, false);
        g.drawString(this.font, clip(entry.title(), cw - 14), cx + 6, cy + 35, 0xFFF8FAFC, false);

        int y = cy + 50;
        for (String line : wrapText(entry.body(), cw - 16)) {
            if (y > ly + LAPTOP_H - 44) break;
            g.drawString(this.font, line, cx + 6, y, 0xFFCBD5E1, false);
            y += 11;
        }
    }

    private void renderDarknet(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, clip("ICA DARKNET // 100% CERTIFIED USELESS ITEMS", cw), cx, cy, 0xFFEF4444, false);
        String[][] items = {
                {"Quantum USB Drive", "47TB Rickrolls"},
                {"Tactical Brick", "Does literally nothing"},
                {"Agent 47's Rubber Duck", "Squeaks ominously"},
                {"Ping-Pong Paddle", "I'm nice at ping pong"},
                {"Expensive Dirt", "Artisanal organic soil"},
                {"Broken Invis Cloak", "Zero stealth"},
                {"Fake Revive Potion", "Tastes like pond water"}
        };
        int y = cy + 16;
        int textBoxW = cw - 66;
        for (String[] it : items) {
            g.fill(cx, y, cx + textBoxW, y + 18, 0xFF140B10);
            g.drawString(this.font, clip(it[0] + " - " + it[1], textBoxW - 8), cx + 4, y + 5, 0xFFE2E8F0, false);
            y += 22;
        }
    }

    private String clip(String s, int maxPx) {
        if (maxPx <= 10 || this.font.width(s) <= maxPx) return s;
        String out = s;
        while (!out.isEmpty() && this.font.width(out + "..") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "..";
    }

    private List<String> wrapText(String text, int maxPx) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = cur.isEmpty() ? word : cur + " " + word;
            if (this.font.width(candidate) > maxPx && !cur.isEmpty()) {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(candidate);
            }
        }
        if (!cur.isEmpty()) lines.add(cur.toString());
        return lines;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
