package com.cosmic.agentphone.client;

import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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
 * Multi-stage hard animated hacking breach screen:
 *  - Stage 0: Animated RSA Handshake & Matrix Hex Rain
 *  - Stage 1: Timed 4x4 Hex Cipher Matrix Crack (wrong clicks raise ICE Trace!)
 *  - Stage 2: Fast Oscillating Signal Timing Lock (for difficulty >= 2; press SPACE or click INJECT)
 *  - Stage 3: Animated ACCESS GRANTED / FAILED decryption cascade
 */
public class BreachMinigameScreen extends Screen {
    private enum Stage { HANDSHAKE, HEX_MATRIX, TIMING_LOCK, SUCCESS, FAILED }

    private static final int BOX_W = 300;
    private static final int BOX_H = 218;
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

    private Stage stage = Stage.HANDSHAKE;
    private int bx, by;
    private long stageStartMs;
    private long breachDeadlineMs;
    private long totalDurationMs;
    private int iceTrace = 0; // 0..100%
    private long redFlashUntilMs = 0L;
    private long greenFlashUntilMs = 0L;
    private boolean payloadSent = false;

    // Stage 1: Hex Cipher Matrix
    private final List<String> targetSeq = new ArrayList<>();
    private final List<String> gridHex = new ArrayList<>();
    private int seqIndex = 0;
    private long lastScrambleMs = 0L;

    // Stage 2: Oscillating Signal Timing Lock
    private int locksNeeded = 2;
    private int locksDone = 0;
    private float zoneCenter = 0.5f;
    private float zoneHalfWidth = 0.14f;
    private float cursorPos = 0.0f;
    private long timingStartMs = 0L;

    // Matrix rain animation seeds
    private final int[] rainOffsets = new int[28];
    private final int[] rainSpeeds = new int[28];

    public BreachMinigameScreen(String hackTitle, String hackAction, String hackTarget, int difficulty, Screen returnScreen) {
        super(Component.literal("ICE Firewall Breach"));
        this.hackTitle = hackTitle;
        this.hackAction = hackAction;
        this.hackTarget = hackTarget;
        this.difficulty = Math.max(1, Math.min(4, difficulty));
        this.returnScreen = returnScreen;

        for (int i = 0; i < rainOffsets.length; i++) {
            rainOffsets[i] = rng.nextInt(200);
            rainSpeeds[i] = 2 + rng.nextInt(4);
        }

        this.locksNeeded = difficulty >= 3 ? 3 : 2;
        this.totalDurationMs = switch (this.difficulty) {
            case 1 -> 15000L;
            case 2 -> 14000L;
            case 3 -> 13000L;
            default -> 12000L;
        };
        generateHexPuzzle();
        this.stageStartMs = System.currentTimeMillis();
    }

    private void generateHexPuzzle() {
        List<String> pool = new ArrayList<>(List.of(HEX_POOL));
        Collections.shuffle(pool, rng);
        gridHex.clear();
        for (int i = 0; i < 16; i++) {
            gridHex.add(pool.get(i));
        }
        targetSeq.clear();
        int seqLen = difficulty >= 3 ? 4 : 3;
        List<String> picks = new ArrayList<>(gridHex);
        Collections.shuffle(picks, rng);
        for (int i = 0; i < seqLen; i++) {
            targetSeq.add(picks.get(i));
        }
        seqIndex = 0;
    }

    private void rollTimingZone() {
        zoneHalfWidth = Math.max(0.065f, 0.145f - difficulty * 0.015f - locksDone * 0.018f);
        zoneCenter = 0.22f + rng.nextFloat() * 0.56f;
    }

