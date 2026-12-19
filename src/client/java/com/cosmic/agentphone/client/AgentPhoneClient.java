package com.cosmic.agentphone.client;

import com.cosmic.agentphone.AgentPhoneMod;
import com.cosmic.agentphone.net.MourningPayloads;
import com.cosmic.agentphone.net.PhonePayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class AgentPhoneClient implements ClientModInitializer {
    private static KeyMapping openKey;
    private static KeyMapping acceptKey;
    private static KeyMapping hangupKey;
    private static KeyMapping faltGrabKey;
    private static KeyMapping faltBeamKey;
    private static KeyMapping faltShieldKey;
    private static KeyMapping faltFreezeKey;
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
        faltGrabKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.falt_grab", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat
        ));
        faltBeamKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.falt_beam", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, cat
        ));
        faltShieldKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.falt_shield", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, cat
        ));
        faltFreezeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.agentphone.falt_freeze", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, cat
        ));

        ClientPlayNetworking.registerGlobalReceiver(MourningPayloads.MourningStateS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.faltUnlocked = pkt.faltUnlocked();
                    PhoneClientState.faltGrabActive = pkt.grabActive();
                    PhoneClientState.faltGrabTarget = pkt.grabTarget();
                    PhoneClientState.faltShieldActive = pkt.shieldActive();
                    PhoneClientState.darknessFreezeTicks = pkt.freezeTicks();
                    PhoneClientState.onZipline = pkt.onZipline();
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(MourningPayloads.OpenResurrectionS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> ctx.client().setScreen(new ResurrectionVectorScreen(pkt.fallenPlayers())))
        );

        // Server -> Client handlers
        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.OpenPhoneS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.cameraMode = false;
                    if ("LAPTOP".equals(pkt.initialTab())) {
                        ctx.client().setScreen(new HackerLaptopScreen());
                    } else {
                        ctx.client().setScreen(new AgentPhoneScreen(pkt.initialTab(), pkt.atAtm()));
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.ContactsSyncS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.contacts.clear();
                    PhoneClientState.contacts.addAll(pkt.players());
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.VoiceStatusS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.svcReady = pkt.svcInstalled();
                    PhoneClientState.loopbackActive = pkt.loopbackActive();
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.BankSyncS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.bankBalance = pkt.balance();
                    if (!pkt.notice().isEmpty()) {
                        PhoneClientState.bankNotice = pkt.notice();
                        int col = pkt.notice().contains("INSUFFICIENT") || pkt.notice().contains("DECLINED") || pkt.notice().contains("NO CASH")
                                ? 0xFFEF4444 : 0xFF10B981;
                        PhoneClientState.showToast("ICA BANK", pkt.notice(), col, 120);
                        if (ctx.client().player != null) {
                            ctx.client().player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.6f, col == 0xFF10B981 ? 1.6f : 0.6f);
                        }
                    }
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.CamerasSyncS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.cameras.clear();
                    for (String row : pkt.cameras()) {
                        String[] parts = row.split("\\|");
                        if (parts.length == 4) {
                            try {
                                PhoneClientState.cameras.add(new PhoneClientState.CameraEntry(
                                        parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])
                                ));
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.CctvStateS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.cctvActive = pkt.active();
                    PhoneClientState.cctvLabel = pkt.camLabel();
                    if (pkt.active()) {
                        ctx.client().setScreen(null);
                        if (ctx.client().player != null) {
                            ctx.client().player.playSound(SoundEvents.BEACON_ACTIVATE, 0.55f, 1.5f);
                        }
                    } else if (ctx.client().player != null) {
                        ctx.client().player.playSound(SoundEvents.BEACON_DEACTIVATE, 0.55f, 1.2f);
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.WaypointPushS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.addWaypoint(pkt.name(), pkt.x(), pkt.y(), pkt.z(), pkt.from(), true);
                    PhoneClientState.showToast("GPS PIN // " + pkt.from(), pkt.name() + " (" + pkt.x() + ", " + pkt.z() + ")", 0xFF38BDF8, 140);
                    if (ctx.client().player != null) {
                        ctx.client().player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7f, 1.8f);
                    }
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.HackResultS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.lastHackStatus = pkt.title() + ": " + pkt.detail();
                    PhoneClientState.appendTerminal((pkt.success() ? "[OK] " : "[ERR] ") + pkt.title() + " :: " + pkt.detail());
                    PhoneClientState.showToast(pkt.title(), pkt.detail(), pkt.success() ? 0xFF10B981 : 0xFFEF4444, 150);
                    if (ctx.client().player != null) {
                        ctx.client().player.playSound(
                                pkt.success() ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.NOTE_BLOCK_BASS.value(),
                                0.65f, pkt.success() ? 1.4f : 0.55f
                        );
                    }
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.ReceiveSmsS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.addSms(pkt.peerKey(), pkt.displayFrom(), pkt.text(), pkt.outgoing());
                    if (!pkt.outgoing() && ctx.client().player != null) {
                        ctx.client().player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7f, 1.45f);
                    }
                    refreshScreen(ctx.client());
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
                        default -> {
                            PhoneClientState.callState = "IDLE";
                            PhoneClientState.callPeer = "";
                            PhoneClientState.callDisplay = "";
                            PhoneClientState.voiceLinked = false;
                            PhoneClientState.showToast("CALL ENDED", "Encrypted line closed.", 0xFF64748B, 70);
                        }
                    }
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.IntelPushS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> {
                    PhoneClientState.addIntel(pkt.title(), pkt.body(), pkt.classification());
                    if (ctx.client().player != null) {
                        ctx.client().player.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.65f, 1.2f);
                    }
                    refreshScreen(ctx.client());
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.BurnerWipeS2C.TYPE, (pkt, ctx) ->
                ctx.client().execute(() -> PhoneClientState.wipeLocalData(pkt.reason()))
        );

        // Client Tick: keybinds, ringtones, camera snap, CCTV exit
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (PhoneClientState.toastTicksLeft > 0) PhoneClientState.toastTicksLeft--;
            if (PhoneClientState.cameraFlashTicks > 0) PhoneClientState.cameraFlashTicks--;
            if (PhoneClientState.darknessFreezeTicks > 0) PhoneClientState.darknessFreezeTicks--;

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
                if (PhoneClientState.cameraMode) {
                    PhoneClientState.cameraMode = false;
                } else if (client.screen == null) {
                    client.setScreen(new AgentPhoneScreen("HOME", false));
                }
            }

            while (acceptKey.consumeClick()) {
                if (PhoneClientState.cameraMode) {
                    // [Y] snaps a real screenshot inside Phone Camera Mode!
                    PhoneClientState.photosTaken++;
                    PhoneClientState.cameraFlashTicks = 5;
                    if (client.player != null) {
                        client.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.8f, 2.0f);
                    }
                    Screenshot.grab(client.gameDirectory, client.getMainRenderTarget(), msg ->
                            PhoneClientState.showToast("PHOTO SAVED", "Saved to screenshots/ (#" + PhoneClientState.photosTaken + ")", 0xFF38BDF8, 100)
                    );
                } else if ("RINGING_IN".equals(PhoneClientState.callState)) {
                    ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("ACCEPT", "", ""));
                }
            }

            while (hangupKey.consumeClick()) {
                if (PhoneClientState.cameraMode) {
                    PhoneClientState.cameraMode = false;
                    PhoneClientState.showToast("CAMERA CLOSED", "Returned to normal view.", 0xFF64748B, 60);
                } else if (PhoneClientState.cctvActive) {
                    ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("EXIT_CAM", ""));
                } else if (!"IDLE".equals(PhoneClientState.callState)) {
                    String act = "RINGING_IN".equals(PhoneClientState.callState) ? "DECLINE" : "HANGUP";
                    ClientPlayNetworking.send(new PhonePayloads.CallActionC2S(act, "", ""));
                }
            }

            // Falltolizer Keybind Abilities (no item needed!)
            if (client.screen == null) {
                while (faltGrabKey.consumeClick()) {
                    ClientPlayNetworking.send(new MourningPayloads.FaltAbilityC2S("GRAB"));
                }
                while (faltBeamKey.consumeClick()) {
                    ClientPlayNetworking.send(new MourningPayloads.FaltAbilityC2S("BEAM"));
                }
                while (faltShieldKey.consumeClick()) {
                    ClientPlayNetworking.send(new MourningPayloads.FaltAbilityC2S("SHIELD"));
                }
                while (faltFreezeKey.consumeClick()) {
                    ClientPlayNetworking.send(new MourningPayloads.FaltAbilityC2S("FREEZE"));
                }
            }
        });

        HudRenderCallback.EVENT.register(PhoneHudOverlay::render);
    }

    private static void refreshScreen(Minecraft client) {
        if (client.screen instanceof AgentPhoneScreen screen) {
            screen.refreshIfOpen();
        } else if (client.screen instanceof HackerLaptopScreen laptop) {
            laptop.refreshIfOpen();
        }
    }
}
