package com.cosmic.agentphone.client;

import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Agency OS v2.0 Smartphone UI:
 * Lock Screen (PIN + Live/MC Clock) -> 3x3 App Home Grid ->
 * MSG, CALL (SVC DSP + 3D Speakerphone), CONTACTS, BANK/ATM, MAP/WAYPOINTS,
 * CAM, HACK (CCTV/ATM/GPS Trace), DARKNET (Useless Black Market), INTEL, BURN, SETTINGS.
 */
public class AgentPhoneScreen extends Screen {
    public enum App { LOCK, HOME, MSG, CALL, CONTACTS, BANK, MAP, HACK, DARKNET, INTEL, BURN, SETTINGS }

    private static final int PHONE_W = 216;
    private static final int PHONE_H = 316;

    private App activeApp;
    private App pendingAppAfterUnlock = App.HOME;
    private final boolean atAtm;

    private int px, py;
    private String pinBuffer = "";
    private String pinFeedback = "";

    private EditBox smsInput;
    private EditBox burnerAliasInput;
    private EditBox waypointNameInput;
    private EditBox customContactInput;
    private EditBox newPinInput;

    private int selectedIntelIdx = 0;
    private String selectedBankTarget = "";
    private String selectedTraceTarget = "";
    private int selectedWaypointIdx = 0;

    public AgentPhoneScreen(String initialTab, boolean atAtm) {
        super(Component.literal("AgentPhone"));
        this.atAtm = atAtm;

        App target = parseApp(initialTab);
        if (!"IDLE".equals(PhoneClientState.callState) && !atAtm) {
            target = App.CALL;
        }
        // ATM interaction or incoming call bypasses PIN friction; otherwise enforce Lock Screen!
        if (atAtm || "RINGING_IN".equals(PhoneClientState.callState) || !PhoneClientState.lockEnabled || PhoneClientState.unlocked) {
            this.activeApp = target;
        } else {
            this.pendingAppAfterUnlock = target;
            this.activeApp = App.LOCK;
        }
    }

