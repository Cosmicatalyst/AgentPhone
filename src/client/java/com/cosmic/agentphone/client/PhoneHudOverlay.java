package com.cosmic.agentphone.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class PhoneHudOverlay {
    private PhoneHudOverlay() {}

    public static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        Font font = mc.font;
        int sw = g.guiWidth();
        int y = 10;

        // 1. Incoming Call Banner (top-right, pulsing crimson)
        if ("RINGING_IN".equals(PhoneClientState.callState)) {
            int w = 210;
            int h = 42;
            int x = sw - w - 10;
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
        }
        // 2. Outgoing Ringing Pill
        else if ("RINGING_OUT".equals(PhoneClientState.callState)) {
            int w = 190;
            int h = 30;
            int x = sw - w - 10;
            g.fill(x, y, x + w, y + h, 0xDF0B0E14);
            g.fill(x, y, x + 3, y + h, 0xFFF59E0B);
            g.drawString(font, "DIALING " + trim(font, PhoneClientState.callDisplay, 110) + "...", x + 10, y + 6, 0xFFFDE68A, false);
            g.drawString(font, "[H] CANCEL CALL", x + 10, y + 17, 0xFF94A3B8, false);
            y += h + 6;
        }
        // 3. Active Call Pill (stays visible while filming!)
        else if ("ACTIVE".equals(PhoneClientState.callState)) {
            int w = 220;
            int h = 30;
            int x = sw - w - 10;
            g.fill(x, y, x + w, y + h, 0xDF0B0E14);
            g.fill(x, y, x + 3, y + h, PhoneClientState.callMuted ? 0xFFF59E0B : 0xFF10B981);
            String dur = PhoneClientState.formatCallDuration();
            String mode = PhoneClientState.callMuted ? "MUTED"
                    : (PhoneClientState.callSpeaker ? "3D SPEAKER" : (PhoneClientState.voiceLinked ? "SVC EARPIECE" : "ENC LINK"));
            g.drawString(font, "● " + trim(font, PhoneClientState.callDisplay, 120) + "  " + dur, x + 10, y + 6, 0xFF6EE7B7, false);
            g.drawString(font, mode + " · [H] END", x + 10, y + 17, 0xFF94A3B8, false);
            y += h + 6;
        }

        // 4. SMS / Intel Toast Notification
        if (PhoneClientState.toastTicksLeft > 0) {
            int w = 210;
            int h = 36;
            int x = sw - w - 10;
            g.fill(x, y, x + w, y + h, 0xE20D1117);
            g.fill(x, y, x + 3, y + h, PhoneClientState.toastColor);
            g.fill(x, y + h - 1, x + w, y + h, 0xFF1E293B);

            g.drawString(font, trim(font, PhoneClientState.toastTitle, w - 16), x + 10, y + 6, PhoneClientState.toastColor, false);
            g.drawString(font, trim(font, PhoneClientState.toastBody, w - 16), x + 10, y + 19, 0xFFE2E8F0, false);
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
