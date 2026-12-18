package com.cosmic.agentphone;

import com.cosmic.agentphone.net.PhonePayloads;
import com.cosmic.agentphone.voice.AgentVoiceBridge;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PhoneServerManager {
    private PhoneServerManager() {}

    public static final class CallSession {
        public final UUID callerId;
        public final UUID calleeId; // null if scripted NPC/Handler call
        public final String callerDisplay;
        public final String calleeName;
        public volatile boolean active;
        public volatile boolean voiceLinked;

        public CallSession(UUID callerId, UUID calleeId, String callerDisplay, String calleeName) {
            this.callerId = callerId;
            this.calleeId = calleeId;
            this.callerDisplay = callerDisplay;
            this.calleeName = calleeName;
            this.active = false;
            this.voiceLinked = false;
        }
    }

    // Maps player UUID -> their current CallSession
    private static final Map<UUID, CallSession> CALLS = new ConcurrentHashMap<>();

    public static void syncContactsTo(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            names.add(p.getGameProfile().name());
        }
        ServerPlayNetworking.send(player, new PhonePayloads.ContactsSyncS2C(names));
        ServerPlayNetworking.send(player, new PhonePayloads.VoiceStatusS2C(AgentVoiceBridge.isAvailable(), false));
    }

    public static void syncContactsAll(MinecraftServer server) {
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            names.add(p.getGameProfile().name());
        }
        PhonePayloads.ContactsSyncS2C pkt = new PhonePayloads.ContactsSyncS2C(names);
        PhonePayloads.VoiceStatusS2C vpkt = new PhonePayloads.VoiceStatusS2C(AgentVoiceBridge.isAvailable(), false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, pkt);
            ServerPlayNetworking.send(p, vpkt);
        }
    }

    public static void handleCallOption(ServerPlayer player, PhonePayloads.CallOptionC2S pkt) {
        switch (pkt.option()) {
            case "MUTE" -> AgentVoiceBridge.setMuted(player.getUUID(), pkt.enabled());
            case "SPEAKER" -> AgentVoiceBridge.setSpeakerphone(player.getUUID(), pkt.enabled());
            case "FILTER" -> AgentVoiceBridge.setPhoneFilter(player.getUUID(), pkt.enabled());
            default -> {}
        }
    }

    public static void handleSendSms(ServerPlayer sender, PhonePayloads.SendSmsC2S pkt) {
        MinecraftServer server = sender.level().getServer();
        if (server == null) return;
        String text = pkt.text().trim();
        if (text.isEmpty()) return;
        if (text.length() > 240) text = text.substring(0, 240);

        String realSender = sender.getGameProfile().name();
        String alias = pkt.senderAlias().trim().isEmpty() ? realSender : pkt.senderAlias().trim();
        if (alias.length() > 24) alias = alias.substring(0, 24);

        ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.targetName());
        if (target == null) {
            ServerPlayNetworking.send(sender, new PhonePayloads.ReceiveSmsS2C(
                    pkt.targetName(), "SYSTEM", "Delivery failed: " + pkt.targetName() + " is offline.", false
            ));
            return;
        }

        String targetName = target.getGameProfile().name();
        // Echo outgoing to sender
        ServerPlayNetworking.send(sender, new PhonePayloads.ReceiveSmsS2C(targetName, alias, text, true));
        // Deliver incoming to target (if self-texting, avoid duplicate)
        if (!target.getUUID().equals(sender.getUUID())) {
            String peerKey = alias.equals(realSender) ? realSender : alias;
            ServerPlayNetworking.send(target, new PhonePayloads.ReceiveSmsS2C(peerKey, alias, text, false));
        }
    }

    public static void handleScriptedSms(String fromAlias, ServerPlayer target, String text) {
        ServerPlayNetworking.send(target, new PhonePayloads.ReceiveSmsS2C(fromAlias, fromAlias, text, false));
    }

    public static void handleScriptedCall(String fromAlias, ServerPlayer target) {
        endCallFor(target, "ENDED");
        CallSession session = new CallSession(null, target.getUUID(), fromAlias, target.getGameProfile().name());
        CALLS.put(target.getUUID(), session);
        ServerPlayNetworking.send(target, new PhonePayloads.CallStateS2C("RINGING_IN", fromAlias, fromAlias, false));
    }

    public static void handleCallAction(ServerPlayer player, PhonePayloads.CallActionC2S pkt) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;

        switch (pkt.action()) {
            case "DIAL" -> {
                ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.targetName());
                if (target == null || target.getUUID().equals(player.getUUID())) {
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("BUSY", pkt.targetName(), "UNREACHABLE", false));
                    return;
                }
                if (CALLS.containsKey(player.getUUID()) || CALLS.containsKey(target.getUUID())) {
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("BUSY", pkt.targetName(), "LINE BUSY", false));
                    return;
                }
                String realName = player.getGameProfile().name();
                String display = pkt.callerAlias().trim().isEmpty() ? realName : pkt.callerAlias().trim();
                CallSession session = new CallSession(player.getUUID(), target.getUUID(), display, target.getGameProfile().name());
                CALLS.put(player.getUUID(), session);
                CALLS.put(target.getUUID(), session);

                ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("RINGING_OUT", target.getGameProfile().name(), target.getGameProfile().name(), false));
                ServerPlayNetworking.send(target, new PhonePayloads.CallStateS2C("RINGING_IN", realName, display, false));
            }
            case "ACCEPT" -> {
                CallSession session = CALLS.get(player.getUUID());
                if (session == null || session.active) return;
                if (!player.getUUID().equals(session.calleeId)) return;

                session.active = true;
                if (session.callerId != null) {
                    ServerPlayer caller = server.getPlayerList().getPlayer(session.callerId);
                    boolean linked = AgentVoiceBridge.connectCall(session.callerId, session.calleeId);
                    session.voiceLinked = linked;
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("ACTIVE", session.callerDisplay, session.callerDisplay, linked));
                    if (caller != null) {
                        ServerPlayNetworking.send(caller, new PhonePayloads.CallStateS2C("ACTIVE", session.calleeName, session.calleeName, linked));
                    }
                } else {
                    // Scripted Handler/NPC call accepted
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("ACTIVE", session.callerDisplay, session.callerDisplay, false));
                }
            }
            case "DECLINE", "HANGUP" -> endCallFor(player, "ENDED");
            default -> {}
        }
    }

    public static void endCallFor(ServerPlayer player, String reason) {
        CallSession session = CALLS.remove(player.getUUID());
        if (session == null) return;

        MinecraftServer server = player.level().getServer();
        UUID otherId = player.getUUID().equals(session.callerId) ? session.calleeId : session.callerId;

        if (session.voiceLinked) {
            AgentVoiceBridge.endCall(session.callerId, session.calleeId);
        }
        ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C(reason, "", "", false));

        if (otherId != null) {
            CALLS.remove(otherId);
            if (server != null) {
                ServerPlayer other = server.getPlayerList().getPlayer(otherId);
                if (other != null) {
                    ServerPlayNetworking.send(other, new PhonePayloads.CallStateS2C(reason, "", "", false));
                }
            }
        }
    }

    public static void handleBurnerWipe(ServerPlayer player, boolean destroyHeld) {
        endCallFor(player, "ENDED");
        if (destroyHeld) {
            ItemStack main = player.getMainHandItem();
            if (main.getItem() instanceof AgentPhoneItem phone && phone.isBurner()) {
                main.shrink(1);
            } else {
                ItemStack off = player.getOffhandItem();
                if (off.getItem() instanceof AgentPhoneItem phone && phone.isBurner()) {
                    off.shrink(1);
                }
            }
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8f, 1.35f);
        ServerPlayNetworking.send(player, new PhonePayloads.BurnerWipeS2C("DEVICE WIPED — ALL LOCAL LOGS PURGED"));
    }

    public static void onDisconnect(ServerPlayer player) {
        endCallFor(player, "ENDED");
    }
}
