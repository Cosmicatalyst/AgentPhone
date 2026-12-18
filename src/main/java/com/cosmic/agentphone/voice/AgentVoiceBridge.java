package com.cosmic.agentphone.voice;

import java.util.UUID;

/**
 * Safe bridge to Simple Voice Chat (optional dependency).
 * Contains ZERO imports from de.maxhenkel.voicechat so AgentPhone never crashes
 * on servers/clients that do not have Simple Voice Chat installed.
 */
public final class AgentVoiceBridge {
    public interface VoiceHandler {
        boolean connectCall(UUID caller, UUID callee, String label);
        void endCall(UUID playerA, UUID playerB);
    }

    private static volatile VoiceHandler handler = null;

    private AgentVoiceBridge() {}

    public static void setHandler(VoiceHandler h) {
        handler = h;
    }

    public static boolean isAvailable() {
        return handler != null;
    }

    public static boolean connectCall(UUID caller, UUID callee, String label) {
        VoiceHandler h = handler;
        if (h == null) return false;
        try {
            return h.connectCall(caller, callee, label);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void endCall(UUID playerA, UUID playerB) {
        VoiceHandler h = handler;
        if (h == null) return;
        try {
            h.endCall(playerA, playerB);
        } catch (Throwable ignored) {
            // Safe no-op
        }
    }
}