    @Override
    protected void init() {
        super.init();
        bx = (this.width - BOX_W) / 2;
        by = (this.height - BOX_H) / 2;

        // Abort button
        this.addRenderableWidget(Button.builder(Component.literal("ABORT"), b -> closeBack())
                .bounds(bx + BOX_W - 50, by + 6, 44, 15).build());

        if (stage == Stage.HEX_MATRIX) {
            int cellW = 54;
            int cellH = 22;
            int startX = bx + (BOX_W - (cellW * 4 + 18)) / 2;
            int startY = by + 92;
            for (int i = 0; i < 16; i++) {
                final int idx = i;
                int col = i % 4;
                int row = i / 4;
                String hex = gridHex.get(i);
                this.addRenderableWidget(Button.builder(Component.literal("0x" + hex), b -> onHexClicked(idx))
                        .bounds(startX + col * (cellW + 6), startY + row * (cellH + 5), cellW, cellH).build());
            }
        } else if (stage == Stage.TIMING_LOCK) {
            this.addRenderableWidget(Button.builder(Component.literal("[ INJECT SIGNAL / SPACE ]"), b -> attemptTimingLock())
                    .bounds(bx + 54, by + 166, BOX_W - 108, 24).build());
        }
    }

    private void onHexClicked(int idx) {
        if (stage != Stage.HEX_MATRIX) return;
        String clicked = gridHex.get(idx);
        String needed = targetSeq.get(seqIndex);
        if (clicked.equals(needed)) {
            seqIndex++;
            greenFlashUntilMs = System.currentTimeMillis() + 180L;
            playTone(1.35f + seqIndex * 0.15f);
            if (seqIndex >= targetSeq.size()) {
                if (difficulty >= 2) {
                    stage = Stage.TIMING_LOCK;
                    locksDone = 0;
                    timingStartMs = System.currentTimeMillis();
                    rollTimingZone();
                    this.rebuildWidgets();
                } else {
                    enterSuccess();
                }
            } else if (difficulty >= 3) {
                // Scramble grid on high difficulty after every correct click!
                Collections.shuffle(gridHex, rng);
                this.rebuildWidgets();
            }
        } else {
            // Wrong hex -> ICE Trace spike + time penalty + scramble!
            iceTrace = Math.min(100, iceTrace + 28);
            breachDeadlineMs -= 2000L;
            redFlashUntilMs = System.currentTimeMillis() + 260L;
            playError();
            Collections.shuffle(gridHex, rng);
            if (iceTrace >= 100) {
                enterFailure("ICE COUNTERMEASURE TRIGGERED (100% TRACE)");
            } else {
                this.rebuildWidgets();
            }
        }
    }

