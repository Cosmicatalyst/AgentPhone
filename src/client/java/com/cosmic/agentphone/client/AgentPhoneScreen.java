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
 * Hitman / Agency OS Smartphone Screen — 4 tabs: MSG, CALL, INTEL, BURN.
 */
public class AgentPhoneScreen extends Screen {
    public enum Tab { MSG, CALL, INTEL, BURN }

    private static final int PHONE_W = 204;
    private static final int PHONE_H = 296;

    private Tab activeTab;
    private int px, py;

    private EditBox smsInput;
    private EditBox burnerAliasInput;
    private int selectedIntelIdx = 0;

    public AgentPhoneScreen(boolean openBurnerTab) {
        super(Component.literal("AgentPhone"));
        if (!"IDLE".equals(PhoneClientState.callState)) {
            this.activeTab = Tab.CALL;
        } else if (openBurnerTab) {
            this.activeTab = Tab.BURN;
        } else {
            this.activeTab = Tab.MSG;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false; // Never pause multiplayer / filming!
    }

    private List<String> getAllContactKeys() {
        Set<String> merged = new LinkedHashSet<>();
        String selfName = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.getGameProfile().name()
                : "";
        for (String c : PhoneClientState.contacts) {
            if (!c.equals(selfName)) merged.add(c);
        }
        for (String k : PhoneClientState.conversations.keySet()) {
            merged.add(k);
        }
        return new ArrayList<>(merged);
    }

    @Override
    protected void init() {
        super.init();
        this.px = (this.width - PHONE_W) / 2;
        this.py = (this.height - PHONE_H) / 2;

        if (activeTab == Tab.MSG) {
            PhoneClientState.unreadCount = 0;
        }

        List<String> keys = getAllContactKeys();
        if (PhoneClientState.selectedContact.isEmpty() && !keys.isEmpty()) {
            PhoneClientState.selectedContact = keys.get(0);
        }

        // Bottom 4 navigation buttons
        int navY = py + PHONE_H - 28;
        int btnW = (PHONE_W - 18) / 4;
        addRenderableWidget(Button.builder(Component.literal("MSG"), b -> switchTab(Tab.MSG))
                .bounds(px + 6, navY, btnW, 20).build());
        addRenderableWidget(Button.builder(Component.literal("CALL"), b -> switchTab(Tab.CALL))
                .bounds(px + 8 + btnW, navY, btnW, 20).build());
        addRenderableWidget(Button.builder(Component.literal("INTEL"), b -> switchTab(Tab.INTEL))
                .bounds(px + 10 + btnW * 2, navY, btnW, 20).build());
        addRenderableWidget(Button.builder(Component.literal("BURN"), b -> switchTab(Tab.BURN))
                .bounds(px + 12 + btnW * 3, navY, btnW, 20).build());

        switch (activeTab) {
            case MSG -> initMsgTab(keys);
            case CALL -> initCallTab(keys);
            case INTEL -> initIntelTab();
            case BURN -> initBurnTab();
        }
    }

    private void switchTab(Tab t) {
        this.activeTab = t;
        this.rebuildWidgets();
    }

    private void initMsgTab(List<String> keys) {
        // Contact cycle button at top
        String label = PhoneClientState.selectedContact.isEmpty()
                ? "NO CONTACTS ONLINE"
                : "TO: " + PhoneClientState.selectedContact + "  [NEXT]";
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            List<String> all = getAllContactKeys();
            if (!all.isEmpty()) {
                int idx = all.indexOf(PhoneClientState.selectedContact);
                PhoneClientState.selectedContact = all.get((idx + 1) % all.size());
                rebuildWidgets();
            }
        }).bounds(px + 10, py + 36, PHONE_W - 20, 18).build());

        // Message input + Send button
        int inputY = py + PHONE_H - 54;
        smsInput = new EditBox(this.font, px + 10, inputY, PHONE_W - 62, 18, Component.literal("Message"));
        smsInput.setMaxLength(200);
        smsInput.setHint(Component.literal("Type encrypted SMS..."));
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
                PhoneClientState.selectedContact,
                text,
                PhoneClientState.activeOutgoingAlias()
        ));
        smsInput.setValue("");
        playClickSound();
    }

    private void initCallTab(List<String> keys) {
        if ("RINGING_IN".equals(PhoneClientState.callState)) {
            addRenderableWidget(Button.builder(Component.literal("ACCEPT"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("ACCEPT", "", ""));
                rebuildWidgets();
            }).bounds(px + 14, py + PHONE_H - 70, 82, 24).build());
            addRenderableWidget(Button.builder(Component.literal("DECLINE"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("DECLINE", "", ""));
                rebuildWidgets();
            }).bounds(px + PHONE_W - 96, py + PHONE_H - 70, 82, 24).build());
            return;
        }
        if ("RINGING_OUT".equals(PhoneClientState.callState) || "ACTIVE".equals(PhoneClientState.callState)) {
            if ("ACTIVE".equals(PhoneClientState.callState)) {
                String muteLbl = PhoneClientState.callMuted ? "UNMUTE" : "MUTE";
                addRenderableWidget(Button.builder(Component.literal(muteLbl), b -> {
                    PhoneClientState.callMuted = !PhoneClientState.callMuted;
                    ClientPlayNetworking.send(new PhonePayloads.CallOptionC2S("MUTE", PhoneClientState.callMuted));
                    playClickSound();
                    rebuildWidgets();
                }).bounds(px + 12, py + PHONE_H - 118, 58, 20).build());

                String spkLbl = PhoneClientState.callSpeaker ? "SPK:ON" : "SPK:OFF";
                addRenderableWidget(Button.builder(Component.literal(spkLbl), b -> {
                    PhoneClientState.callSpeaker = !PhoneClientState.callSpeaker;
                    ClientPlayNetworking.send(new PhonePayloads.CallOptionC2S("SPEAKER", PhoneClientState.callSpeaker));
                    playClickSound();
                    rebuildWidgets();
                }).bounds(px + 73, py + PHONE_H - 118, 58, 20).build());

                String fltLbl = PhoneClientState.phoneFilter ? "PHONE" : "HD";
                addRenderableWidget(Button.builder(Component.literal(fltLbl), b -> {
                    PhoneClientState.phoneFilter = !PhoneClientState.phoneFilter;
                    ClientPlayNetworking.send(new PhonePayloads.CallOptionC2S("FILTER", PhoneClientState.phoneFilter));
                    playClickSound();
                    rebuildWidgets();
                }).bounds(px + 134, py + PHONE_H - 118, 58, 20).build());
            }

            addRenderableWidget(Button.builder(Component.literal("END CALL"), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S("HANGUP", "", ""));
                rebuildWidgets();
            }).bounds(px + 34, py + PHONE_H - 68, PHONE_W - 68, 24).build());
            return;
        }

        // Idle dialer list of online players
        int rowY = py + 56;
        int shown = 0;
        String selfName = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.getGameProfile().name()
                : "";
        for (String name : PhoneClientState.contacts) {
            if (name.equals(selfName)) continue;
            if (shown >= 6) break;
            final String target = name;
            addRenderableWidget(Button.builder(Component.literal("CALL  " + target), b -> {
                ClientPlayNetworking.send(new PhonePayloads.CallActionC2S(
                        "DIAL", target, PhoneClientState.activeOutgoingAlias()
                ));
                playClickSound();
            }).bounds(px + 12, rowY, PHONE_W - 24, 20).build());
            rowY += 24;
            shown++;
        }
    }

    private void initIntelTab() {
        int count = PhoneClientState.intelList.size();
        if (selectedIntelIdx >= count) selectedIntelIdx = 0;
        if (count > 1) {
            addRenderableWidget(Button.builder(Component.literal("< PREV"), b -> {
                selectedIntelIdx = (selectedIntelIdx - 1 + count) % count;
                rebuildWidgets();
            }).bounds(px + 12, py + PHONE_H - 56, 84, 18).build());

            addRenderableWidget(Button.builder(Component.literal("NEXT >"), b -> {
                selectedIntelIdx = (selectedIntelIdx + 1) % count;
                rebuildWidgets();
            }).bounds(px + PHONE_W - 96, py + PHONE_H - 56, 84, 18).build());
        }
    }

    private void initBurnTab() {
        String toggleTxt = PhoneClientState.burnerMode ? "BURNER SPOOF: ON" : "BURNER SPOOF: OFF";
        addRenderableWidget(Button.builder(Component.literal(toggleTxt), b -> {
            PhoneClientState.burnerMode = !PhoneClientState.burnerMode;
            playClickSound();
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
            playClickSound();
        }).bounds(px + 12, py + 128, PHONE_W - 24, 20).build());

        addRenderableWidget(Button.builder(Component.literal("WIPE LOGS & BURN DEVICE"), b -> {
            ClientPlayNetworking.send(new PhonePayloads.BurnerWipeC2S(true));
            this.onClose();
        }).bounds(px + 12, py + 188, PHONE_W - 24, 24).build());
    }

    public void refreshIfOpen() {
        this.rebuildWidgets();
    }

    private void playClickSound() {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45f, 1.3f);
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (activeTab == Tab.MSG && smsInput != null && smsInput.isFocused() && (event.key() == 257 || event.key() == 335)) {
            sendCurrentSms();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Outer metallic bezel + matte-black ICA phone chassis
        g.fill(px - 3, py - 3, px + PHONE_W + 3, py + PHONE_H + 3, 0xFF334155);
        g.fill(px - 2, py - 2, px + PHONE_W + 2, py + PHONE_H + 2, 0xFF0A0D12);
        g.fill(px, py, px + PHONE_W, py + PHONE_H, 0xF50E121A);

        // Top crimson ICA accent stripe + status bar
        int accent = PhoneClientState.burnerMode ? 0xFFF97316 : 0xFFDC2626;
        g.fill(px, py, px + PHONE_W, py + 3, accent);
        g.fill(px, py + 3, px + PHONE_W, py + 28, 0xFF141A24);
        g.fill(px, py + 28, px + PHONE_W, py + 29, 0xFF1E293B);

        String title = PhoneClientState.burnerMode ? "BURNER OS" : "AGENCY OS";
        g.drawString(this.font, title, px + 10, py + 10, accent, false);
        String rightMeta = PhoneClientState.nowTime() + "  5G";
        g.drawString(this.font, rightMeta, px + PHONE_W - this.font.width(rightMeta) - 10, py + 10, 0xFF94A3B8, false);

        // Bottom nav divider
        g.fill(px, py + PHONE_H - 32, px + PHONE_W, py + PHONE_H - 31, 0xFF1E293B);

        // Render active tab body
        switch (activeTab) {
            case MSG -> renderMsgBody(g);
            case CALL -> renderCallBody(g);
            case INTEL -> renderIntelBody(g);
            case BURN -> renderBurnBody(g);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderMsgBody(GuiGraphics g) {
        int boxTop = py + 58;
        int boxBot = py + PHONE_H - 60;
        g.fill(px + 8, boxTop, px + PHONE_W - 8, boxBot, 0xFF090C11);

        List<PhoneClientState.SmsEntry> msgs = PhoneClientState.conversations.get(PhoneClientState.selectedContact);
        if (msgs == null || msgs.isEmpty()) {
            g.drawCenteredString(this.font, "No encrypted messages yet.", px + PHONE_W / 2, boxTop + 60, 0xFF475569);
            g.drawCenteredString(this.font, "Type below and hit SEND.", px + PHONE_W / 2, boxTop + 74, 0xFF334155);
            return;
        }

        // Draw most recent messages from bottom up
        int curY = boxBot - 6;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            PhoneClientState.SmsEntry m = msgs.get(i);
            List<String> lines = wrapText(m.text(), PHONE_W - 38);
            int bubbleH = lines.size() * 10 + 16;
            curY -= bubbleH;
            if (curY < boxTop + 2) break;

            int bx = m.outgoing() ? px + 26 : px + 12;
            int bw = PHONE_W - 38;
            int bg = m.outgoing() ? 0xFF1E293B : 0xFF281216;
            int stripe = m.outgoing() ? 0xFF38BDF8 : 0xFFDC2626;
            g.fill(bx, curY, bx + bw, curY + bubbleH - 2, bg);
            g.fill(bx, curY, bx + 2, curY + bubbleH - 2, stripe);

            String hdr = (m.outgoing() ? "YOU" : m.sender()) + " · " + m.time();
            g.drawString(this.font, trimText(hdr, bw - 8), bx + 6, curY + 3, stripe, false);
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
            if (PhoneClientState.contacts.size() <= 1) {
                g.drawCenteredString(this.font, "Waiting for other agents...", cx, py + 110, 0xFF64748B);
                g.drawCenteredString(this.font, "Test mic filter: /phone loopback", cx, py + 126, 0xFF475569);
            }
            return;
        }

        // Active / Ringing dramatic ICA call screen
        int statusColor = "ACTIVE".equals(PhoneClientState.callState) ? 0xFF10B981 : 0xFFEF4444;
        String statusLbl = switch (PhoneClientState.callState) {
            case "RINGING_IN" -> "INCOMING ENCRYPTED CALL";
            case "RINGING_OUT" -> "ESTABLISHING SECURE LINE...";
            default -> "CONNECTED  ·  " + PhoneClientState.formatCallDuration();
        };
        g.drawCenteredString(this.font, statusLbl, cx, py + 52, statusColor);
        g.drawCenteredString(this.font, PhoneClientState.callDisplay, cx, py + 74, 0xFFFFFFFF);

        // Animated audio waveform bars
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
            if (ly > py + PHONE_H - 68) break;
            g.drawString(this.font, line, px + 12, ly, 0xFFCBD5E1, false);
            ly += 11;
        }
        g.drawString(this.font, "RECEIVED " + e.time(), px + 12, py + PHONE_H - 70, 0xFF64748B, false);
    }

    private void renderBurnBody(GuiGraphics g) {
        int cx = px + PHONE_W / 2;
        g.drawCenteredString(this.font, "COVERT BURNER CONTROLS", cx, py + 40, 0xFFF97316);
        g.drawString(this.font, "SPOOFED CALLER / SMS HANDLE:", px + 12, py + 92, 0xFF94A3B8, false);
        g.drawString(this.font, "Wiping purges local chat logs", px + 12, py + 160, 0xFF64748B, false);
        g.drawString(this.font, "& destroys held Burner Phone.", px + 12, py + 172, 0xFF64748B, false);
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
        if (this.font.width(s) <= maxPx) return s;
        String out = s;
        while (out.length() > 1 && this.font.width(out + "..") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "..";
    }
}