    private static App parseApp(String name) {
        if (name == null) return App.HOME;
        return switch (name.toUpperCase()) {
            case "MSG" -> App.MSG;
            case "CALL" -> App.CALL;
            case "CONTACTS" -> App.CONTACTS;
            case "BANK" -> App.BANK;
            case "MAP" -> App.MAP;
            case "HACK" -> App.HACK;
            case "DARKNET" -> App.DARKNET;
            case "INTEL" -> App.INTEL;
            case "BURN" -> App.BURN;
            case "SETTINGS" -> App.SETTINGS;
            default -> App.HOME;
        };
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<String> getOnlineOthers() {
        List<String> list = new ArrayList<>();
        String self = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.getGameProfile().name() : "";
        for (String c : PhoneClientState.contacts) {
            if (!c.equals(self)) list.add(c);
        }
        return list;
    }

    private List<String> getAllContactKeys() {
        Set<String> merged = new LinkedHashSet<>(getOnlineOthers());
        merged.addAll(PhoneClientState.savedCustomContacts);
        merged.addAll(PhoneClientState.conversations.keySet());
        return new ArrayList<>(merged);
    }

    @Override
    protected void init() {
        super.init();
        this.px = (this.width - PHONE_W) / 2;
        this.py = (this.height - PHONE_H) / 2;

        if (activeApp == App.MSG) PhoneClientState.unreadCount = 0;

        List<String> keys = getAllContactKeys();
        if (PhoneClientState.selectedContact.isEmpty() && !keys.isEmpty()) {
            PhoneClientState.selectedContact = keys.get(0);
        }
        List<String> online = getOnlineOthers();
        if (selectedBankTarget.isEmpty() && !online.isEmpty()) selectedBankTarget = online.get(0);
        if (selectedTraceTarget.isEmpty() && !online.isEmpty()) selectedTraceTarget = online.get(0);

        // Bottom persistent bar (except on LOCK screen)
        if (activeApp != App.LOCK) {
            int navY = py + PHONE_H - 26;
            if (activeApp == App.HOME) {
                addRenderableWidget(Button.builder(Component.literal("BURN"), b -> switchApp(App.BURN))
                        .bounds(px + 8, navY, 62, 18).build());
                addRenderableWidget(Button.builder(Component.literal("PIN/LOCK"), b -> switchApp(App.SETTINGS))
                        .bounds(px + 75, navY, 66, 18).build());
                addRenderableWidget(Button.builder(Component.literal("LOCK"), b -> {
                    PhoneClientState.unlocked = false;
                    pinBuffer = "";
                    pinFeedback = "DEVICE LOCKED";
                    switchApp(App.LOCK);
                }).bounds(px + 146, navY, 62, 18).build());
            } else {
                addRenderableWidget(Button.builder(Component.literal("< HOME"), b -> switchApp(App.HOME))
                        .bounds(px + 8, navY, 66, 18).build());
                addRenderableWidget(Button.builder(Component.literal("CALL"), b -> switchApp(App.CALL))
                        .bounds(px + 78, navY, 60, 18).build());
                addRenderableWidget(Button.builder(Component.literal("LOCK"), b -> {
                    PhoneClientState.unlocked = false;
                    pinBuffer = "";
                    pinFeedback = "";
                    switchApp(App.LOCK);
                }).bounds(px + 142, navY, 66, 18).build());
            }
        }

        switch (activeApp) {
            case LOCK -> initLockScreen();
            case HOME -> initHomeGrid();
            case MSG -> initMsgApp();
            case CALL -> initCallApp();
            case CONTACTS -> initContactsApp();
            case BANK -> initBankApp();
            case MAP -> initMapApp();
            case HACK -> initHackApp();
            case DARKNET -> initDarknetApp();
            case INTEL -> initIntelApp();
            case BURN -> initBurnApp();
            case SETTINGS -> initSettingsApp();
        }
    }

    private void switchApp(App app) {
        this.activeApp = app;
        this.rebuildWidgets();
    }

    // =========================================================================
    // 1. LOCK SCREEN (PIN + LIVE CLOCK + MC DAY/TIME)
    // =========================================================================
    private void initLockScreen() {
        int startX = px + 26;
        int startY = py + 136;
        int bw = 48, bh = 26, gap = 10;
        String[] digits = {"1","2","3","4","5","6","7","8","9","CLR","0","OK"};
        for (int i = 0; i < digits.length; i++) {
            final String d = digits[i];
            int col = i % 3;
            int row = i / 3;
            addRenderableWidget(Button.builder(Component.literal(d), b -> handlePinPress(d))
                    .bounds(startX + col * (bw + gap), startY + row * (bh + 8), bw, bh).build());
        }
    }

    private void handlePinPress(String key) {
        if ("CLR".equals(key)) {
            pinBuffer = "";
            pinFeedback = "";
            playClick(1.0f);
        } else if ("OK".equals(key)) {
            checkPin();
        } else if (pinBuffer.length() < 6) {
            pinBuffer += key;
            pinFeedback = "";
            playClick(1.45f);
            if (pinBuffer.length() == PhoneClientState.savedPin.length()) {
                checkPin();
            }
        }
    }

    private void checkPin() {
        if (pinBuffer.equals(PhoneClientState.savedPin)) {
            PhoneClientState.unlocked = true;
            pinBuffer = "";
            pinFeedback = "";
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.55f, 1.5f);
            }
            switchApp(pendingAppAfterUnlock);
        } else {
            pinBuffer = "";
            pinFeedback = "ACCESS DENIED — INVALID PIN";
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f, 0.55f);
            }
        }
    }

    // =========================================================================
    // 2. HOME 3x3 APP GRID
    // =========================================================================
    private void initHomeGrid() {
        int gx = px + 12;
        int gy = py + 94;
        int cw = 60, ch = 50, gapX = 6, gapY = 10;

        String msgLbl = PhoneClientState.unreadCount > 0 ? "MSG (" + PhoneClientState.unreadCount + ")" : "MSG";
        addAppTile(gx + (cw + gapX) * 0, gy + (ch + gapY) * 0, cw, ch, msgLbl, () -> switchApp(App.MSG));
        addAppTile(gx + (cw + gapX) * 1, gy + (ch + gapY) * 0, cw, ch, "CALL", () -> switchApp(App.CALL));
        addAppTile(gx + (cw + gapX) * 2, gy + (ch + gapY) * 0, cw, ch, "CONTACTS", () -> switchApp(App.CONTACTS));

        addAppTile(gx + (cw + gapX) * 0, gy + (ch + gapY) * 1, cw, ch, "BANK", () -> switchApp(App.BANK));
        addAppTile(gx + (cw + gapX) * 1, gy + (ch + gapY) * 1, cw, ch, "MAP", () -> switchApp(App.MAP));
        addAppTile(gx + (cw + gapX) * 2, gy + (ch + gapY) * 1, cw, ch, "CAM", () -> {
            PhoneClientState.cameraMode = true;
            playClick(1.8f);
            this.onClose();
        });

        addAppTile(gx + (cw + gapX) * 0, gy + (ch + gapY) * 2, cw, ch, "HACK", () -> switchApp(App.HACK));
        addAppTile(gx + (cw + gapX) * 1, gy + (ch + gapY) * 2, cw, ch, "DARKNET", () -> switchApp(App.DARKNET));
        addAppTile(gx + (cw + gapX) * 2, gy + (ch + gapY) * 2, cw, ch, "INTEL", () -> switchApp(App.INTEL));
    }

    private void addAppTile(int x, int y, int w, int h, String label, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            playClick(1.35f);
            action.run();
        }).bounds(x, y + 26, w, h - 26).build());
    }

    // =========================================================================
    // 3. MSG APP
    // =========================================================================
    private void initMsgApp() {
        String label = PhoneClientState.selectedContact.isEmpty()
                ? "NO CONTACTS ONLINE"
                : "TO: " + PhoneClientState.selectedContact + " [NEXT]";
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            List<String> all = getAllContactKeys();
            if (!all.isEmpty()) {
                int idx = all.indexOf(PhoneClientState.selectedContact);
                PhoneClientState.selectedContact = all.get((idx + 1) % all.size());
                rebuildWidgets();
            }
        }).bounds(px + 10, py + 36, PHONE_W - 20, 18).build());

        int inputY = py + PHONE_H - 54;
        smsInput = new EditBox(this.font, px + 10, inputY, PHONE_W - 62, 18, Component.literal("Message"));
        smsInput.setMaxLength(200);
        smsInput.setHint(Component.literal("Encrypted SMS..."));
        addRenderableWidget(smsInput);
        setInitialFocus(smsInput);

        addRenderableWidget(Button.builder(Component.literal("SEND"), b -> sendCurrentSms())
                .bounds(px + PHONE_W - 48, inputY, 38, 18).build());
    }

    private void sendCurrentSms() {
        if (smsInput == null) return;
        String text = smsInput.getValue().trim();
        if (text.isEmpty() || PhoneClientState.selectedContact.isEmpty()) return;
        ClientPlayNetworking.send(new PhonePayloads.SendSmsC2S(
                PhoneClientState.selectedContact, text, PhoneClientState.activeOutgoingAlias()
        ));
        smsInput.setValue("");
        playClick(1.5f);
    }

    // =========================================================================
    // 4. CALL APP (SVC DSP + 3D SPEAKERPHONE + MUTE)
    // =========================================================================
    private void initCallApp() {
        if ("RINGING_IN".equals(PhoneClientState.callState)) {
            addRenderableWidget(Button.builder(Component.literal("ACCEPT"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("ACCEPT", "", ""));
                rebuildWidgets();
            }).bounds(px + 14, py + PHONE_H - 70, 86, 24).build());
            addRenderableWidget(Button.builder(Component.literal("DECLINE"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("DECLINE", "", ""));
                rebuildWidgets();
            }).bounds(px + PHONE_W - 100, py + PHONE_H - 70, 86, 24).build());
            return;
        }
        if ("RINGING_OUT".equals(PhoneClientState.callState) || "ACTIVE".equals(PhoneClientState.callState)) {
            if ("ACTIVE".equals(PhoneClientState.callState)) {
                addRenderableWidget(Button.builder(Component.literal(PhoneClientState.callMuted ? "UNMUTE" : "MUTE"), b -> {
                    PhoneClientState.callMuted = !PhoneClientState.callMuted;
                    ClientPlayNetworking.send(new PhonePayloads.CallOptionC2S("MUTE", PhoneClientState.callMuted));
                    playClick(1.2f);
                    rebuildWidgets();
                }).bounds(px + 12, py + PHONE_H - 118, 60, 20).build());

                addRenderableWidget(Button.builder(Component.literal(PhoneClientState.callSpeaker ? "SPK:ON" : "SPK:OFF"), b -> {
                    PhoneClientState.callSpeaker = !PhoneClientState.callSpeaker;
                    ClientPlayNetworking.send(new PhonePayloads.CallOptionC2S("SPEAKER", PhoneClientState.callSpeaker));
                    playClick(1.3f);
                    rebuildWidgets();
                }).bounds(px + 78, py + PHONE_H - 118, 60, 20).build());

                addRenderableWidget(Button.builder(Component.literal(PhoneClientState.phoneFilter ? "PHONE" : "HD"), b -> {
                    PhoneClientState.phoneFilter = !PhoneClientState.phoneFilter;
                    ClientPlayNetworking.send(new PhonePayloads.CallOptionC2S("FILTER", PhoneClientState.phoneFilter));
                    playClick(1.4f);
                    rebuildWidgets();
                }).bounds(px + 144, py + PHONE_H - 118, 60, 20).build());
            }

            addRenderableWidget(Button.builder(Component.literal("END CALL"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("HANGUP", "", ""));
                rebuildWidgets();
            }).bounds(px + 34, py + PHONE_H - 68, PHONE_W - 68, 24).build());
            return;
        }

        int rowY = py + 56;
        int shown = 0;
        for (String name : getOnlineOthers()) {
            if (shown >= 6) break;
            final String target = name;
            addRenderableWidget(Button.builder(Component.literal("CALL  " + target), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("DIAL", target, PhoneClientState.activeOutgoingAlias()));
                playClick(1.5f);
            }).bounds(px + 12, rowY, PHONE_W - 24, 20).build());
            rowY += 24;
            shown++;
        }
    }

    // =========================================================================
    // 5. CONTACTS APP
    // =========================================================================
    private void initContactsApp() {
        customContactInput = new EditBox(this.font, px + 10, py + 48, PHONE_W - 64, 18, Component.literal("Add Agent"));
        customContactInput.setMaxLength(20);
        customContactInput.setHint(Component.literal("Add contact name..."));
        addRenderableWidget(customContactInput);

        addRenderableWidget(Button.builder(Component.literal("ADD"), b -> {
            String n = customContactInput.getValue().trim();
            if (!n.isEmpty() && !PhoneClientState.savedCustomContacts.contains(n)) {
                PhoneClientState.savedCustomContacts.add(n);
                customContactInput.setValue("");
                playClick(1.6f);
                rebuildWidgets();
            }
        }).bounds(px + PHONE_W - 50, py + 48, 40, 18).build());

        int rowY = py + 76;
        int shown = 0;
        for (String c : getAllContactKeys()) {
            if (shown >= 6) break;
            final String target = c;
            addRenderableWidget(Button.builder(Component.literal("SMS"), b -> {
                PhoneClientState.selectedContact = target;
                switchApp(App.MSG);
            }).bounds(px + PHONE_W - 88, rowY, 36, 18).build());
            addRenderableWidget(Button.builder(Component.literal("CALL"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("DIAL", target, PhoneClientState.activeOutgoingAlias()));
                switchApp(App.CALL);
            }).bounds(px + PHONE_W - 48, rowY, 38, 18).build());
            rowY += 24;
            shown++;
        }
    }

    // =========================================================================
    // 6. BANK / ATM APP
    // =========================================================================
    private void initBankApp() {
        addRenderableWidget(Button.builder(Component.literal("DEPOSIT ALL CASH"), b -> {
            ClientPlayNetworking.send(new PhonePayloads.BankActionC2S("DEPOSIT", "", 0));
            playClick(1.4f);
        }).bounds(px + 12, py + 104, PHONE_W - 24, 20).build());

        addRenderableWidget(Button.builder(Component.literal("WITHDRAW $100"), b -> {
            ClientPlayNetworking.send(new PhonePayloads.BankActionC2S("WITHDRAW", "", 100));
            playClick(1.5f);
        }).bounds(px + 12, py + 130, 94, 20).build());

        addRenderableWidget(Button.builder(Component.literal("WITHDRAW $500"), b -> {
            ClientPlayNetworking.send(new PhonePayloads.BankActionC2S("WITHDRAW", "", 500));
            playClick(1.5f);
        }).bounds(px + 110, py + 130, 94, 20).build());

        String wireTarget = selectedBankTarget.isEmpty() ? "NO ONLINE AGENT" : "WIRE TO: " + selectedBankTarget + " [NEXT]";
        addRenderableWidget(Button.builder(Component.literal(wireTarget), b -> {
            List<String> online = getOnlineOthers();
            if (!online.isEmpty()) {
                int idx = online.indexOf(selectedBankTarget);
                selectedBankTarget = online.get((idx + 1) % online.size());
                rebuildWidgets();
            }
        }).bounds(px + 12, py + 174, PHONE_W - 24, 18).build());

        addRenderableWidget(Button.builder(Component.literal("SEND $100"), b -> {
            if (!selectedBankTarget.isEmpty()) {
                ClientPlayNetworking.send(new PhonePayloads.BankActionC2S("TRANSFER", selectedBankTarget, 100));
            }
        }).bounds(px + 12, py + 198, 94, 20).build());

        addRenderableWidget(Button.builder(Component.literal("SEND $500"), b -> {
            if (!selectedBankTarget.isEmpty()) {
                ClientPlayNetworking.send(new PhonePayloads.BankActionC2S("TRANSFER", selectedBankTarget, 500));
            }
        }).bounds(px + 110, py + 198, 94, 20).build());
    }

    // =========================================================================
    // 7. MAP / GPS WAYPOINTS APP
    // =========================================================================
    private void initMapApp() {
        waypointNameInput = new EditBox(this.font, px + 10, py + 76, PHONE_W - 72, 18, Component.literal("Waypoint"));
        waypointNameInput.setMaxLength(18);
        waypointNameInput.setHint(Component.literal("Pin name (e.g. VAULT)"));
        addRenderableWidget(waypointNameInput);

        addRenderableWidget(Button.builder(Component.literal("SAVE"), b -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                String n = waypointNameInput.getValue().trim();
                if (n.isEmpty()) n = "PIN-" + (PhoneClientState.waypoints.size() + 1);
                PhoneClientState.addWaypoint(
                        n,
                        mc.player.blockPosition().getX(),
                        mc.player.blockPosition().getY(),
                        mc.player.blockPosition().getZ(),
                        "SELF",
                        true
                );
                waypointNameInput.setValue("");
                playClick(1.6f);
                rebuildWidgets();
            }
        }).bounds(px + PHONE_W - 58, py + 76, 48, 18).build());

        int count = PhoneClientState.waypoints.size();
        if (selectedWaypointIdx >= count) selectedWaypointIdx = 0;

        if (count > 0) {
            PhoneClientState.WaypointEntry wp = PhoneClientState.waypoints.get(selectedWaypointIdx);
            addRenderableWidget(Button.builder(Component.literal("< PREV"), b -> {
                selectedWaypointIdx = (selectedWaypointIdx - 1 + count) % count;
                rebuildWidgets();
            }).bounds(px + 12, py + 168, 92, 18).build());

            addRenderableWidget(Button.builder(Component.literal("NEXT >"), b -> {
                selectedWaypointIdx = (selectedWaypointIdx + 1) % count;
                rebuildWidgets();
            }).bounds(px + 112, py + 168, 92, 18).build());

            boolean isTracked = PhoneClientState.activeWaypoint != null && PhoneClientState.activeWaypoint.name().equals(wp.name());
            addRenderableWidget(Button.builder(Component.literal(isTracked ? "UNTRACK HUD" : "TRACK ON HUD"), b -> {
                PhoneClientState.activeWaypoint = isTracked ? null : wp;
                playClick(1.4f);
                rebuildWidgets();
            }).bounds(px + 12, py + 194, PHONE_W - 24, 20).build());

            String shareLbl = selectedBankTarget.isEmpty() ? "SHARE (NO ONE ONLINE)" : "SHARE PIN -> " + selectedBankTarget;
            addRenderableWidget(Button.builder(Component.literal(shareLbl), b -> {
                if (!selectedBankTarget.isEmpty()) {
                    ClientPlayNetworking.send(new PhonePayloads.ShareWaypointC2S(
                            selectedBankTarget, wp.name(), wp.x(), wp.y(), wp.z()
                    ));
                    PhoneClientState.showToast("GPS SHARED", "Sent " + wp.name() + " to " + selectedBankTarget, 0xFF38BDF8, 100);
                    playClick(1.6f);
                }
            }).bounds(px + 12, py + 220, PHONE_W - 24, 20).build());

            addRenderableWidget(Button.builder(Component.literal("DELETE PIN"), b -> {
                if (PhoneClientState.activeWaypoint != null && PhoneClientState.activeWaypoint.name().equals(wp.name())) {
                    PhoneClientState.activeWaypoint = null;
                }
                PhoneClientState.waypoints.remove(selectedWaypointIdx);
                rebuildWidgets();
            }).bounds(px + 12, py + 246, PHONE_W - 24, 18).build());
        }
    }

    // =========================================================================
    // 8. WATCH DOGS HACKING SUITE (ATM JACKPOT, CCTV HIJACK, GPS TRACE)
    // =========================================================================
    private void initHackApp() {
        // Exploit 1: Hack Nearby ATM
        addRenderableWidget(Button.builder(Component.literal("[EXPLOIT] JACKPOT NEARBY ATM ($500)"), b -> {
            ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HACK_ATM", ""));
            playClick(1.7f);
        }).bounds(px + 10, py + 54, PHONE_W - 20, 20).build());

        // Exploit 2: Trace Online Player Signal
        String traceLbl = selectedTraceTarget.isEmpty() ? "TRACE: NO TARGETS" : "TARGET: " + selectedTraceTarget + " [NEXT]";
        addRenderableWidget(Button.builder(Component.literal(traceLbl), b -> {
            List<String> online = getOnlineOthers();
            if (!online.isEmpty()) {
                int idx = online.indexOf(selectedTraceTarget);
                selectedTraceTarget = online.get((idx + 1) % online.size());
                rebuildWidgets();
            }
        }).bounds(px + 10, py + 82, 134, 18).build());

        addRenderableWidget(Button.builder(Component.literal("TRACE"), b -> {
            if (!selectedTraceTarget.isEmpty()) {
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("TRACE_PLAYER", selectedTraceTarget));
                playClick(1.7f);
            }
        }).bounds(px + 148, py + 82, 58, 18).build());

        // Exploit 3: Hijack Placed Security Cameras (Live CCTV!)
        int cy = py + 124;
        int shown = 0;
        for (PhoneClientState.CameraEntry cam : PhoneClientState.cameras) {
            if (shown >= 5) break;
            final String camId = cam.id();
            addRenderableWidget(Button.builder(Component.literal("HIJACK " + camId + " (" + cam.x() + "," + cam.z() + ")"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.HackActionC2S("HACK_CAM", camId));
            }).bounds(px + 10, cy, PHONE_W - 20, 20).build());
            cy += 23;
            shown++;
        }
    }

    // =========================================================================
    // 9. USELESS DARK-WEB BLACK MARKET (COMEDIC GAG ITEMS)
    // =========================================================================
    private void initDarknetApp() {
        String[][] catalog = {
                {"tactical_brick", "Tactical Brick", "$250"},
                {"rubber_duck", "47's Rubber Duck", "$470"},
                {"ping_pong", "Ping-Pong Paddle", "$500"},
                {"luxury_dirt", "Expensive Dirt", "$999"},
                {"broken_cloak", "Broken Invis Cloak", "$1500"},
                {"fake_resurrection", "Fake Revive Potion", "$2500"}
        };
        int ry = py + 68;
        for (String[] item : catalog) {
            final String id = item[0];
            addRenderableWidget(Button.builder(Component.literal(item[1] + "  [" + item[2] + "]"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.BlackMarketBuyC2S(id));
                playClick(0.85f);
            }).bounds(px + 10, ry, PHONE_W - 20, 22).build());
            ry += 27;
        }
    }

    // =========================================================================
    // 10. INTEL, BURN, AND PIN/LOCK SETTINGS
    // =========================================================================
    private void initIntelApp() {
        int count = PhoneClientState.intelList.size();
        if (selectedIntelIdx >= count) selectedIntelIdx = 0;
        if (count > 1) {
            addRenderableWidget(Button.builder(Component.literal("< PREV"), b -> {
                selectedIntelIdx = (selectedIntelIdx - 1 + count) % count;
                rebuildWidgets();
            }).bounds(px + 12, py + PHONE_H - 54, 90, 18).build());

            addRenderableWidget(Button.builder(Component.literal("NEXT >"), b -> {
                selectedIntelIdx = (selectedIntelIdx + 1) % count;
                rebuildWidgets();
            }).bounds(px + PHONE_W - 102, py + PHONE_H - 54, 90, 18).build());
        }
    }

    private void initBurnApp() {
        String toggleTxt = PhoneClientState.burnerMode ? "BURNER SPOOF: ON" : "BURNER SPOOF: OFF";
        addRenderableWidget(Button.builder(Component.literal(toggleTxt), b -> {
            PhoneClientState.burnerMode = !PhoneClientState.burnerMode;
            playClick(1.3f);
            rebuildWidgets();
        }).bounds(px + 12, py + 62, PHONE_W - 24, 20).build());

        burnerAliasInput = new EditBox(this.font, px + 12, py + 104, PHONE_W - 24, 18, Component.literal("Codename"));
        burnerAliasInput.setMaxLength(22);
        burnerAliasInput.setValue(PhoneClientState.burnerAlias);
        burnerAliasInput.setResponder(v -> PhoneClientState.burnerAlias = v);
        addRenderableWidget(burnerAliasInput);

        addRenderableWidget(Button.builder(Component.literal("RANDOMIZE HANDLE"), b -> {
            PhoneClientState.burnerAlias = PhoneClientState.generateRandomAlias();
            burnerAliasInput.setValue(PhoneClientState.burnerAlias);
            playClick(1.4f);
        }).bounds(px + 12, py + 128, PHONE_W - 24, 20).build());

        addRenderableWidget(Button.builder(Component.literal("WIPE LOGS & BURN DEVICE"), b -> {
            ClientPlayNetworking.send(new PhonePayloads.BurnerWipeC2S(true));
            this.onClose();
        }).bounds(px + 12, py + 196, PHONE_W - 24, 24).build());
    }

    private void initSettingsApp() {
        String lockLbl = PhoneClientState.lockEnabled ? "PIN LOCK SCREEN: ON" : "PIN LOCK SCREEN: OFF";
        addRenderableWidget(Button.builder(Component.literal(lockLbl), b -> {
            PhoneClientState.lockEnabled = !PhoneClientState.lockEnabled;
            playClick(1.3f);
            rebuildWidgets();
        }).bounds(px + 12, py + 64, PHONE_W - 24, 20).build());

        newPinInput = new EditBox(this.font, px + 12, py + 114, PHONE_W - 24, 18, Component.literal("New PIN"));
        newPinInput.setMaxLength(6);
        newPinInput.setValue(PhoneClientState.savedPin);
        addRenderableWidget(newPinInput);

        addRenderableWidget(Button.builder(Component.literal("SAVE NEW PIN"), b -> {
            String candidate = newPinInput.getValue().replaceAll("[^0-9]", "");
            if (candidate.length() >= 4 && candidate.length() <= 6) {
                PhoneClientState.savedPin = candidate;
                PhoneClientState.showToast("PIN UPDATED", "New PIN saved (" + candidate.length() + " digits).", 0xFF10B981, 90);
                playClick(1.7f);
            } else {
                PhoneClientState.showToast("INVALID PIN", "Enter 4 to 6 digits (0-9).", 0xFFEF4444, 90);
            }
        }).bounds(px + 12, py + 140, PHONE_W - 24, 20).build());

        addRenderableWidget(Button.builder(Component.literal("LOCK PHONE NOW"), b -> {
            PhoneClientState.unlocked = false;
            pinBuffer = "";
            pinFeedback = "LOCKED";
            switchApp(App.LOCK);
        }).bounds(px + 12, py + 190, PHONE_W - 24, 22).build());
    }

    public void refreshIfOpen() {
        this.rebuildWidgets();
    }

    private void playClick(float pitch) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45f, pitch);
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (activeApp == App.MSG && smsInput != null && smsInput.isFocused() && (event.key() == 257 || event.key() == 335)) {
            sendCurrentSms();
            return true;
        }
        if (activeApp == App.LOCK) {
            int k = event.key();
            if (k >= 48 && k <= 57) { // top-row 0..9
                handlePinPress(String.valueOf((char) k));
                return true;
            }
            if (k == 259 && !pinBuffer.isEmpty()) { // Backspace
                pinBuffer = pinBuffer.substring(0, pinBuffer.length() - 1);
                return true;
            }
            if (k == 257 || k == 335) { // Enter
                checkPin();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    // =========================================================================
    // RENDERING
    // =========================================================================
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Sleek brushed-titanium bezel + deep matte-black chassis
        g.fill(px - 4, py - 4, px + PHONE_W + 4, py + PHONE_H + 4, 0xFF475569);
        g.fill(px - 3, py - 3, px + PHONE_W + 3, py + PHONE_H + 3, 0xFF090C11);
        g.fill(px, py, px + PHONE_W, py + PHONE_H, 0xF70D1118);

        int accent = switch (activeApp) {
            case BANK -> 0xFF10B981;
            case HACK -> 0xFF22C55E;
            case DARKNET -> 0xFFA855F7;
            case MAP -> 0xFF38BDF8;
            case BURN -> 0xFFF97316;
            default -> PhoneClientState.burnerMode ? 0xFFF97316 : 0xFFDC2626;
        };

        // Top status bar
        g.fill(px, py, px + PHONE_W, py + 3, accent);
        g.fill(px, py + 3, px + PHONE_W, py + 27, 0xFF141A24);
        g.fill(px, py + 27, px + PHONE_W, py + 28, 0xFF1E293B);

        String brand = activeApp == App.LOCK ? "ICA LOCK" : (PhoneClientState.burnerMode ? "BURNER OS" : "AGENCY OS");
        g.drawString(this.font, brand, px + 10, py + 11, accent, false);
        String rightMeta = PhoneClientState.nowTime() + "  5G";
        g.drawString(this.font, rightMeta, px + PHONE_W - this.font.width(rightMeta) - 10, py + 11, 0xFF94A3B8, false);

        if (activeApp != App.LOCK) {
            g.fill(px, py + PHONE_H - 30, px + PHONE_W, py + PHONE_H - 29, 0xFF1E293B);
        }

        switch (activeApp) {
            case LOCK -> renderLockBody(g);
            case HOME -> renderHomeBody(g);
            case MSG -> renderMsgBody(g);
            case CALL -> renderCallBody(g);
            case CONTACTS -> renderContactsBody(g);
            case BANK -> renderBankBody(g);
            case MAP -> renderMapBody(g);
            case HACK -> renderHackBody(g);
            case DARKNET -> renderDarknetBody(g);
            case INTEL -> renderIntelBody(g);
            case BURN -> renderBurnBody(g);
            case SETTINGS -> renderSettingsBody(g);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderLockBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, PhoneClientState.nowClock(), cx, py + 44, 0xFFFFFFFF);
        g.drawCenteredString(this.font, PhoneClientState.nowDate(), cx, py + 58, 0xFF94A3B8);
        g.drawCenteredString(this.font, PhoneClientState.formatMinecraftTime(), cx, py + 72, 0xFF38BDF8);

        // PIN entry dots box
        g.fill(px + 26, py + 92, px + PHONE_W - 26, py + 116, 0xFF141A24);
        g.fill(px + 26, py + 115, px + PHONE_W - 26, py + 116, 0xFFDC2626);
        String masked = pinBuffer.isEmpty() ? "ENTER PIN" : "* ".repeat(pinBuffer.length()).trim();
        g.drawCenteredString(this.font, masked, cx, py + 100, pinBuffer.isEmpty() ? 0xFF475569 : 0xFFF8FAFC);

        if (!pinFeedback.isEmpty()) {
            g.drawCenteredString(this.font, pinFeedback, cx, py + 122, 0xFFEF4444);
        }
        g.drawCenteredString(this.font, "Default PIN: 0047 (Keyboard 0-9 works!)", cx, py + PHONE_H - 22, 0xFF475569);
    }

    private void renderHomeBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        // Clock + MC time + Bank Balance widget card
        g.fill(px + 10, py + 34, px + PHONE_W - 10, py + 84, 0xFF141A24);
        g.fill(px + 10, py + 34, px + 13, py + 84, 0xFFDC2626);
        g.drawString(this.font, PhoneClientState.nowClock() + "  ·  " + PhoneClientState.formatMinecraftTime(), px + 18, py + 41, 0xFFF8FAFC, false);
        g.drawString(this.font, "BANK: $" + PhoneClientState.bankBalance + "   ·   CAMS: " + PhoneClientState.cameras.size(), px + 18, py + 55, 0xFF10B981, false);
        String svc = PhoneClientState.svcReady ? "VOICE: SIMPLE VOICE CHAT READY" : "VOICE: VISUAL MODE";
        g.drawString(this.font, svc, px + 18, py + 69, PhoneClientState.svcReady ? 0xFF38BDF8 : 0xFF64748B, false);

        // Colored accent headers above each of the 9 app buttons
        int gx = px + 12, gy = py + 94, cw = 60, ch = 50, gapX = 6, gapY = 10;
        int[][] tileMeta = {
                {0, 0, 0xFFDC2626}, {1, 0, 0xFF10B981}, {2, 0, 0xFF38BDF8},
                {0, 1, 0xFF059669}, {1, 1, 0xFF0EA5E9}, {2, 1, 0xFFF59E0B},
                {0, 2, 0xFF22C55E}, {1, 2, 0xFFA855F7}, {2, 2, 0xFFEF4444}
        };
        String[] glyph = {"SMS", "TEL", "ID", "$", "GPS", "4K", "</>", "???", "ICA"};
        for (int i = 0; i < tileMeta.length; i++) {
            int tx = gx + (cw + gapX) * tileMeta[i][0];
            int ty = gy + (ch + gapY) * tileMeta[i][1];
            int col = tileMeta[i][2];
            g.fill(tx, ty, tx + cw, ty + 25, 0xFF141A24);
            g.fill(tx, ty, tx + cw, ty + 3, col);
            g.drawCenteredString(this.font, glyph[i], tx + cw / 2, ty + 10, col);
        }
    }

    private void renderMsgBody(GuiGraphics g) {
        int boxTop = py + 58;
        int boxBot = py + PHONE_H - 60;
        g.fill(px + 8, boxTop, px + PHONE_W - 8, boxBot, 0xFF090C11);

        List<PhoneClientState.SmsEntry> msgs = PhoneClientState.conversations.get(PhoneClientState.selectedContact);
        if (msgs == null || msgs.isEmpty()) {
            g.drawCenteredString(this.font, "No encrypted messages yet.", px + PHONE_W / 2, boxTop + 65, 0xFF475569);
            return;
        }
        int curY = boxBot - 6;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            PhoneClientState.SmsEntry m = msgs.get(i);
            List<String> lines = wrapText(m.text(), PHONE_W - 40);
            int bubbleH = lines.size() * 10 + 16;
            curY -= bubbleH;
            if (curY < boxTop + 2) break;

            int bx = m.outgoing() ? px + 26 : px + 12;
            int bw = PHONE_W - 38;
            int bg = m.outgoing() ? 0xFF1E293B : 0xFF281216;
            int stripe = m.outgoing() ? 0xFF38BDF8 : 0xFFDC2626;
            g.fill(bx, curY, bx + bw, curY + bubbleH - 2, bg);
            g.fill(bx, curY, bx + 2, curY + bubbleH - 2, stripe);
            g.drawString(this.font, trimText((m.outgoing() ? "YOU" : m.sender()) + " · " + m.time(), bw - 8), bx + 6, curY + 3, stripe, false);
            int ly = curY + 13;
            for (String line : lines) {
                g.drawString(this.font, line, bx + 6, ly, 0xFFF1F5F9, false);
                ly += 10;
            }
            curY -= 4;
        }
    }

    private void renderCallBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        if ("IDLE".equals(PhoneClientState.callState)) {
            g.drawCenteredString(this.font, "ENCRYPTED VOICE DIALER", cx, py + 38, 0xFFE2E8F0);
            String svcBanner = PhoneClientState.svcReady
                    ? (PhoneClientState.loopbackActive ? "SVC: ACTIVE (MIC LOOPBACK ON)" : "Simple Voice Chat: READY")
                    : "Simple Voice Chat: NOT DETECTED";
            g.drawCenteredString(this.font, svcBanner, cx, py + PHONE_H - 52,
                    PhoneClientState.svcReady ? 0xFF10B981 : 0xFF64748B);
            if (getOnlineOthers().isEmpty()) {
                g.drawCenteredString(this.font, "No other agents online.", cx, py + 115, 0xFF64748B);
                g.drawCenteredString(this.font, "Test mic filter: /phone loopback", cx, py + 132, 0xFF475569);
            }
            return;
        }

        int statusColor = "ACTIVE".equals(PhoneClientState.callState) ? 0xFF10B981 : 0xFFEF4444;
        String statusLbl = switch (PhoneClientState.callState) {
            case "RINGING_IN" -> "INCOMING ENCRYPTED CALL";
            case "RINGING_OUT" -> "ESTABLISHING SECURE LINE...";
            default -> "CONNECTED  ·  " + PhoneClientState.formatCallDuration();
        };
        g.drawCenteredString(this.font, statusLbl, cx, py + 52, statusColor);
        g.drawCenteredString(this.font, PhoneClientState.callDisplay, cx, py + 74, 0xFFFFFFFF);

        long t = System.currentTimeMillis() / 90L;
        int bars = 13;
        int startX = cx - (bars * 9) / 2;
        int baseY = py + 126;
        for (int i = 0; i < bars; i++) {
            double wave = Math.abs(Math.sin((t + i * 1.4) * 0.45));
            int bh = "ACTIVE".equals(PhoneClientState.callState)
                    ? (PhoneClientState.callMuted ? 4 : (6 + (int) (wave * 24)))
                    : (4 + (int) (wave * 10));
            g.fill(startX + i * 9, baseY - bh / 2, startX + i * 9 + 5, baseY + bh / 2,
                    PhoneClientState.callMuted ? 0xFFF59E0B : statusColor);
        }

        String vc;
        if (PhoneClientState.voiceLinked) {
            vc = (PhoneClientState.callSpeaker ? "SVC: 3D SPEAKERPHONE" : "SVC: PRIVATE EARPIECE")
                    + (PhoneClientState.phoneFilter ? " [300-3400Hz]" : " [HD]");
        } else {
            vc = PhoneClientState.svcReady ? "Scripted Call (SVC Ready for Players)" : "Audio: Visual / Discord Sync";
        }
        g.drawCenteredString(this.font, vc, cx, py + 158, 0xFF94A3B8);
    }

    private void renderContactsBody(GuiGraphics g) {
        g.drawCenteredString(this.font, "AGENT CONTACTS DIRECTORY", px + PHONE_W / 2, py + 34, 0xFF38BDF8);
        int rowY = py + 76;
        int shown = 0;
        List<String> online = getOnlineOthers();
        for (String c : getAllContactKeys()) {
            if (shown >= 6) break;
            boolean isOn = online.contains(c);
            g.fill(px + 10, rowY, px + PHONE_W - 92, rowY + 18, 0xFF141A24);
            g.drawString(this.font, (isOn ? "● " : "○ ") + trimText(c, 92), px + 14, rowY + 5, isOn ? 0xFF6EE7B7 : 0xFF94A3B8, false);
            rowY += 24;
            shown++;
        }
    }

    private void renderBankBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, atAtm ? "BANK ATM TERMINAL" : "ICA MOBILE BANKING", cx, py + 36, 0xFF10B981);

        g.fill(px + 12, py + 50, px + PHONE_W - 12, py + 94, 0xFF091B16);
        g.fill(px + 12, py + 50, px + PHONE_W - 12, py + 52, 0xFF10B981);
        g.drawCenteredString(this.font, "AVAILABLE BALANCE", cx, py + 58, 0xFF6EE7B7);
        g.drawCenteredString(this.font, "$ " + PhoneClientState.bankBalance, cx, py + 74, 0xFFFFFFFF);

        g.drawCenteredString(this.font, "WIRE TRANSFER TO AGENT", cx, py + 160, 0xFF94A3B8);
        g.drawCenteredString(this.font, trimText(PhoneClientState.bankNotice, PHONE_W - 20), cx, py + 234, 0xFF38BDF8);
        g.drawCenteredString(this.font, "Stand near an ATM to dispense cash!", cx, py + 252, 0xFF64748B);
    }

    private void renderMapBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, "GPS & WAYPOINT TRACKER", cx, py + 34, 0xFF38BDF8);

        Minecraft mc = Minecraft.getInstance();
        String coords = mc.player != null
                ? "X: " + mc.player.blockPosition().getX() + "  Y: " + mc.player.blockPosition().getY() + "  Z: " + mc.player.blockPosition().getZ()
                : "NO SIGNAL";
        g.fill(px + 10, py + 48, px + PHONE_W - 10, py + 68, 0xFF141A24);
        g.drawCenteredString(this.font, coords, cx, py + 54, 0xFFF8FAFC);

        if (PhoneClientState.waypoints.isEmpty()) {
            g.drawCenteredString(this.font, "No saved waypoints yet.", cx, py + 132, 0xFF64748B);
            g.drawCenteredString(this.font, "Name a spot above & click SAVE!", cx, py + 148, 0xFF475569);
            return;
        }

        PhoneClientState.WaypointEntry wp = PhoneClientState.waypoints.get(selectedWaypointIdx);
        g.fill(px + 12, py + 104, px + PHONE_W - 12, py + 160, 0xFF141A24);
        g.fill(px + 12, py + 104, px + 15, py + 160, 0xFF38BDF8);
        g.drawString(this.font, wp.name() + " (" + (selectedWaypointIdx + 1) + "/" + PhoneClientState.waypoints.size() + ")", px + 20, py + 112, 0xFF38BDF8, false);
        g.drawString(this.font, "X:" + wp.x() + "  Y:" + wp.y() + "  Z:" + wp.z(), px + 20, py + 128, 0xFFF8FAFC, false);
        g.drawString(this.font, "SOURCE: " + wp.source(), px + 20, py + 144, 0xFF94A3B8, false);
    }

    private void renderHackBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, "NETRUNNER // EXPLOIT SUITE", cx, py + 36, 0xFF22C55E);
        g.drawCenteredString(this.font, "DETECTED CCTV CAMERAS (" + PhoneClientState.cameras.size() + ")", cx, py + 110, 0xFF86EFAC);
        if (PhoneClientState.cameras.isEmpty()) {
            g.drawCenteredString(this.font, "Place a Security Camera block", cx, py + 142, 0xFF64748B);
            g.drawCenteredString(this.font, "to hijack its live CCTV feed!", cx, py + 156, 0xFF475569);
        }
        g.fill(px + 10, py + 244, px + PHONE_W - 10, py + 278, 0xFF07140D);
        List<String> lines = wrapText(PhoneClientState.lastHackStatus, PHONE_W - 28);
        int ly = py + 250;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(this.font, lines.get(i), px + 14, ly, 0xFF4ADE80, false);
            ly += 11;
        }
    }

    private void renderDarknetBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, "DARKNET // BLACK MARKET", cx, py + 35, 0xFFA855F7);
        g.drawCenteredString(this.font, "BAL: $" + PhoneClientState.bankBalance + " · 100% USELESS ITEMS", cx, py + 50, 0xFFD8B4FE);
        g.drawCenteredString(this.font, "STRICTLY NO REFUNDS", cx, py + 240, 0xFF64748B);
        g.drawCenteredString(this.font, trimText(PhoneClientState.bankNotice, PHONE_W - 20), cx, py + 258, 0xFFA855F7);
    }

    private void renderIntelBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        if (PhoneClientState.intelList.isEmpty()) {
            g.drawCenteredString(this.font, "NO CLASSIFIED INTEL", cx, py + 110, 0xFF64748B);
            return;
        }
        PhoneClientState.IntelEntry e = PhoneClientState.intelList.get(selectedIntelIdx);
        g.fill(px + 10, py + 36, px + PHONE_W - 10, py + 54, 0xFF281216);
        g.drawCenteredString(this.font, e.classification() + " (" + (selectedIntelIdx + 1) + "/" + PhoneClientState.intelList.size() + ")", cx, py + 41, 0xFFF59E0B);

        g.drawString(this.font, trimText(e.title(), PHONE_W - 24), px + 12, py + 64, 0xFFF8FAFC, false);
        g.fill(px + 12, py + 76, px + PHONE_W - 12, py + 77, 0xFFDC2626);

        List<String> lines = wrapText(e.body(), PHONE_W - 24);
        int ly = py + 84;
        for (String line : lines) {
            if (ly > py + PHONE_H - 72) break;
            g.drawString(this.font, line, px + 12, ly, 0xFFCBD5E1, false);
            ly += 11;
        }
        g.drawString(this.font, "RECEIVED " + e.time(), px + 12, py + PHONE_H - 70, 0xFF64748B, false);
    }

    private void renderBurnBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, "COVERT BURNER CONTROLS", cx, py + 40, 0xFFF97316);
        g.drawString(this.font, "SPOOFED CALLER / SMS HANDLE:", px + 12, py + 92, 0xFF94A3B8, false);
        g.drawString(this.font, "Wiping purges local chat logs", px + 12, py + 164, 0xFF64748B, false);
        g.drawString(this.font, "& destroys held Burner Phone.", px + 12, py + 176, 0xFF64748B, false);
    }

    private void renderSettingsBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, "SECURITY & PIN SETTINGS", cx, py + 40, 0xFFDC2626);
        g.drawString(this.font, "SET NEW 4-6 DIGIT PIN:", px + 12, py + 100, 0xFF94A3B8, false);
        g.drawCenteredString(this.font, "Current PIN: " + PhoneClientState.savedPin, cx, py + 170, 0xFF64748B);
    }

    private List<String> wrapText(String text, int maxPx) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            if (cur.isEmpty()) {
                cur.append(word);
            } else if (this.font.width(cur + " " + word) <= maxPx) {
                cur.append(' ').append(word);
            } else {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        return out;
    }

    private String trimText(String s, int maxPx) {
        if (s == null) return "";
        if (this.font.width(s) <= maxPx) return s;
        String out = s;
        while (out.length() > 1 && this.font.width(out + "..") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "..";
    }
}
