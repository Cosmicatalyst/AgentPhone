package com.cosmic.agentphone;

import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Right-click a surface to place the 3D Hacker Laptop on a desk,
 * or right-click in the air to open the portable Cyber-Deck terminal!
 */
public class HackerLaptopBlockItem extends BlockItem {
    public HackerLaptopBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            level.playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.55f, 1.45f);
            PhoneServerManager.syncAllTo(sp);
            ServerPlayNetworking.send(sp, new PhonePayloads.OpenPhoneS2C("LAPTOP", false));
        }
        return InteractionResult.SUCCESS;
    }
}
