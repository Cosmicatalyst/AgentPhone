package com.cosmic.agentphone;

import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class AgentPhoneItem extends Item {
    private final boolean burner;

    public AgentPhoneItem(Properties properties, boolean burner) {
        super(properties);
        this.burner = burner;
    }

    public boolean isBurner() {
        return burner;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            PhoneServerManager.syncAllTo(sp);
            ServerPlayNetworking.send(sp, new PhonePayloads.OpenPhoneS2C(burner ? "BURN" : "HOME", false));
        }
        return InteractionResult.SUCCESS;
    }
}
