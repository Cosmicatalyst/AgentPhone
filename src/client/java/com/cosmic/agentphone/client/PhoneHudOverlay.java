package com.cosmic.agentphone.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class PhoneHudOverlay {
    private PhoneHudOverlay() {}

    public static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Font font = mc.font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();

        // 0. Camera Shutter Flash
        if (PhoneClientState.cameraFlashTicks > 0) {
            int alpha = Math.min(220, PhoneClientState.cameraFlashTicks * 45);
            g.fill(0, 0, sw, sh, (alpha << 24) | 0x00FFFFFF);
        }

        // 0.5. Consuming Darkness Freeze Overlay (Mourning Call)
        if (PhoneClientState.darknessFreezeTicks > 0) {
            long now = System.currentTimeMillis();
            int pulse = (int) (Math.abs(Math.sin(now / 260.0)) * 45);
            int thick = 42 + pulse / 2;
            int edge = ((185 + pulse) << 24) | 0x00030306;
            int inner = ((110 + pulse / 2) << 24) | 0x00050308;
            // Pitch-black creeping darkness consuming screen edges!
            g.fill(0, 0, sw, thick, edge);
            g.fill(0, sh - thick, sw, sh, edge);
            g.fill(0, thick, thick, sh - thick, edge);
            g.fill(sw - thick, thick, sw, sh - thick, edge);
            g.fill(thick, thick, sw - thick, sh - thick, inner);
            // Pulsing crimson warning
            g.drawCenteredString(font, "DARKNESS CONSUMES YOU", sw / 2, sh / 2 - 22, 0xFFDC2626);
            g.drawCenteredString(font, String.format("PARALYZED · %.1fs", PhoneClientState.darknessFreezeTicks / 20.0), sw / 2, sh / 2 - 8, 0xFF94A3B8);
        }

        // 1. Tactical Phone Camera Viewfinder Mode
        if (PhoneClientState.cameraMode) {
            int pad = 16;
            int len = 22;
            int c = 0xE6FFFFFF;
            // Corner brackets
            g.fill(pad, pad, pad + len, pad + 2, c);
            g.fill(pad, pad, pad + 2, pad + len, c);
            g.fill(sw - pad - len, pad, sw - pad, pad + 2, c);
            g.fill(sw - pad - 2, pad, sw - pad, pad + len, c);
            g.fill(pad, sh - pad - 2, pad + len, sh - pad, c);
            g.fill(pad, sh - pad - len, pad + 2, sh - pad, c);
            g.fill(sw - pad - len, sh - pad - 2, sw - pad, sh - pad, c);
            g.fill(sw - pad - 2, sh - pad - len, sw - pad, sh - pad, c);

            // Center tactical crosshair
            int cx = sw / 2, cy = sh / 2;
            g.fill(cx - 8, cy, cx - 2, cy + 1, 0xCCEF4444);
            g.fill(cx + 3, cy, cx + 9, cy + 1, 0xCCEF4444);
            g.fill(cx, cy - 8, cx + 1, cy - 2, 0xCCEF4444);
            g.fill(cx, cy + 3, cx + 1, cy + 9, 0xCCEF4444);

            // Top & bottom camera telemetry bars
            g.fill(pad + 6, pad + 6, pad + 185, pad + 22, 0xAA0A0D12);
            g.drawString(font, "● CAM 4K  ·  " + PhoneClientState.nowClock() + "  ·  PHOTOS: " + PhoneClientState.photosTaken, pad + 12, pad + 10, 0xFFEF4444, false);

            int px = mc.player.blockPosition().getX();
            int py = mc.player.blockPosition().getY();
            int pz = mc.player.blockPosition().getZ();
            String gps = "GPS X:" + px + " Y:" + py + " Z:" + pz + "   [Y] SNAP PHOTO   [H] EXIT CAM";
            int gw = font.width(gps) + 14;
            g.fill(cx - gw / 2, sh - pad - 22, cx + gw / 2, sh - pad - 6, 0xB00A0D12);
            g.drawCenteredString(font, gps, cx, sh - pad - 18, 0xFFF8FAFC);
            return;
        }

        // 2. Hacked Security Camera CCTV Scanline Overlay
        if (PhoneClientState.cctvActive) {
            // Subtle green-tinted CCTV scanlines
            for (int sy = 0; sy < sh; sy += 4) {
                g.fill(0, sy, sw, sy + 1, 0x1810B981);
            }
            int pad = 12;
            int col = 0xFF10B981;
            g.fill(pad, pad, pad + 26, pad + 2, col);
            g.fill(pad, pad, pad + 2, pad + 26, col);
            g.fill(sw - pad - 26, pad, sw - pad, pad + 2, col);
            g.fill(sw - pad - 2, pad, sw - pad, pad + 26, col);
            g.fill(pad, sh - pad - 2, pad + 26, sh - pad, col);
            g.fill(pad, sh - pad - 26, pad + 2, sh - pad, col);
            g.fill(sw - pad - 26, sh - pad - 2, sw - pad, sh - pad, col);
            g.fill(sw - pad - 2, sh - pad - 26, sw - pad, sh - pad, col);

            boolean blink = (System.currentTimeMillis() / 500L) % 2 == 0;
            g.fill(pad + 8, pad + 8, pad + 240, pad + 38, 0xCC050A0E);
            g.drawString(font, (blink ? "● REC" : "  REC") + "  //  HIJACKED CCTV FEED", pad + 14, pad + 12, 0xFFEF4444, false);
            g.drawString(font, PhoneClientState.cctvLabel + " · " + PhoneClientState.nowClock(), pad + 14, pad + 24, 0xFF6EE7B7, false);

            String exitHint = "MOTORIZED CCTV FEED  ·  [H] OR [SHIFT] TO DISCONNECT";
            int ew = font.width(exitHint) + 16;
            g.fill(sw / 2 - ew / 2, sh - 32, sw / 2 + ew / 2, sh - 14, 0xCC050A0E);
            g.drawCenteredString(font, exitHint, sw / 2, sh - 27, 0xFFFDE68A);
        }

        if (mc.options.hideGui) return;

        // 3. Top-Left Active GPS Waypoint Tracker
        if (PhoneClientState.activeWaypoint != null) {
            PhoneClientState.WaypointEntry wp = PhoneClientState.activeWaypoint;
            double dx = wp.x() - mc.player.getX();
            double dz = wp.z() - mc.player.getZ();
            int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
            String line1 = "▲ " + wp.name() + "  (" + dist + "m)";
            String line2 = "X:" + wp.x() + " Y:" + wp.y() + " Z:" + wp.z();
            int bw = Math.max(font.width(line1), font.width(line2)) + 18;
            g.fill(10, 10, 10 + bw, 38, 0xDA0B0E14);
            g.fill(10, 10, 13, 38, 0xFF38BDF8);
            g.drawString(font, line1, 18, 14, 0xFF38BDF8, false);
            g.drawString(font, line2, 18, 26, 0xFFCBD5E1, false);
        }

        int y = 10;

        // 4. Call Status Banners (top-right)
        if ("RINGING_IN".equals(PhoneClientState.callState)) {
            int w = 216, h = 42, x = sw - w - 10;
            boolean pulse = (System.currentTimeMillis() / 350L) % 2 == 0;
            int border = pulse ? 0xFFEF4444 : 0xFF7F1D1D;
            g.fill(x, y, x + w, y + h, 0xE60B0E14);
            g.fill(x, y, x + 3, y + h, border);
            g.fill(x, y, x + w, y + 1, border);
            g.fill(x, y + h - 1, x + w, y + h, border);
            g.drawString(font, "INCOMING ENCRYPTED CALL", x + 10, y + 6, 0xFFEF4444, false);
            g.drawString(font, trim(font, PhoneClientState.callDisplay, w - 18), x + 10, y + 17, 0xFFF8FAFC, false);
            g.drawString(font, "[Y] ACCEPT   [H] DECLINE", x + 10, y + 29, 0xFF94A3B8, false);
            y += h + 6;
        } else if ("RINGING_OUT".equals(PhoneClientState.callState)) {
            int w = 196, h = 30, x = sw - w - 10;
            g.fill(x, y, x + w, y + h, 0xDF0B0E14);
            g.fill(x, y, x + 3, y + h, 0xFFF59E0B);
            g.drawString(font, "DIALING " + trim(font, PhoneClientState.callDisplay, 115) + "...", x + 10, y + 6, 0xFFFDE68A, false);
            g.drawString(font, "[H] CANCEL CALL", x + 10, y + 17, 0xFF94A3B8, false);
            y += h + 6;
        } else if ("ACTIVE".equals(PhoneClientState.callState)) {
            int w = 224, h = 30, x = sw - w - 10;
            g.fill(x, y, x + w, y + h, 0xDF0B0E14);
            g.fill(x, y, x + 3, y + h, PhoneClientState.callMuted ? 0xFFF59E0B : 0xFF10B981);
            String dur = PhoneClientState.formatCallDuration();
            String mode = PhoneClientState.callMuted ? "MUTED"
                    : (PhoneClientState.callSpeaker ? "3D SPEAKER" : (PhoneClientState.voiceLinked ? "SVC EARPIECE" : "ENC LINK"));
            g.drawString(font, "● " + trim(font, PhoneClientState.callDisplay, 122) + "  " + dur, x + 10, y + 6, 0xFF6EE7B7, false);
            g.drawString(font, mode + " · [H] END", x + 10, y + 17, 0xFF94A3B8, false);
            y += h + 6;
        }

        // 5. SMS / Bank / Intel / Hack Toast Notification
        if (PhoneClientState.toastTicksLeft > 0) {
            int w = 224, h = 36, x = sw - w - 10;
            g.fill(x, y, x + w, y + h, 0xE60D1117);
            g.fill(x, y, x + 3, y + h, PhoneClientState.toastColor);
            g.fill(x, y + h - 1, x + w, y + h, 0xFF1E293B);
            g.drawString(font, trim(font, PhoneClientState.toastTitle, w - 16), x + 10, y + 6, PhoneClientState.toastColor, false);
            g.drawString(font, trim(font, PhoneClientState.toastBody, w - 16), x + 10, y + 19, 0xFFE2E8F0, false);
        }

        // 6. Zipline Active Banner (Bottom Center)
        if (PhoneClientState.onZipline) {
            String ztxt = "ZIPLINE ENGAGED  ·  HOLD [SHIFT] TO DROP";
            int zw = font.width(ztxt) + 18;
            g.fill(sw / 2 - zw / 2, sh - 52, sw / 2 + zw / 2, sh - 36, 0xCC09111A);
            g.fill(sw / 2 - zw / 2, sh - 52, sw / 2 + zw / 2, sh - 51, 0xFF38BDF8);
            g.drawCenteredString(font, ztxt, sw / 2, sh - 48, 0xFF7DD3FC);
        }

        // 7. Falltolizer Superpowers Dock (Bottom-Right when unlocked)
        if (PhoneClientState.faltUnlocked) {
            int dw = 204;
            int dh = 36;
            int dx = sw - dw - 10;
            int dy = sh - dh - 10;
            g.fill(dx, dy, dx + dw, dy + dh, 0xD80A0609);
            g.fill(dx, dy, dx + dw, dy + 2, 0xFFDC2626);
            String grabTag = PhoneClientState.faltGrabActive
                    ? "HOLDING: " + trim(font, PhoneClientState.faltGrabTarget, 82)
                    : "MOURNING CALL // FALT";
            g.drawString(font, grabTag, dx + 7, dy + 6, PhoneClientState.faltGrabActive ? 0xFFFCA5A5 : 0xFFEF4444, false);
            if (PhoneClientState.faltShieldActive) {
                g.drawString(font, "SHIELD ON", dx + dw - 54, dy + 6, 0xFFFB7185, false);
            }
            g.drawString(font, "[Z]GRAB  [X]BEAM  [C]SHIELD  [R]FREEZE", dx + 7, dy + 20, 0xFFE2E8F0, false);
        }
    }

    private static String trim(Font font, String s, int maxPx) {
        if (s == null) return "";
        if (font.width(s) <= maxPx) return s;
        String out = s;
        while (out.length() > 1 && font.width(out + "...") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "...";
    }
}
