package com.cosmic.agentphone.voice;

import com.cosmic.agentphone.AgentPhoneMod;
import de.maxhenkel.voicechat.api.Position;
import de.maxhenkel.voicechat.api.ServerLevel;
import de.maxhenkel.voicechat.api.ServerPlayer;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.VolumeCategory;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.packets.LocationalSoundPacket;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Full Simple Voice Chat 2.6.x integration for AgentPhone:
 *  - Cross-map & cross-dimension private phone voice routing
 *  - Real-time 300 Hz - 3,400 Hz telephone bandpass DSP filter (sounds like a real tactical phone!)
 *  - Speakerphone mode (3D spatial LocationalSoundPacket so nearby players can overhear the call!)
 *  - Call Mute (mutes outgoing phone voice while keeping natural local proximity chat)
 *  - Custom "AgentPhone Calls" volume slider inside Simple Voice Chat's V menu
 *  - Solo /phone loopback mic test to preview the telephone voice filter by yourself
 */
public class AgentVoicePlugin implements VoicechatPlugin {
    private static final String VOLUME_CATEGORY_ID = "agentphone_calls";
    private static final float SPEAKERPHONE_RANGE = 14.0f;

    private volatile VoicechatServerApi serverApi;

    // Active peer links: playerUUID -> peerUUID
    private final Map<UUID, UUID> activePeer = new ConcurrentHashMap<>();
    // Per-player dedicated channel IDs for smooth playback
    private final Map<UUID, UUID> channelIds = new ConcurrentHashMap<>();
    // Per-player audio state
    private final Set<UUID> mutedPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> speakerphonePlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> hdAudioPlayers = ConcurrentHashMap.newKeySet(); // default is PHONE filter ON
    private final Set<UUID> loopbackPlayers = ConcurrentHashMap.newKeySet();

    // Per-speaker DSP filter & Opus codec state
    private final Map<UUID, SpeakerDSP> speakerDsp = new ConcurrentHashMap<>();

    private static final class SpeakerDSP {
        final OpusDecoder decoder;
        final OpusEncoder encoder;
        // 1-pole high-pass (~320 Hz at 48 kHz) & low-pass (~3200 Hz at 48 kHz) state
        float hpPrevIn = 0f;
        float hpPrevOut = 0f;
        float lpPrevOut = 0f;

        SpeakerDSP(VoicechatApi api) {
            this.decoder = api.createDecoder();
            this.encoder = api.createEncoder();
        }

        synchronized byte[] processTelephone(byte[] opusIn) {
            if (opusIn == null || opusIn.length == 0) return opusIn;
            short[] pcm = decoder.decode(opusIn);
            if (pcm == null || pcm.length == 0) return opusIn;

            // 48 kHz sample rate coefficients:
            // HPF fc ~ 340 Hz: alpha_hp = RC / (RC + dt) ~= 0.957
            // LPF fc ~ 3100 Hz: alpha_lp = dt / (RC + dt) ~= 0.29
            final float alphaHp = 0.957f;
            final float alphaLp = 0.29f;

            for (int i = 0; i < pcm.length; i++) {
                float x = pcm[i] / 32768.0f;
                // High-pass removes muddy bass rumble
                float hp = alphaHp * (hpPrevOut + x - hpPrevIn);
                hpPrevIn = x;
                hpPrevOut = hp;
                // Low-pass gives crisp narrowband telephone timbre
                float lp = lpPrevOut + alphaLp * (hp - lpPrevOut);
                lpPrevOut = lp;
                // Subtle soft-clip compression for clear tactical earpiece punch
                float driven = (float) Math.tanh(lp * 1.45f) * 0.92f;
                int s = Math.round(driven * 32767.0f);
                if (s > 32767) s = 32767;
                else if (s < -32768) s = -32768;
                pcm[i] = (short) s;
            }
            return encoder.encode(pcm);
        }

        void close() {
            try { if (!decoder.isClosed()) decoder.close(); } catch (Throwable ignored) {}
            try { if (!encoder.isClosed()) encoder.close(); } catch (Throwable ignored) {}
        }
    }

