package com.cosmic.agentphone.client;

import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Realistic Cyber-Intrusion Breach Console (v3.1):
 *  - REALISTIC mode (default): Live exploit stdout + Hexdump Memory Table + Root Shell Override command
 *  - ARCADE mode: Live Hexdump Memory Table + Fixed Oscillating Spacebar Signal Lock
 *  - Configurable via terminal: 'difficulty easy|normal|hard', 'mode realistic|arcade', 'vpn boost'
 *  - Fixed Stage-2 fresh timer + 250ms Spacebar debounce (zero premature 3rd-tap kickouts!)
 */
public class BreachMinigameScreen extends Screen {
    private enum Stage { HANDSHAKE, HEX_DUMP, ROOT_PROMPT, TIMING_LOCK, SUCCESS, FAILED }

    private static final int BOX_W = 332;
    private static final int BOX_H = 228;
    private static final String[] HEX_POOL = {
            "4F", "A7", "9C", "E2", "1D", "B8", "7A", "3E",
            "C5", "0F", "D4", "6B", "8E", "2A", "F1", "5C",
            "77", "47", "AA", "E9", "3B", "91", "64", "C0"
    };

    private final String hackTitle;
    private final String hackAction;
    private final String hackTarget;
    private final int difficulty; // 1=CCTV, 2=ATM, 3=TRACE/EMP, 4=SIPHON
    private final Screen returnScreen;
    private final Random rng = new Random();
    private final boolean vpnBoost;
    private final String diffMode;
    private final boolean realisticMode;

    private Stage stage = Stage.HANDSHAKE;
    private int bx, by;
    private long stageStartMs;
    private long stageDeadlineMs;
    private long stageDurationMs;
    private int iceTrace = 0; // 0..100%
    private long redFlashUntilMs = 0L;
    private long greenFlashUntilMs = 0L;
    private boolean payloadSent = false;

    // Live realistic stdout feed inside breach console
    private final List<String> liveLog = new ArrayList<>();

    // Stage 1: Hexdump Memory Injection
    private final List<String> targetSeq = new ArrayList<>();
    private final List<String> gridHex = new ArrayList<>();
    private int seqIndex = 0;
    private long lastScrambleMs = 0L;

    // Stage 2A (REALISTIC): Root Shell Override Command
    private String requiredRootCmd = "";
    private EditBox rootInput;
    private String rootFeedback = "";

    // Stage 2B (ARCADE): Fixed Oscillating Signal Timing Lock
    private int locksNeeded = 2;
    private int locksDone = 0;
    private float zoneCenter = 0.5f;
    private float zoneHalfWidth = 0.16f;
    private float cursorPos = 0.0f;
    private long timingStartMs = 0L;
    private long lastTimingTapMs = 0L;

    // Subtle background matrix seeds
    private final int[] rainOffsets = new int[30];
    private final int[] rainSpeeds = new int[30];

    public BreachMinigameScreen(String hackTitle, String hackAction, String hackTarget, int difficulty, Screen returnScreen) {
        super(Component.literal("ICE Firewall Breach"));
        this.hackTitle = hackTitle;
        this.hackAction = hackAction;
        this.hackTarget = hackTarget;
        this.difficulty = Math.max(1, Math.min(4, difficulty));
        this.returnScreen = returnScreen;
        this.diffMode = PhoneClientState.hackDifficulty;
        this.realisticMode = !"ARCADE".equalsIgnoreCase(PhoneClientState.hackMode);
        this.vpnBoost = PhoneClientState.vpnBoostActive;
        PhoneClientState.vpnBoostActive = false; // consume boost on breach start

        for (int i = 0; i < rainOffsets.length; i++) {
            rainOffsets[i] = rng.nextInt(200);
            rainSpeeds[i] = 1 + rng.nextInt(3);
        }

        this.locksNeeded = "EASY".equals(diffMode) ? 2 : (difficulty >= 3 ? 3 : 2);
        generateHexPuzzle();
        generateRootCommand();

        liveLog.add("[*] TARGET: " + hackTitle + " [ICE-" + this.difficulty + "]");
        liveLog.add(vpnBoost
                ? "[*] 3-HOP TOR PROXY MASK ACTIVE (-50% TRACE, +6s)"
                : "[*] ROUTE: DIRECT TOR RELAY (192.168.47.1)");
        liveLog.add("[*] PROFILING MEMORY SEGMENTS 0x0040..0x0070...");
        this.stageStartMs = System.currentTimeMillis();
    }

