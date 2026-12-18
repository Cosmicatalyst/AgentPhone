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
 * Widescreen Cyber-Deck / Kali Hacker Laptop UI for AgentPhone v2.1.
 */
public class HackerLaptopScreen extends Screen {
    private enum Module { SHELL, CCTV, EXPLOIT, INTEL, DARKNET }

    private static final int LAPTOP_W = 368;
    private static final int LAPTOP_H = 226;
    private static final int SIDEBAR_W = 76;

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

    @Override
    protected void init() {
        super.init();
        lx = (this.width - LAPTOP_W) / 2;
        ly = (this.height - LAPTOP_H) / 2;
        cmdInput = null;

        // Top-right Close [X]
        this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.onClose())
                .bounds(lx + LAPTOP_W - 22, ly + 8, 14, 14).build());

        // Left sidebar module buttons
        int sx = lx + 10;
        int sy = ly + 36;
        addSideBtn(sx, sy, "> SHELL", Module.SHELL);
        addSideBtn(sx, sy + 24, "> CCTV", Module.CCTV);
        addSideBtn(sx, sy + 48, "> EXPLOIT", Module.EXPLOIT);
        addSideBtn(sx, sy + 72, "> INTEL", Module.INTEL);
        addSideBtn(sx, sy + 96, "> DARKNET", Module.DARKNET);

        // Quick switch to Phone UI from Laptop
        this.addRenderableWidget(Button.builder(Component.literal("PHONE OS"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new AgentPhoneScreen("HOME", false));
            }
        }).bounds(sx, ly + LAPTOP_H - 30, SIDEBAR_W - 10, 18).build());

        int cx = lx + SIDEBAR_W + 12;
        int cy = ly + 32;
        int cw = LAPTOP_W - SIDEBAR_W - 22;

        switch (currentModule) {
            case SHELL -> initShell(cx, cy, cw);
            case CCTV -> initCctv(cx, cy, cw);
            case EXPLOIT -> initExploit(cx, cy, cw);
            case INTEL -> initIntel(cx, cy, cw);
            case DARKNET -> initDarknet(cx, cy, cw);
        }
    }

    private void addSideBtn(int x, int y, String label, Module target) {
        String text = (currentModule == target) ? ("[" + label.substring(2) + "]") : label;
        this.addRenderableWidget(Button.builder(Component.literal(text), b -> {
            currentModule = target;
            this.rebuildWidgets();
        }).bounds(x, y, SIDEBAR_W - 10, 20).build());
    }

    // -----------------------------------------------------------------------
    // 1. INTERACTIVE TERMINAL SHELL
    // -----------------------------------------------------------------------
    private void initShell(int cx, int cy, int cw) {
        // Quick macro row at top
        int bw = (cw - 12) / 4;
        this.addRenderableWidget(Button.builder(Component.literal("SCAN"), b -> runCommand("scan"))
                .bounds(cx, cy, bw, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("JACKPOT"), b -> runCommand("jackpot"))
                .bounds(cx + bw + 4, cy, bw, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("BLACKOUT"), b -> runCommand("blackout"))
                .bounds(cx + (bw + 4) * 2, cy, bw, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("HELP"), b -> runCommand("help"))
                .bounds(cx + (bw + 4) * 3, cy, bw, 16).build());

        cmdInput = new EditBox(this.font, cx, ly + LAPTOP_H - 30, cw - 44, 18, Component.literal("Command"));
        cmdInput.setMaxLength(180);
        cmdInput.setHint(Component.literal("root@ica:~# type command (help, scan, trace <name>)"));
        this.addRenderableWidget(cmdInput);
        this.setInitialFocus(cmdInput);

        this.addRenderableWidget(Button.builder(Component.literal("RUN"), b -> submitShellCommand())
                .bounds(cx + cw - 40, ly + LAPTOP_H - 30, 40, 18).build());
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
                PhoneClientState.appendTerminal("  scan                 - list online targets & CCTV cams");
                PhoneClientState.appendTerminal("  cctv <CAM-ID>        - hijack live Spectator CCTV feed");
                PhoneClientState.appendTerminal("  jackpot              - exploit nearby ATM ($500 cash)");
                PhoneClientState.appendTerminal("  blackout             - 24m EMP blackout (5s darkness)");
                PhoneClientState.appendTerminal("  trace <player>       - lock GPS & pin target on map");
                PhoneClientState.appendTerminal("  siphon <player>      - steal $150 from target bank");
                PhoneClientState.appendTerminal("  spoof <player> <msg> - send anonymous proxy SMS");
                PhoneClientState.appendTerminal("  clear                - clear terminal buffer");
            }
            case "clear", "cls" -> PhoneClientState.laptopTerminalLog.clear();
            case "scan" -> {
                PhoneClientState.appendTerminal("[SCAN] ONLINE AGENTS (" + PhoneClientState.contacts.size() + "): "
                        + (PhoneClientState.contacts.isEmpty() ? "NONE" : String.join(", ", PhoneClientState.contacts)));
                if (PhoneClientState.cameras.isEmpty()) {
                    PhoneClientState.appendTerminal("[SCAN] CCTV NODES: NONE DEPLOYED");
                } else {
                    for (PhoneClientState.CameraEntry c : PhoneClientState.cameras) {
                        PhoneClientState.appendTerminal("[SCAN] CCTV " + c.id() + " @ " + c.x() + ", " + c.y() + ", " + c.z());
                    }
                }
            }
            case "jackpot", "atm" -> {
                PhoneClientState.appendTerminal("[EXEC] Injecting ATM cash-out overflow...");
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HACK_ATM", ""));
            }
            case "blackout", "emp" -> {
                PhoneClientState.appendTerminal("[EXEC] Discharging 24m EMP grid blackout...");
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("EMP_BLACKOUT", ""));
            }
            case "cctv", "cam" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[ERR] Usage: cctv <CAM-ID> (run 'scan' to list cameras)");
                } else {
                    String camId = raw.substring(parts[0].length()).trim();
                    PhoneClientState.appendTerminal("[EXEC] Hijacking video stream: " + camId + "...");
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HACK_CAM", camId));
                }
            }
            case "trace", "gps" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[ERR] Usage: trace <player>");
                } else {
                    PhoneClientState.appendTerminal("[EXEC] Triangulating cellular ping for " + parts[1] + "...");
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("TRACE_PLAYER", parts[1]));
                }
            }
            case "siphon", "steal" -> {
                if (parts.length < 2) {
                    PhoneClientState.appendTerminal("[ERR] Usage: siphon <player>");
                } else {
                    PhoneClientState.appendTerminal("[EXEC] Routing $150 wire siphon from " + parts[1] + "...");
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("SIPHON_BANK", parts[1]));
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
    // 2. WIDESCREEN CCTV SURVEILLANCE MATRIX
    // -----------------------------------------------------------------------
    private void initCctv(int cx, int cy, int cw) {
        if (PhoneClientState.cctvActive) {
            this.addRenderableWidget(Button.builder(Component.literal("DISCONNECT ACTIVE CCTV FEED"), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("EXIT_CAM", ""))
            ).bounds(cx, cy, cw, 20).build());
            cy += 24;
        }
        int shown = 0;
        for (PhoneClientState.CameraEntry cam : PhoneClientState.cameras) {
            if (shown >= 6) break;
            int col = shown % 2;
            int row = shown / 2;
            int cardW = (cw - 6) / 2;
            int bx = cx + col * (cardW + 6);
            int by = cy + 16 + row * 46;
            this.addRenderableWidget(Button.builder(Component.literal("HIJACK " + cam.id()), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HACK_CAM", cam.id()))
            ).bounds(bx + 6, by + 20, cardW - 12, 18).build());
            shown++;
        }
    }

    // -----------------------------------------------------------------------
    // 3. 1-CLICK EXPLOIT SUITE (ATM + EMP + GPS TRACE + BANK SIPHON)
    // -----------------------------------------------------------------------
    private void initExploit(int cx, int cy, int cw) {
        int half = (cw - 6) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("ATM JACKPOT ($500)"), b ->
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HACK_ATM", ""))
        ).bounds(cx, cy + 14, half, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("EMP BLACKOUT (24m)"), b ->
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("EMP_BLACKOUT", ""))
        ).bounds(cx + half + 6, cy + 14, half, 20).build());

        String self = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.getGameProfile().name() : "";
        List<String> targets = new ArrayList<>();
        for (String p : PhoneClientState.contacts) {
            if (!p.equals(self)) targets.add(p);
        }
        if (targets.isEmpty() && !self.isEmpty()) targets.add(self);

        int y = cy + 54;
        int shown = 0;
        for (String target : targets) {
            if (shown >= 5) break;
            this.addRenderableWidget(Button.builder(Component.literal("TRACE GPS"), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("TRACE_PLAYER", target))
            ).bounds(cx + cw - 134, y, 64, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("SIPHON $150"), b ->
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("SIPHON_BANK", target))
            ).bounds(cx + cw - 66, y, 66, 18).build());
            y += 23;
            shown++;
        }
    }

    // -----------------------------------------------------------------------
    // 4. WIDESCREEN CLASSIFIED INTEL DATABASE
    // -----------------------------------------------------------------------
    private void initIntel(int cx, int cy, int cw) {
        if (PhoneClientState.intelList.size() > 1) {
            this.addRenderableWidget(Button.builder(Component.literal("< PREV DOSSIER"), b -> {
                intelIndex = Math.max(0, intelIndex - 1);
                this.rebuildWidgets();
            }).bounds(cx, ly + LAPTOP_H - 30, 100, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("NEXT DOSSIER >"), b -> {
                intelIndex = Math.min(PhoneClientState.intelList.size() - 1, intelIndex + 1);
                this.rebuildWidgets();
            }).bounds(cx + cw - 100, ly + LAPTOP_H - 30, 100, 18).build());
        }
    }

    // -----------------------------------------------------------------------
    // 5. FULL-WIDTH USELESS DARKNET BLACK MARKET
    // -----------------------------------------------------------------------
    private void initDarknet(int cx, int cy, int cw) {
        String[][] items = {
                {"quantum_usb", "Quantum USB Drive (47TB Rickrolls)", "$777"},
                {"tactical_brick", "Tactical Brick (Zero Damage)", "$250"},
                {"rubber_duck", "Agent 47's Rubber Duck", "$470"},
                {"ping_pong", "Certified Ping-Pong Paddle", "$500"},
                {"luxury_dirt", "Suspiciously Expensive Dirt", "$999"},
                {"broken_cloak", "Invisible Cloak (Broken)", "$1500"},
                {"fake_resurrection", "Fake Resurrection Potion", "$2500"}
        };
        int y = cy + 16;
        for (String[] it : items) {
            this.addRenderableWidget(Button.builder(Component.literal("BUY " + it[2]), b ->
                    ClientPlayNetworking.send(new PhonePayloads.BlackMarketBuyC2S(it[0]))
            ).bounds(cx + cw - 64, y, 64, 18).build());
            y += 22;
        }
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
        // Dark translucent backdrop
        g.fill(0, 0, this.width, this.height, 0x99030712);

        // Outer metallic laptop bezel + emerald cyber glow border
        g.fill(lx - 4, ly - 4, lx + LAPTOP_W + 4, ly + LAPTOP_H + 6, 0xFF1F2937);
        g.fill(lx - 2, ly - 2, lx + LAPTOP_W + 2, ly + LAPTOP_H + 2, 0xFF065F46);
        g.fill(lx, ly, lx + LAPTOP_W, ly + LAPTOP_H, 0xFF050A0E);

        // Laptop bottom hinge lip
        g.fill(lx - 14, ly + LAPTOP_H + 4, lx + LAPTOP_W + 14, ly + LAPTOP_H + 10, 0xFF334155);
        g.fill(lx + LAPTOP_W / 2 - 24, ly + LAPTOP_H + 4, lx + LAPTOP_W / 2 + 24, ly + LAPTOP_H + 7, 0xFF10B981);

        // Top cyber telemetry bar
        g.fill(lx, ly, lx + LAPTOP_W, ly + 24, 0xFF0B1319);
        g.fill(lx, ly + 24, lx + LAPTOP_W, ly + 25, 0xFF10B981);

        // Pulsing status dot + OS title
        boolean blink = ((System.currentTimeMillis() / 500L) % 2L) == 0;
        g.fill(lx + 10, ly + 9, lx + 16, ly + 15, blink ? 0xFF10B981 : 0xFF065F46);
        g.drawString(this.font, "AGENT-DECK // ROOT@ICA-TOR", lx + 22, ly + 9, 0xFF34D399, false);
        g.drawString(this.font, "BANK: $" + PhoneClientState.bankBalance + "  |  " + PhoneClientState.nowClock(),
                lx + LAPTOP_W - 156, ly + 9, 0xFF38BDF8, false);

        // Left sidebar divider
        g.fill(lx + SIDEBAR_W + 4, ly + 25, lx + SIDEBAR_W + 5, ly + LAPTOP_H, 0xFF134E4A);
        g.fill(lx, ly + 25, lx + SIDEBAR_W + 4, ly + LAPTOP_H, 0xFF071014);

        int cx = lx + SIDEBAR_W + 12;
        int cy = ly + 32;
        int cw = LAPTOP_W - SIDEBAR_W - 22;

        switch (currentModule) {
            case SHELL -> renderShell(g, cx, cy, cw);
            case CCTV -> renderCctv(g, cx, cy, cw);
            case EXPLOIT -> renderExploit(g, cx, cy, cw);
            case INTEL -> renderIntel(g, cx, cy, cw);
            case DARKNET -> renderDarknet(g, cx, cy, cw);
        }

        super.render(g, mouseX, mouseY, delta);
    }

    private void renderShell(GuiGraphics g, int cx, int cy, int cw) {
        int boxTop = cy + 20;
        int boxBot = ly + LAPTOP_H - 36;
        g.fill(cx, boxTop, cx + cw, boxBot, 0xFF020806);
        g.fill(cx, boxTop, cx + cw, boxTop + 1, 0xFF065F46);
        g.fill(cx, boxBot - 1, cx + cw, boxBot, 0xFF065F46);

        int maxLines = (boxBot - boxTop - 10) / 11;
        List<String> log = PhoneClientState.laptopTerminalLog;
        int start = Math.max(0, log.size() - maxLines);
        int y = boxTop + 6;
        for (int i = start; i < log.size(); i++) {
            String line = log.get(i);
            int col = 0xFF34D399;
            if (line.startsWith("[ERR]")) col = 0xFFF87171;
            else if (line.startsWith("[SCAN]") || line.startsWith("  ")) col = 0xFF38BDF8;
            else if (line.startsWith("root@ica")) col = 0xFFFBBF24;
            g.drawString(this.font, clip(line, cw - 10), cx + 6, y, col, false);
            y += 11;
        }
    }

    private void renderCctv(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, "SURVEILLANCE MATRIX (" + PhoneClientState.cameras.size() + " CAMERAS ONLINE)", cx, cy, 0xFF34D399, false);
        if (PhoneClientState.cctvActive) cy += 24;
        if (PhoneClientState.cameras.isEmpty()) {
            g.fill(cx, cy + 20, cx + cw, cy + 72, 0xFF0B1319);
            g.drawString(this.font, "NO SECURITY CAMERAS DETECTED ON NETWORK.", cx + 10, cy + 34, 0xFF94A3B8, false);
            g.drawString(this.font, "Place Security Camera blocks in the world to hijack them!", cx + 10, cy + 48, 0xFF64748B, false);
            return;
        }
        int shown = 0;
        for (PhoneClientState.CameraEntry cam : PhoneClientState.cameras) {
            if (shown >= 6) break;
            int col = shown % 2;
            int row = shown / 2;
            int cardW = (cw - 6) / 2;
            int bx = cx + col * (cardW + 6);
            int by = cy + 16 + row * 46;
            g.fill(bx, by, bx + cardW, by + 42, 0xFF0B1917);
            g.fill(bx, by, bx + cardW, by + 1, 0xFF10B981);
            g.drawString(this.font, "● " + cam.id(), bx + 6, by + 6, 0xFF34D399, false);
            g.drawString(this.font, cam.x() + ", " + cam.y() + ", " + cam.z(), bx + cardW - 64, by + 6, 0xFF94A3B8, false);
            shown++;
        }
    }

    private void renderExploit(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, "WATCH DOGS ACTIVE EXPLOIT DECK", cx, cy, 0xFF34D399, false);
        g.drawString(this.font, "TARGET NETWORK NODES (TRACE GPS / REMOTE BANK SIPHON):", cx, cy + 40, 0xFF38BDF8, false);

        String self = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.getGameProfile().name() : "";
        List<String> targets = new ArrayList<>();
        for (String p : PhoneClientState.contacts) {
            if (!p.equals(self)) targets.add(p);
        }
        if (targets.isEmpty() && !self.isEmpty()) targets.add(self);

        int y = cy + 54;
        int shown = 0;
        for (String target : targets) {
            if (shown >= 5) break;
            g.fill(cx, y, cx + cw, y + 18, 0xFF0B1319);
            g.drawString(this.font, "> " + target, cx + 6, y + 5, 0xFFE2E8F0, false);
            y += 23;
            shown++;
        }

        // Last exploit status banner at bottom
        g.fill(cx, ly + LAPTOP_H - 28, cx + cw, ly + LAPTOP_H - 10, 0xFF0A1914);
        g.drawString(this.font, clip("STATUS: " + PhoneClientState.lastHackStatus, cw - 10), cx + 6, ly + LAPTOP_H - 23, 0xFFFBBF24, false);
    }

    private void renderIntel(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, "ICA CLASSIFIED INTEL ARCHIVE", cx, cy, 0xFFF59E0B, false);
        if (PhoneClientState.intelList.isEmpty()) {
            g.drawString(this.font, "No dossiers archived.", cx, cy + 22, 0xFF94A3B8, false);
            return;
        }
        intelIndex = Math.max(0, Math.min(intelIndex, PhoneClientState.intelList.size() - 1));
        PhoneClientState.IntelEntry entry = PhoneClientState.intelList.get(intelIndex);

        g.fill(cx, cy + 16, cx + cw, ly + LAPTOP_H - 38, 0xFF0B1319);
        g.fill(cx, cy + 16, cx + cw, cy + 18, 0xFFF59E0B);
        g.drawString(this.font, entry.classification() + "  [" + entry.time() + "]", cx + 8, cy + 24, 0xFFF59E0B, false);
        g.drawString(this.font, entry.title(), cx + 8, cy + 38, 0xFFF8FAFC, false);

        int y = cy + 54;
        for (String line : wrapText(entry.body(), cw - 18)) {
            if (y > ly + LAPTOP_H - 48) break;
            g.drawString(this.font, line, cx + 8, y, 0xFFCBD5E1, false);
            y += 11;
        }
    }

    private void renderDarknet(GuiGraphics g, int cx, int cy, int cw) {
        g.drawString(this.font, "ICA DARKNET // 100% CERTIFIED USELESS CONTRABAND", cx, cy, 0xFFEF4444, false);
        String[][] items = {
                {"Quantum USB Drive", "47 TB of encrypted Rickrolls"},
                {"Tactical Brick", "Aerodynamic masonry. Does nothing."},
                {"Agent 47's Rubber Duck", "Squeaks ominously. Strictly decorative."},
                {"Certified Ping-Pong Paddle", "I'm nice at ping pong."},
                {"Suspiciously Expensive Dirt", "Artisanal organic soil."},
                {"Invisible Cloak (Broken)", "Just an empty tunic. Zero stealth."},
                {"Fake Resurrection Potion", "Definitely won't revive anyone."}
        };
        int y = cy + 16;
        for (String[] it : items) {
            g.fill(cx, y, cx + cw - 68, y + 18, 0xFF140B10);
            g.drawString(this.font, it[0] + " - " + it[1], cx + 5, y + 5, 0xFFE2E8F0, false);
            y += 22;
        }
    }

    private String clip(String s, int maxPx) {
        if (this.font.width(s) <= maxPx) return s;
        String out = s;
        while (!out.isEmpty() && this.font.width(out + "...") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "...";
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