    @Override
    public String getPluginId() {
        return AgentPhoneMod.MOD_ID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        AgentPhoneMod.LOGGER.info("[AgentPhone] Simple Voice Chat plugin initialized.");
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, this::onServerStarted);
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophonePacket);
    }

    private void onServerStarted(VoicechatServerStartedEvent event) {
        this.serverApi = event.getVoicechat();

        // Register custom volume slider in Simple Voice Chat's V menu
        try {
            VolumeCategory phoneCat = serverApi.volumeCategoryBuilder()
                    .setId(VOLUME_CATEGORY_ID)
                    .setName("AgentPhone Calls")
                    .setDescription("Volume of incoming AgentPhone voice calls & speakerphone")
                    .build();
            serverApi.registerVolumeCategory(phoneCat);
        } catch (Throwable t) {
            AgentPhoneMod.LOGGER.warn("[AgentPhone] Could not register SVC volume category: {}", t.getMessage());
        }

        AgentVoiceBridge.setHandler(new AgentVoiceBridge.VoiceHandler() {
            @Override
            public boolean connectCall(UUID caller, UUID callee) {
                if (caller == null || callee == null) return false;
                activePeer.put(caller, callee);
                activePeer.put(callee, caller);
                channelIds.put(caller, UUID.randomUUID());
                channelIds.put(callee, UUID.randomUUID());
                mutedPlayers.remove(caller);
                mutedPlayers.remove(callee);
                speakerphonePlayers.remove(caller);
                speakerphonePlayers.remove(callee);
                return true;
            }

            @Override
            public void endCall(UUID playerA, UUID playerB) {
                cleanupPlayer(playerA);
                cleanupPlayer(playerB);
            }

            @Override
            public void setMuted(UUID player, boolean muted) {
                if (muted) mutedPlayers.add(player);
                else mutedPlayers.remove(player);
            }

            @Override
            public void setSpeakerphone(UUID player, boolean speaker) {
                if (speaker) speakerphonePlayers.add(player);
                else speakerphonePlayers.remove(player);
            }

            @Override
            public void setPhoneFilter(UUID player, boolean enabled) {
                if (enabled) hdAudioPlayers.remove(player);
                else hdAudioPlayers.add(player);
            }

            @Override
            public boolean toggleLoopback(UUID player) {
                if (loopbackPlayers.remove(player)) {
                    cleanupDspIfUnused(player);
                    return false;
                } else {
                    loopbackPlayers.add(player);
                    channelIds.computeIfAbsent(player, k -> UUID.randomUUID());
                    return true;
                }
            }
        });

        AgentPhoneMod.LOGGER.info("[AgentPhone] Simple Voice Chat server audio bridge ACTIVE (Telephone DSP + 3D Speakerphone)!");
    }

    private void cleanupPlayer(UUID id) {
        if (id == null) return;
        activePeer.remove(id);
        channelIds.remove(id);
        mutedPlayers.remove(id);
        speakerphonePlayers.remove(id);
        cleanupDspIfUnused(id);
    }

    private void cleanupDspIfUnused(UUID id) {
        if (!activePeer.containsKey(id) && !loopbackPlayers.contains(id)) {
            SpeakerDSP dsp = speakerDsp.remove(id);
            if (dsp != null) dsp.close();
        }
    }

    private void onMicrophonePacket(MicrophonePacketEvent event) {
        VoicechatServerApi api = this.serverApi;
        if (api == null) return;

        VoicechatConnection senderConn = event.getSenderConnection();
        if (senderConn == null || senderConn.getPlayer() == null) return;

        UUID senderId = senderConn.getPlayer().getUuid();
        MicrophonePacket micPacket = event.getPacket();
        byte[] rawOpus = micPacket.getOpusEncodedData();
        if (rawOpus == null || rawOpus.length == 0) return;

        // 1. Solo Telephone Loopback Test (/phone loopback)
        if (loopbackPlayers.contains(senderId)) {
            byte[] filtered = applyFilterIfEnabled(api, senderId, rawOpus, !hdAudioPlayers.contains(senderId));
            UUID chanId = channelIds.computeIfAbsent(senderId, k -> UUID.randomUUID());
            StaticSoundPacket loopbackPkt = micPacket.staticSoundPacketBuilder()
                    .channelId(chanId)
                    .opusEncodedData(filtered)
                    .category(VOLUME_CATEGORY_ID)
                    .build();
            api.sendStaticSoundPacketTo(senderConn, loopbackPkt);
        }

        // 2. Active Player-to-Player Phone Call
        UUID receiverId = activePeer.get(senderId);
        if (receiverId == null) return;

        // If sender muted their phone mic, skip transmitting on the call
        if (mutedPlayers.contains(senderId)) return;

        VoicechatConnection receiverConn = api.getConnectionOf(receiverId);
        if (receiverConn == null || !receiverConn.isConnected()) return;

        boolean useFilter = !hdAudioPlayers.contains(receiverId);
        byte[] outOpus = applyFilterIfEnabled(api, senderId, rawOpus, useFilter);
        UUID chanId = channelIds.computeIfAbsent(senderId, k -> UUID.randomUUID());

        // Always deliver crisp phone audio directly into receiver's ears
        StaticSoundPacket earpiecePkt = micPacket.staticSoundPacketBuilder()
                .channelId(chanId)
                .opusEncodedData(outOpus)
                .category(VOLUME_CATEGORY_ID)
                .build();
        api.sendStaticSoundPacketTo(receiverConn, earpiecePkt);

        // If receiver has SPEAKERPHONE ON, radiate 3D spatial audio around receiver so bystanders hear it!
        if (speakerphonePlayers.contains(receiverId)) {
            ServerPlayer receiverPlayer = receiverConn.getPlayer();
            if (receiverPlayer != null) {
                ServerLevel level = receiverPlayer.getServerLevel();
                Position pos = receiverPlayer.getPosition();
                Collection<ServerPlayer> nearby = api.getPlayersInRange(level, pos, SPEAKERPHONE_RANGE);
                LocationalSoundPacket spkPkt = micPacket.locationalSoundPacketBuilder()
                        .channelId(chanId)
                        .opusEncodedData(outOpus)
                        .position(pos)
                        .distance(SPEAKERPHONE_RANGE)
                        .category(VOLUME_CATEGORY_ID)
                        .build();
                for (ServerPlayer bystander : nearby) {
                    UUID bid = bystander.getUuid();
                    if (bid.equals(senderId) || bid.equals(receiverId)) continue;
                    VoicechatConnection bConn = api.getConnectionOf(bid);
                    if (bConn != null && bConn.isConnected()) {
                        api.sendLocationalSoundPacketTo(bConn, spkPkt);
                    }
                }
            }
        }
    }

    private byte[] applyFilterIfEnabled(VoicechatServerApi api, UUID speakerId, byte[] rawOpus, boolean enabled) {
        if (!enabled) return rawOpus;
        try {
            SpeakerDSP dsp = speakerDsp.computeIfAbsent(speakerId, k -> new SpeakerDSP(api));
            return dsp.processTelephone(rawOpus);
        } catch (Throwable ignored) {
            return rawOpus;
        }
    }
}
