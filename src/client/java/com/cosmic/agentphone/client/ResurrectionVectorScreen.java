package com.cosmic.agentphone.client;

import com.cosmic.agentphone.net.MourningPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Hardcore Resurrection Vector GUI (opened by right-clicking the Basketball!):
 * Lists all players banned/departed from Hardcore death — click any name to unban,
 * revive, and trigger the dramatic lightning resurrection ritual!
 */
public class ResurrectionVectorScreen extends Screen {
    private static final int W = 250;
    private static final int H = 224;
    private final List<String> fallenPlayers;
    private int sx, sy;
    private EditBox manualInput;

    public ResurrectionVectorScreen(List<String> fallenPlayers) {
        super(Component.literal("Resurrection Vector"));
        this.fallenPlayers = new ArrayList<>(fallenPlayers);
    }

    @Override
    protected void init() {
        super.init();
        sx = (this.width - W) / 2;
        sy = (this.height - H) / 2;

        this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.onClose())
                .bounds(sx + W - 22, sy + 6, 16, 15).build());

        int y = sy + 48;
        int shown = 0;
        for (String name : fallenPlayers) {
            if (shown >= 5) break;
            final String target = name;
            this.addRenderableWidget(Button.builder(Component.literal("REVIVE  " + target), b -> {
                ClientPlayNetworking.send(new MourningPayloads.ResurrectPlayerC2S(target));
                this.onClose();
            }).bounds(sx + 14, y, W - 28, 21).build());
            y += 24;
            shown++;
        }

        // Manual name input fallback (e.g. if player died before mod install or for filming tests!)
        manualInput = new EditBox(this.font, sx + 14, sy + H - 30, W - 82, 18, Component.literal("Player Name"));
        manualInput.setMaxLength(24);
        manualInput.setHint(Component.literal("Username..."));
        this.addRenderableWidget(manualInput);

        this.addRenderableWidget(Button.builder(Component.literal("REVIVE"), b -> {
            String n = manualInput.getValue().trim();
            if (!n.isEmpty()) {
                ClientPlayNetworking.send(new MourningPayloads.ResurrectPlayerC2S(n));
                this.onClose();
            }
        }).bounds(sx + W - 64, sy + H - 30, 50, 18).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0xAA050205);

        // Obsidian & crimson-gold border
        g.fill(sx - 3, sy - 3, sx + W + 3, sy + H + 3, 0xFFD97706);
        g.fill(sx - 1, sy - 1, sx + W + 1, sy + H + 1, 0xFFDC2626);
        g.fill(sx, sy, sx + W, sy + H, 0xFF0A0609);

        // Header bar
        g.fill(sx, sy, sx + W, sy + 26, 0xFF1A0B0E);
        g.fill(sx, sy + 26, sx + W, sy + 27, 0xFFD97706);
        g.drawString(this.font, "RESURRECTION VECTOR", sx + 12, sy + 9, 0xFFFACC15, false);

        g.drawCenteredString(this.font, "DEPARTED SOULS (" + fallenPlayers.size() + ")", sx + W / 2, sy + 34, 0xFFFCA5A5);

        if (fallenPlayers.isEmpty()) {
            g.fill(sx + 14, sy + 56, sx + W - 14, sy + 114, 0xFF14090C);
            g.drawCenteredString(this.font, "No banned / fallen players detected.", sx + W / 2, sy + 72, 0xFF94A3B8);
            g.drawCenteredString(this.font, "Enter a username below to summon.", sx + W / 2, sy + 88, 0xFF64748B);
        }

        g.drawString(this.font, "DIRECT SUMMON:", sx + 14, sy + H - 42, 0xFF94A3B8, false);
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
