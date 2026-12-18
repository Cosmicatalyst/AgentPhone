package com.cosmic.agentphone.client;

import com.cosmic.agentphone.AgentPhoneMod;
import com.cosmic.agentphone.net.PhonePayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class AgentPhoneClient implements ClientModInitializer {
    private static KeyMapping openKey;
    private static KeyMapping acceptKey;
    private static KeyMapping hangupKey;
    private static int ringTicker = 0;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category cat = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "agentphone")
        );
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, cat
        ));
        acceptKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.accept_call", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, cat
        ));
        hangupKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.hangup_call", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, cat
        ));

        // Server -> Client packet handlers
        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.OpenPhoneS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> ctx.client().setScreen(new AgentPhoneScreen(pkt.burnerMode())))
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.ContactsSyncS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.contacts.clear();
                    PhoneClientState.contacts.addAll(pkt.players());
                    if (ctx.client().screen instanceof AgentPhoneScreen screen) {
                        screen.refreshIfOpen();
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.VoiceStatusS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.svcReady = pkt.svcInstalled();
                    PhoneClientState.loopbackActive = pkt.loopbackActive();
                    if (ctx.client().screen instanceof AgentPhoneScreen screen) {
                        screen.refreshIfOpen();
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.ReceiveSmsS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.addSms(pkt.peerKey(), pkt.displayFrom(), pkt.text(), pkt.outgoing());
                    if (!pkt.outgoing() && ctx.client().player != null) {
                        ctx.client().player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7f, 1.45f);
                    }
                    if (ctx.client().screen instanceof AgentPhoneScreen screen) {
                        screen.refreshIfOpen();
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.CallStateS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    switch (pkt.state()) {
                        case "RINGING_IN", "RINGING_OUT" -> {
                            PhoneClientState.callState = pkt.state();
                            PhoneClientState.callPeer = pkt.peerName();
                            PhoneClientState.callDisplay = pkt.displayLabel();
                            PhoneClientState.voiceLinked = false;
                            ringTicker = 0;
                        }
                        case "ACTIVE" -> {
                            PhoneClientState.callState = "ACTIVE";
                            PhoneClientState.callPeer = pkt.peerName();
                            PhoneClientState.callDisplay = pkt.displayLabel();
                            PhoneClientState.voiceLinked = pkt.voiceLinked();
                            PhoneClientState.callMuted = false;
                            PhoneClientState.callSpeaker = false;
                            PhoneClientState.callConnectedAtMs = System.currentTimeMillis();
                            if (ctx.client().player != null) {
                                ctx.client().player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
                            }
                        }
                        case "BUSY" -> {
                            PhoneClientState.callState = "IDLE";
                            PhoneClientState.showToast("CALL FAILED", pkt.displayLabel(), 0xFFEF4444, 100);
                            if (ctx.client().player != null) {
                                ctx.client().player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f, 0.6f);
                            }
                        }
                        default -> { // ENDED / IDLE
                            PhoneClientState.callState = "IDLE";
                            PhoneClientState.callPeer = "";
                            PhoneClientState.callDisplay = "";
                            PhoneClientState.voiceLinked = false;
                            PhoneClientState.showToast("CALL ENDED", "Encrypted line closed.", 0xFF64748B, 70);
                        }
                    }
                    if (ctx.client().screen instanceof AgentPhoneScreen screen) {
                        screen.refreshIfOpen();
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.IntelPushS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.addIntel(pkt.title(), pkt.body(), pkt.classification());
                    if (ctx.client().player != null) {
                        ctx.client().player.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.65f, 1.2f);
                    }
                    if (ctx.client().screen instanceof AgentPhoneScreen screen) {
                        screen.refreshIfOpen();
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.BurnerWipeS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> PhoneClientState.wipeLocalData(pkt.reason()))
        );

        // Client Tick: keybinds, ringtone pulse, toast fade
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (PhoneClientState.toastTicksLeft > 0) {
                PhoneClientState.toastTicksLeft--;
            }

            if (client.player != null) {
                if ("RINGING_IN".equals(PhoneClientState.callState)) {
                    if (ringTicker % 24 == 0) {
                        client.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 0.75f, 1.6f);
                    } else if (ringTicker % 24 == 4) {
                        client.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 0.75f, 1.9f);
                    }
                    ringTicker++;
                } else if ("RINGING_OUT".equals(PhoneClientState.callState)) {
                    if (ringTicker % 36 == 0) {
                        client.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.45f, 0.9f);
                    }
                    ringTicker++;
                }
            }

            while (openKey.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(new AgentPhoneScreen(false));
                }
            }
            while (acceptKey.consumeClick()) {
                if ("RINGING_IN".equals(PhoneClientState.callState)) {
                    ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("ACCEPT", "", ""));
                }
            }
            while (hangupKey.consumeClick()) {
                if (!"IDLE".equals(PhoneClientState.callState)) {
                    String act = "RINGING_IN".equals(PhoneClientState.callState) ? "DECLINE" : "HANGUP";
                    ClientPlayNetworking.send(new PhonePayloads.CallActionC2S(act, "", ""));
                }
            }
        });

        // HUD Overlay
        HudRenderCallback.EVENT.register(PhoneHudOverlay::render);
    }
}