    private long computeStage1Ms() {
        long base = switch (diffMode) {
            case "EASY" -> 34000L;
            case "HARD" -> 16000L;
            default -> 24000L; // NORMAL: generous & fair
        };
        return base - (difficulty - 1) * 1200L + (vpnBoost ? 6000L : 0L);
    }

    private long computeStage2Ms() {
        long base = switch (diffMode) {
            case "EASY" -> 30000L;
            case "HARD" -> 14000L;
            default -> 22000L; // Fresh dedicated timer for Stage 2!
        };
        return base + (vpnBoost ? 6000L : 0L);
    }

    private int tracePenalty(int base) {
        int scaled = switch (diffMode) {
            case "EASY" -> Math.max(10, base / 2);
            case "HARD" -> base + 8;
            default -> base;
        };
        return vpnBoost ? Math.max(8, scaled / 2) : scaled;
    }

    private void addLog(String line) {
        liveLog.add(line);
        while (liveLog.size() > 6) liveLog.remove(0);
    }

    private void generateHexPuzzle() {
        List<String> pool = new ArrayList<>(List.of(HEX_POOL));
        Collections.shuffle(pool, rng);
        gridHex.clear();
        for (int i = 0; i < 16; i++) gridHex.add(pool.get(i));
        targetSeq.clear();
        int seqLen = "EASY".equals(diffMode) ? 2 : ("HARD".equals(diffMode) && difficulty >= 3 ? 4 : 3);
        List<String> picks = new ArrayList<>(gridHex);
        Collections.shuffle(picks, rng);
        for (int i = 0; i < seqLen; i++) targetSeq.add(picks.get(i));
        seqIndex = 0;
    }

    private void generateRootCommand() {
        String h1 = targetSeq.get(0);
        String h2 = targetSeq.get(targetSeq.size() - 1);
        if ("EASY".equals(diffMode)) {
            String[] pool = {
                    "sudo 0x" + h1,
                    "inject " + h1,
                    "bypass " + h2
            };
            requiredRootCmd = pool[rng.nextInt(pool.length)];
        } else if ("HARD".equals(diffMode)) {
            String[] pool = {
                    "ssh -k " + h1 + h2 + " root@10.0.47",
                    "inject --mem=0x" + h1 + h2 + " --force",
                    "sudo bypass --ice=" + difficulty + " " + h1 + h2
            };
            requiredRootCmd = pool[rng.nextInt(pool.length)];
        } else {
            // NORMAL: crisp, super realistic Linux/Kali commands!
            String[] pool = {
                    "sudo bypass 0x" + h1 + h2,
                    "inject 0x" + h1 + " " + h2,
                    "chmod +x " + h1 + ".sh",
                    "ssh -i " + h1 + " root@ica"
            };
            requiredRootCmd = pool[rng.nextInt(pool.length)];
        }
    }

    private void rollTimingZone() {
        float diffBonus = "EASY".equals(diffMode) ? 0.055f : ("HARD".equals(diffMode) ? -0.02f : 0.02f);
        zoneHalfWidth = Math.max(0.08f, 0.155f + diffBonus - difficulty * 0.01f - locksDone * 0.015f);
        zoneCenter = 0.22f + rng.nextFloat() * 0.56f;
    }