    private void attemptTimingLock() {
        if (stage != Stage.TIMING_LOCK) return;
        if (Math.abs(cursorPos - zoneCenter) <= zoneHalfWidth) {
            locksDone++;
            greenFlashUntilMs = System.currentTimeMillis() + 200L;
            playTone(1.5f + locksDone * 0.2f);
            if (locksDone >= locksNeeded) {
                enterSuccess();
            } else {
                rollTimingZone();
            }
        } else {
            iceTrace = Math.min(100, iceTrace + 26);
            redFlashUntilMs = System.currentTimeMillis() + 260L;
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
        if (stage == Stage.TIMING_LOCK && (event.key() == GLFW.GLFW_KEY_SPACE || event.key() == GLFW.GLFW_KEY_ENTER)) {
            attemptTimingLock();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();

        // Advance timed stages
        if (stage == Stage.HANDSHAKE) {
            if (now - stageStartMs >= 950L) {
                stage = Stage.HEX_MATRIX;
                breachDeadlineMs = now + totalDurationMs;
                lastScrambleMs = now;
                playTone(1.2f);
                this.rebuildWidgets();
            }
        } else if (stage == Stage.HEX_MATRIX || stage == Stage.TIMING_LOCK) {
            if (now >= breachDeadlineMs) {
                enterFailure("CONNECTION TIMED OUT — TRACE COMPLETE");
            } else if (stage == Stage.HEX_MATRIX && difficulty >= 4 && now - lastScrambleMs >= 3200L) {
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

        // Backdrop
        g.fill(0, 0, this.width, this.height, 0xB802060B);

        // Outer border with reactive red/green flash
        int borderCol = 0xFF10B981;
        if (now < redFlashUntilMs) borderCol = 0xFFEF4444;
        else if (now < greenFlashUntilMs) borderCol = 0xFF34D399;
        else if (stage == Stage.FAILED) borderCol = 0xFFDC2626;

        g.fill(bx - 3, by - 3, bx + BOX_W + 3, by + BOX_H + 3, borderCol);
        g.fill(bx, by, bx + BOX_W, by + BOX_H, 0xFF030B08);

        // Animated Matrix Hex Rain background (use floorMod to prevent 64->32 bit negative wrap!)
        long tick = now / 90L;
        int rainSpan = BOX_H - 42;
        for (int i = 0; i < rainOffsets.length; i++) {
            int rx = bx + 6 + i * 10;
            if (rx > bx + BOX_W - 12) break;
            int ry = by + 28 + Math.floorMod(rainOffsets[i] + tick * rainSpeeds[i], rainSpan);
            String ch = HEX_POOL[Math.floorMod(i + tick, HEX_POOL.length)].substring(0, 1);
            g.drawString(this.font, ch, rx, ry, 0x2610B981, false);
        }

        // Top header bar
        g.fill(bx, by, bx + BOX_W, by + 24, 0xFF071912);
        g.fill(bx, by + 24, bx + BOX_W, by + 25, borderCol);
        g.drawString(this.font, "BREACH // " + clip(hackTitle, 195), bx + 8, by + 8, 0xFF34D399, false);

        // Timer + ICE Trace bars (during active minigame)
        if (stage == Stage.HEX_MATRIX || stage == Stage.TIMING_LOCK) {
            long remMs = Math.max(0L, breachDeadlineMs - now);
            float timeFrac = Math.max(0f, Math.min(1f, (float) remMs / (float) totalDurationMs));
            int barW = BOX_W - 20;

            g.drawString(this.font, String.format("TIME: %.1fs", remMs / 1000.0), bx + 10, by + 30, timeFrac < 0.3f ? 0xFFF87171 : 0xFF38BDF8, false);
            g.drawString(this.font, "ICE TRACE: " + iceTrace + "%  [LVL " + difficulty + "]", bx + BOX_W - 118, by + 30, iceTrace >= 50 ? 0xFFEF4444 : 0xFFFBBF24, false);

            // Timer bar
            g.fill(bx + 10, by + 42, bx + 10 + barW, by + 47, 0xFF0F172A);
            g.fill(bx + 10, by + 42, bx + 10 + (int) (barW * timeFrac), by + 47, timeFrac < 0.3f ? 0xFFEF4444 : 0xFF38BDF8);

            // ICE trace bar
            g.fill(bx + 10, by + 50, bx + 10 + barW, by + 54, 0xFF1F1215);
            g.fill(bx + 10, by + 50, bx + 10 + (int) (barW * (iceTrace / 100f)), by + 54, 0xFFEF4444);
        }

        switch (stage) {
            case HANDSHAKE -> renderHandshake(g, now);
            case HEX_MATRIX -> renderHexHeader(g);
            case TIMING_LOCK -> renderTimingLock(g, now);
            case SUCCESS -> renderResult(g, now, true);
            case FAILED -> renderResult(g, now, false);
        }

        super.render(g, mouseX, mouseY, delta);
    }

    private void renderHandshake(GuiGraphics g, long now) {
        float prog = Math.min(1f, (now - stageStartMs) / 950f);
        int cx = bx + BOX_W / 2;
        g.drawCenteredString(this.font, "INITIALIZING ZERO-DAY EXPLOIT...", cx, by + 76, 0xFF34D399);
        g.drawCenteredString(this.font, "BYPASSING RSA-4096 // ICE LEVEL " + difficulty, cx, by + 92, 0xFF38BDF8);

        int barW = 220;
        int x0 = cx - barW / 2;
        g.fill(x0, by + 116, x0 + barW, by + 128, 0xFF0B1319);
        g.fill(x0 + 2, by + 118, x0 + 2 + (int) ((barW - 4) * prog), by + 126, 0xFF10B981);
        g.drawCenteredString(this.font, (int) (prog * 100) + "% PACKETS INJECTED", cx, by + 138, 0xFF94A3B8);
    }

    private void renderHexHeader(GuiGraphics g) {
        int cx = bx + BOX_W / 2;
        g.drawCenteredString(this.font, "STAGE 1: CLICK HEX CIPHER IN ORDER", cx, by + 60, 0xFF94A3B8);

        int slotW = 34;
        int totalW = targetSeq.size() * (slotW + 6) - 6;
        int sx = cx - totalW / 2;
        for (int i = 0; i < targetSeq.size(); i++) {
            int bg = (i < seqIndex) ? 0xFF065F46 : (i == seqIndex ? 0xFF0E7490 : 0xFF1E293B);
            int fg = (i < seqIndex) ? 0xFF6EE7B7 : (i == seqIndex ? 0xFFFFFFFF : 0xFF94A3B8);
            g.fill(sx, by + 72, sx + slotW, by + 86, bg);
            g.drawCenteredString(this.font, targetSeq.get(i), sx + slotW / 2, by + 75, fg);
            sx += slotW + 6;
        }
    }

    private void renderTimingLock(GuiGraphics g, long now) {
        int cx = bx + BOX_W / 2;
        g.drawCenteredString(this.font, "STAGE 2: SIGNAL TIMING LOCK (" + locksDone + "/" + locksNeeded + ")", cx, by + 66, 0xFF34D399);
        g.drawCenteredString(this.font, "HIT [SPACE] OR CLICK WHEN NEEDLE ENTERS GREEN ZONE!", cx, by + 80, 0xFF94A3B8);

        // Compute fast oscillating needle
        double speed = 2.6 + difficulty * 0.65 + locksDone * 0.55;
        double phase = ((now - timingStartMs) / 1000.0) * speed;
        cursorPos = (float) (0.5 + 0.48 * Math.sin(phase));

        int barX = bx + 20;
        int barY = by + 110;
        int barW = BOX_W - 40;
        int barH = 26;

        // Track background
        g.fill(barX - 2, barY - 2, barX + barW + 2, barY + barH + 2, 0xFF1E293B);
        g.fill(barX, barY, barX + barW, barY + barH, 0xFF020806);

        // Target green breach zone
        int z0 = barX + (int) ((zoneCenter - zoneHalfWidth) * barW);
        int z1 = barX + (int) ((zoneCenter + zoneHalfWidth) * barW);
        g.fill(z0, barY, z1, barY + barH, 0xFF065F46);
        g.fill(z0, barY, z1, barY + 2, 0xFF34D399);
        g.fill(z0, barY + barH - 2, z1, barY + barH, 0xFF34D399);

        // Sweeping needle
        int nx = barX + (int) (cursorPos * barW);
        boolean inZone = Math.abs(cursorPos - zoneCenter) <= zoneHalfWidth;
        g.fill(nx - 2, barY - 4, nx + 2, barY + barH + 4, inZone ? 0xFFFFFFFF : 0xFF38BDF8);

        // Lock progress pips
        int pipX = cx - (locksNeeded * 28) / 2;
        for (int i = 0; i < locksNeeded; i++) {
            g.fill(pipX + i * 28, by + 146, pipX + i * 28 + 20, by + 154, i < locksDone ? 0xFF10B981 : 0xFF1E293B);
        }
    }

    private void renderResult(GuiGraphics g, long now, boolean ok) {
        int cx = bx + BOX_W / 2;
        String target = ok ? "ACCESS GRANTED" : "BREACH FAILED";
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
        g.fill(bx + 24, by + 84, bx + BOX_W - 24, by + 146, ok ? 0xFF052E16 : 0xFF450A0A);
        g.drawCenteredString(this.font, glitch.toString(), cx, by + 100, ok ? 0xFF4ADE80 : 0xFFF87171);
        g.drawCenteredString(this.font, ok ? "PAYLOAD INJECTED — EXECUTING..." : "ICE TRACE DETECTED — DISCONNECTING", cx, by + 122, 0xFFE2E8F0);
    }

    private String clip(String s, int maxPx) {
        if (this.font.width(s) <= maxPx) return s;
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
