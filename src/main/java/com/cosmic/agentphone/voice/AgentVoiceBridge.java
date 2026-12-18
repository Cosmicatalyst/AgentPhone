package com.cosmic.agentphone.voice;

import java.util.UUID;

/**
 * Safe bridge to Simple Voice Chat (optional dependency).
 * Contains ZERO imports from de.maxhenkel.voicechat so AgentPhone never crashes
 * on servers/clients without Simple Voice Chat installed.
 */
public final class AgentVoiceBridge {
    public interface VoiceHandler {
        boolean connectCall(UUID caller, UUID callee);
        void endCall(UUID playerA, UUID playerB);
        void setMuted(UUID player, boolean muted);
        void setSpeakerphone(UUID player, boolean speaker);
        void setPhoneFilter(UUID player, boolean enabled);
        boolean toggleLoopback(UUID player);
    }

    private static volatile VoiceHandler handler = null;

    private AgentVoiceBridge() {}

    public static void setHandler(VoiceHandler h) {
        handler = h;
    }

    public static boolean isAvailable() {
        return handler != null;
    }

    public static boolean connectCall(UUID caller, UUID callee) {
        VoiceHandler h = handler;
        if (h == null) return false;
        try {
            return h.connectCall(caller, callee);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void endCall(UUID playerA, UUID playerB) {
        VoiceHandler h = handler;
        if (h == null) return;
        try {
            h.endCall(playerA, playerB);
        } catch (Throwable ignored) {}
    }

    public static void setMuted(UUID player, boolean muted) {
        VoiceHandler h = handler;
        if (h != null) {
            try { h.setMuted(player, muted); } catch (Throwable ignored) {}
        }
    }

    public static void setSpeakerphone(UUID player, boolean speaker) {
        VoiceHandler h = handler;
        if (h != null) {
            try { h.setSpeakerphone(player, speaker); } catch (Throwable ignored) {}
        }
    }

    public static void setPhoneFilter(UUID player, boolean enabled) {
        VoiceHandler h = handler;
        if (h != null) {
            try { h.setPhoneFilter(player, enabled); } catch (Throwable ignored) {}
        }
    }

    public static boolean toggleLoopback(UUID player) {
        VoiceHandler h = handler;
        if (h == null) return false;
        try {
            return h.toggleLoopback(player);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