    @Override
    protected void init() {
        super.init();
        bx = (this.width - BOX_W) / 2;
        by = (this.height - BOX_H) / 2;
        rootInput = null;

        this.addRenderableWidget(Button.builder(Component.literal("ABORT"), b -> closeBack())
                .bounds(bx + BOX_W - 50, by + 5, 44, 15).build());

        if (stage == Stage.HEX_DUMP) {
            int cellW = 54;
            int cellH = 21;
            int startX = bx + 68;
            int startY = by + 106;
            for (int i = 0; i < 16; i++) {
                final int idx = i;
                int col = i % 4;
                int row = i / 4;
                String hex = gridHex.get(i);
                this.addRenderableWidget(Button.builder(Component.literal(hex), b -> onHexClicked(idx))
                        .bounds(startX + col * (cellW + 6), startY + row * (cellH + 4), cellW, cellH).build());
            }
        } else if (stage == Stage.ROOT_PROMPT) {
            rootInput = new EditBox(this.font, bx + 16, by + 156, BOX_W - 84, 20, Component.literal("Root Command"));
            rootInput.setMaxLength(64);
            rootInput.setHint(Component.literal("type exact override command & press Enter..."));
            this.addRenderableWidget(rootInput);
            this.setInitialFocus(rootInput);

            this.addRenderableWidget(Button.builder(Component.literal("EXEC"), b -> submitRootPrompt())
                    .bounds(bx + BOX_W - 64, by + 156, 48, 20).build());
        } else if (stage == Stage.TIMING_LOCK) {
            this.addRenderableWidget(Button.builder(Component.literal("[ INJECT PACKET / SPACE ]"), b -> attemptTimingLock())
                    .bounds(bx + 62, by + 174, BOX_W - 124, 24).build());
        }
    }

    private void onHexClicked(int idx) {
        if (stage != Stage.HEX_DUMP) return;
        String clicked = gridHex.get(idx);
        String needed = targetSeq.get(seqIndex);
        if (clicked.equals(needed)) {
            seqIndex++;
            greenFlashUntilMs = System.currentTimeMillis() + 180L;
            addLog("[+] OFFSET 0x" + clicked + " PATCHED (" + seqIndex + "/" + targetSeq.size() + ")");
            playTone(1.35f + seqIndex * 0.15f);
            if (seqIndex >= targetSeq.size()) {
                // Stage 1 complete! Advance to Stage 2 (if difficulty >= 2) with FRESH timer!
                if (difficulty >= 2) {
                    long now = System.currentTimeMillis();
                    stageDurationMs = computeStage2Ms();
                    stageDeadlineMs = now + stageDurationMs; // FRESH Stage 2 timer — fixes 3rd-tap timeout bug!
                    if (realisticMode) {
                        stage = Stage.ROOT_PROMPT;
                        rootFeedback = "";
                        addLog("[*] SHELL ESCALATED -> AWAITING ROOT OVERRIDE");
                    } else {
                        stage = Stage.TIMING_LOCK;
                        locksDone = 0;
                        timingStartMs = now;
                        lastTimingTapMs = now; // prevent accidental carry-over click
                        rollTimingZone();
                        addLog("[*] SYNCING PACKET TIMING LOCK...");
                    }
                    this.rebuildWidgets();
                } else {
                    enterSuccess();
                }
            } else if ("HARD".equals(diffMode) && difficulty >= 3) {
                Collections.shuffle(gridHex, rng);
                this.rebuildWidgets();
            }
        } else {
            int pen = tracePenalty(20);
            iceTrace = Math.min(100, iceTrace + pen);
            stageDeadlineMs -= ("EASY".equals(diffMode) ? 800L : 1500L);
            redFlashUntilMs = System.currentTimeMillis() + 260L;
            addLog("[!] SEGFAULT AT 0x" + clicked + " -> ICE TRACE +" + pen + "%");
            playError();
            if (!"EASY".equals(diffMode)) {
                Collections.shuffle(gridHex, rng);
            }
            if (iceTrace >= 100) {
                enterFailure("ICE COUNTERMEASURE TRIGGERED (100% TRACE)");
            } else {
                this.rebuildWidgets();
            }
        }
    }

    private void submitRootPrompt() {
        if (stage != Stage.ROOT_PROMPT || rootInput == null) return;
        String typed = rootInput.getValue().trim();
        if (typed.isEmpty()) return;
        // Strip decorative shell prompt if user typed "root@ica:~# ..."
        int hashIdx = typed.indexOf("# ");
        if (hashIdx >= 0 && hashIdx < 20) {
            typed = typed.substring(hashIdx + 2).trim();
        } else if (typed.startsWith("$ ")) {
            typed = typed.substring(2).trim();
        }
        String normTyped = typed.replaceAll("\\s+", " ");
        String normReq = requiredRootCmd.replaceAll("\\s+", " ");
        if (normTyped.equalsIgnoreCase(normReq)) {
            addLog("[+] ROOT OVERRIDE ACCEPTED: " + requiredRootCmd);
            enterSuccess();
        } else {
            int pen = tracePenalty(18);
            iceTrace = Math.min(100, iceTrace + pen);
            redFlashUntilMs = System.currentTimeMillis() + 260L;
            rootFeedback = "TYPE ONLY: " + requiredRootCmd + " (ICE +" + pen + "%)";
            addLog("[!] AUTH DENIED: '" + typed + "' (ICE +" + pen + "%)");
            playError();
            if (iceTrace >= 100) {
                enterFailure("ROOT AUTH LOCKOUT — IP TRACED");
            }
        }
    }

    private void attemptTimingLock() {
        if (stage != Stage.TIMING_LOCK) return;
        long now = System.currentTimeMillis();
        // 250ms debounce prevents double-firing Spacebar on button + keyPressed!
        if (now - lastTimingTapMs < 250L) return;
        lastTimingTapMs = now;

        if (Math.abs(cursorPos - zoneCenter) <= zoneHalfWidth) {
            locksDone++;
            greenFlashUntilMs = now + 220L;
            playTone(1.45f + locksDone * 0.2f);
            addLog("[+] SIGNAL LOCKED (" + locksDone + "/" + locksNeeded + ")");
            if (locksDone >= locksNeeded) {
                enterSuccess();
            } else {
                rollTimingZone();
            }
        } else {
            int pen = tracePenalty(22);
            iceTrace = Math.min(100, iceTrace + pen);
            redFlashUntilMs = now + 260L;
            addLog("[!] TIMING DESYNC -> ICE TRACE +" + pen + "%");
            playError();
            if (iceTrace >= 100) {
                enterFailure("SIGNAL DESYNC — FIREWALL LOCKOUT");
            }
        }
    }

    private void enterSuccess() {
        stage = Stage.SUCCESS;
        stageStartMs = System.currentTimeMillis();
        greenFlashUntilMs = stageStartMs + 450L;
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.5f);
        }
        this.rebuildWidgets();
    }

    private void enterFailure(String reason) {
        stage = Stage.FAILED;
        stageStartMs = System.currentTimeMillis();
        redFlashUntilMs = stageStartMs + 500L;
        PhoneClientState.appendTerminal("[BREACH FAILED] " + hackTitle + " :: " + reason);
        PhoneClientState.showToast("BREACH FAILED", reason, 0xFFEF4444, 130);
        playError();
        this.rebuildWidgets();
    }

    private void closeBack() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(returnScreen);
        }
    }

    private void playTone(float pitch) {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playSound(SoundEvents.NOTE_BLOCK_BIT.value(), 0.55f, pitch);
        }
    }

    private void playError() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.75f, 0.5f);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (stage == Stage.ROOT_PROMPT && rootInput != null && rootInput.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                submitRootPrompt();
                return true;
            }
        } else if (stage == Stage.TIMING_LOCK) {
            if (event.key() == GLFW.GLFW_KEY_SPACE || event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                // Consume BEFORE super.keyPressed so focused button never double-fires!
                attemptTimingLock();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();

        if (stage == Stage.HANDSHAKE) {
            if (now - stageStartMs >= 850L) {
                stage = Stage.HEX_DUMP;
                stageDurationMs = computeStage1Ms();
                stageDeadlineMs = now + stageDurationMs;
                lastScrambleMs = now;
                addLog("[+] MEMORY DUMP LOADED — LOCATE TARGET BYTES");
                playTone(1.2f);
                this.rebuildWidgets();
            }
        } else if (stage == Stage.HEX_DUMP || stage == Stage.ROOT_PROMPT || stage == Stage.TIMING_LOCK) {
            if (now >= stageDeadlineMs) {
                enterFailure("CONNECTION TIMED OUT — TRACE COMPLETE");
            } else if (stage == Stage.HEX_DUMP && "HARD".equals(diffMode) && difficulty >= 4 && now - lastScrambleMs >= 4200L) {
                lastScrambleMs = now;
                Collections.shuffle(gridHex, rng);
                this.rebuildWidgets();
            }
        } else if (stage == Stage.SUCCESS) {
            if (!payloadSent && now - stageStartMs >= 750L) {
                payloadSent = true;
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S(hackAction, hackTarget));
                if (!"HACK_CAM".equals(hackAction)) {
                    closeBack();
                } else if (this.minecraft != null) {
                    this.minecraft.setScreen(null);
                }
            }
        } else if (stage == Stage.FAILED) {
            if (now - stageStartMs >= 1150L) {
                closeBack();
            }
        }

        // Dark backdrop
        g.fill(0, 0, this.width, this.height, 0xBC02060B);

        int borderCol = 0xFF10B981;
        if (now < redFlashUntilMs) borderCol = 0xFFEF4444;
        else if (now < greenFlashUntilMs) borderCol = 0xFF34D399;
        else if (stage == Stage.FAILED) borderCol = 0xFFDC2626;

        g.fill(bx - 3, by - 3, bx + BOX_W + 3, by + BOX_H + 3, borderCol);
        g.fill(bx, by, bx + BOX_W, by + BOX_H, 0xFF030A07);

        // Subtle falling hex rain (floorMod-safe!)
        long tick = now / 100L;
        int rainSpan = BOX_H - 42;
        for (int i = 0; i < rainOffsets.length; i++) {
            int rx = bx + 6 + i * 11;
            if (rx > bx + BOX_W - 12) break;
            int ry = by + 28 + Math.floorMod(rainOffsets[i] + tick * rainSpeeds[i], rainSpan);
            String ch = HEX_POOL[Math.floorMod(i + tick, HEX_POOL.length)].substring(0, 1);
            g.drawString(this.font, ch, rx, ry, 0x1A10B981, false);
        }

        // Top header bar
        g.fill(bx, by, bx + BOX_W, by + 24, 0xFF071912);
        g.fill(bx, by + 24, bx + BOX_W, by + 25, borderCol);
        String tag = (realisticMode ? "KALI" : "ARCADE") + "/" + diffMode;
        g.drawString(this.font, clip("SSH // " + hackTitle + " [" + tag + "]", BOX_W - 64), bx + 8, by + 8, 0xFF34D399, false);

        // Active timer + ICE trace telemetry
        if (stage == Stage.HEX_DUMP || stage == Stage.ROOT_PROMPT || stage == Stage.TIMING_LOCK) {
            long remMs = Math.max(0L, stageDeadlineMs - now);
            float timeFrac = Math.max(0f, Math.min(1f, (float) remMs / (float) Math.max(1L, stageDurationMs)));
            int barW = BOX_W - 20;

            g.drawString(this.font, String.format("TTL: %.1fs", remMs / 1000.0), bx + 10, by + 29, timeFrac < 0.28f ? 0xFFF87171 : 0xFF38BDF8, false);
            String traceTxt = "ICE TRACE: " + iceTrace + "%" + (vpnBoost ? " [VPN]" : "");
            int tw = this.font.width(traceTxt);
            g.drawString(this.font, traceTxt, bx + BOX_W - 10 - tw, by + 29, iceTrace >= 50 ? 0xFFEF4444 : 0xFFFBBF24, false);

            g.fill(bx + 10, by + 40, bx + 10 + barW, by + 44, 0xFF0F172A);
            g.fill(bx + 10, by + 40, bx + 10 + (int) (barW * timeFrac), by + 44, timeFrac < 0.28f ? 0xFFEF4444 : 0xFF38BDF8);

            g.fill(bx + 10, by + 46, bx + 10 + barW, by + 49, 0xFF1F1215);
            g.fill(bx + 10, by + 46, bx + 10 + (int) (barW * (iceTrace / 100f)), by + 49, 0xFFEF4444);
        }

        switch (stage) {
            case HANDSHAKE -> renderHandshake(g, now);
            case HEX_DUMP -> renderHexDump(g);
            case ROOT_PROMPT -> renderRootPrompt(g);
            case TIMING_LOCK -> renderTimingLock(g, now);
            case SUCCESS -> renderResult(g, now, true);
            case FAILED -> renderResult(g, now, false);
        }

        super.render(g, mouseX, mouseY, delta);
    }

    private void renderHandshake(GuiGraphics g, long now) {
        float prog = Math.min(1f, (now - stageStartMs) / 850f);
        int cx = bx + BOX_W / 2;
        g.drawCenteredString(this.font, "MOUNTING KERNEL EXPLOIT FRAMEWORK...", cx, by + 68, 0xFF34D399);
        g.drawCenteredString(this.font, "CVE-2026-4701 // RSA-4096 BYPASS [ICE-" + difficulty + "]", cx, by + 84, 0xFF38BDF8);

        int barW = 230;
        int x0 = cx - barW / 2;
        g.fill(x0, by + 106, x0 + barW, by + 118, 0xFF0B1319);
        g.fill(x0 + 2, by + 108, x0 + 2 + (int) ((barW - 4) * prog), by + 116, 0xFF10B981);

        int ly = by + 132;
        for (String line : liveLog) {
            g.drawString(this.font, clip(line, BOX_W - 28), bx + 14, ly, 0xFF64748B, false);
            ly += 11;
        }
    }

    private void renderHexDump(GuiGraphics g) {
        int cx = bx + BOX_W / 2;
        g.drawString(this.font, "STEP 1: PATCH HEAP POINTERS IN ORDER", bx + 12, by + 56, 0xFF94A3B8, false);
        g.drawString(this.font, clip(liveLog.get(liveLog.size() - 1), BOX_W - 24), bx + 12, by + 68, 0xFF34D399, false);

        // Target byte sequence bar
        int slotW = 36;
        int totalW = targetSeq.size() * (slotW + 6) - 6;
        int sx = cx - totalW / 2;
        for (int i = 0; i < targetSeq.size(); i++) {
            int bg = (i < seqIndex) ? 0xFF065F46 : (i == seqIndex ? 0xFF0E7490 : 0xFF1E293B);
            int fg = (i < seqIndex) ? 0xFF6EE7B7 : (i == seqIndex ? 0xFFFFFFFF : 0xFF94A3B8);
            g.fill(sx, by + 83, sx + slotW, by + 97, bg);
            g.drawCenteredString(this.font, "0x" + targetSeq.get(i), sx + slotW / 2, by + 86, fg);
            sx += slotW + 6;
        }

        // Realistic hexdump memory addresses on the left of the 4x4 grid!
        String[] addrs = {"0x0040:", "0x0050:", "0x0060:", "0x0070:"};
        for (int r = 0; r < 4; r++) {
            g.drawString(this.font, addrs[r], bx + 14, by + 112 + r * 25, 0xFF475569, false);
        }
    }

    private void renderRootPrompt(GuiGraphics g) {
        int cx = bx + BOX_W / 2;
        g.drawString(this.font, "STEP 2: ROOT SHELL ESCALATION (TYPE & HIT ENTER)", bx + 14, by + 57, 0xFF34D399, false);

        // Live console log box
        g.fill(bx + 14, by + 70, bx + BOX_W - 14, by + 114, 0xFF020705);
        g.fill(bx + 14, by + 70, bx + BOX_W - 14, by + 71, 0xFF065F46);
        int ly = by + 75;
        int start = Math.max(0, liveLog.size() - 3);
        for (int i = start; i < liveLog.size(); i++) {
            g.drawString(this.font, clip(liveLog.get(i), BOX_W - 38), bx + 20, ly, 0xFF64748B, false);
            ly += 11;
        }

        // Command to execute box (dim prompt prefix, bright highlighted command!)
        g.fill(bx + 14, by + 120, bx + BOX_W - 14, by + 148, 0xFF071B14);
        g.fill(bx + 14, by + 120, bx + 17, by + 148, 0xFF10B981);
        g.drawString(this.font, "TYPE THIS EXACT COMMAND (NO PROMPT PREFIX):", bx + 24, by + 124, 0xFF94A3B8, false);
        String promptPrefix = "$ ";
        g.drawString(this.font, promptPrefix, bx + 24, by + 136, 0xFF475569, false);
        g.drawString(this.font, requiredRootCmd, bx + 24 + this.font.width(promptPrefix), by + 136, 0xFFFDE68A, false);

        if (!rootFeedback.isEmpty()) {
            g.drawCenteredString(this.font, clip(rootFeedback, BOX_W - 24), cx, by + 186, 0xFFF87171);
        } else {
            g.drawCenteredString(this.font, "Tip: Switch modes anytime in terminal ('mode arcade' / 'difficulty easy')", cx, by + 186, 0xFF475569);
        }
    }

    private void renderTimingLock(GuiGraphics g, long now) {
        int cx = bx + BOX_W / 2;
        g.drawCenteredString(this.font, "STEP 2: SIGNAL TIMING LOCK (" + locksDone + "/" + locksNeeded + ")", cx, by + 62, 0xFF34D399);
        g.drawCenteredString(this.font, "PRESS [SPACE] WHEN NEEDLE ENTERS GREEN ZONE", cx, by + 76, 0xFF94A3B8);

        double speedScale = "EASY".equals(diffMode) ? 0.72 : ("HARD".equals(diffMode) ? 1.18 : 0.92);
        double speed = (2.2 + difficulty * 0.45 + locksDone * 0.35) * speedScale;
        double phase = ((now - timingStartMs) / 1000.0) * speed;
        cursorPos = (float) (0.5 + 0.47 * Math.sin(phase));

        int barX = bx + 22;
        int barY = by + 106;
        int barW = BOX_W - 44;
        int barH = 26;

        g.fill(barX - 2, barY - 2, barX + barW + 2, barY + barH + 2, 0xFF1E293B);
        g.fill(barX, barY, barX + barW, barY + barH, 0xFF020806);

        int z0 = barX + (int) ((zoneCenter - zoneHalfWidth) * barW);
        int z1 = barX + (int) ((zoneCenter + zoneHalfWidth) * barW);
        g.fill(z0, barY, z1, barY + barH, 0xFF065F46);
        g.fill(z0, barY, z1, barY + 2, 0xFF34D399);
        g.fill(z0, barY + barH - 2, z1, barY + barH, 0xFF34D399);

        int nx = barX + (int) (cursorPos * barW);
        boolean inZone = Math.abs(cursorPos - zoneCenter) <= zoneHalfWidth;
        g.fill(nx - 2, barY - 4, nx + 2, barY + barH + 4, inZone ? 0xFFFFFFFF : 0xFF38BDF8);

        int pipX = cx - (locksNeeded * 28) / 2;
        for (int i = 0; i < locksNeeded; i++) {
            g.fill(pipX + i * 28, by + 146, pipX + i * 28 + 20, by + 154, i < locksDone ? 0xFF10B981 : 0xFF1E293B);
        }
    }

    private void renderResult(GuiGraphics g, long now, boolean ok) {
        int cx = bx + BOX_W / 2;
        String target = ok ? "ROOT ACCESS GRANTED" : "CONNECTION TERMINATED";
        float prog = Math.min(1f, (now - stageStartMs) / 420f);
        int revealed = (int) (target.length() * prog);
        StringBuilder glitch = new StringBuilder();
        String chars = "0123456789ABCDEF#$@%";
        for (int i = 0; i < target.length(); i++) {
            if (i < revealed || target.charAt(i) == ' ') {
                glitch.append(target.charAt(i));
            } else {
                glitch.append(chars.charAt(Math.floorMod((now / 40L) + i * 7L, chars.length())));
            }
        }
        g.fill(bx + 22, by + 84, bx + BOX_W - 22, by + 150, ok ? 0xFF052E16 : 0xFF450A0A);
        g.drawCenteredString(this.font, glitch.toString(), cx, by + 100, ok ? 0xFF4ADE80 : 0xFFF87171);
        g.drawCenteredString(this.font, ok ? "EXPLOIT PAYLOAD INJECTED — EXECUTING..." : "ICE TRACE DETECTED — SEVERING LINK", cx, by + 124, 0xFFE2E8F0);
    }

    private String clip(String s, int maxPx) {
        if (maxPx <= 10 || this.font.width(s) <= maxPx) return s;
        String out = s;
        while (!out.isEmpty() && this.font.width(out + "..") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "..";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
