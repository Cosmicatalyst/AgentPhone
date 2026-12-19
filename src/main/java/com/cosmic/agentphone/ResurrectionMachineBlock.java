package com.cosmic.agentphone;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Glowing 3D Resurrection Machine Core:
 *  - Right-Click: Open Hardcore Departed Souls Resurrection GUI
 *  - Shift + Right-Click: Automatically construct the giant 9x9x9 Beacon & Tesla Pylon Contraption!
 */
public class ResurrectionMachineBlock extends Block {
    public ResurrectionMachineBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            ResurrectionManager.registerMachine(sl, pos);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            ResurrectionManager.unregisterMachine(sl, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            if (sp.isShiftKeyDown()) {
                // Shift + Right-Click builds the massive 9x9x9 Beacon + 4 Tesla Pylon Contraption!
                ResurrectionManager.buildGiantContraption(sl, pos);
                sl.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0f, 0.8f);
                sl.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 0.7f);
            } else {
                ResurrectionManager.registerMachine(sl, pos);
                ResurrectionManager.openGuiFor(sp);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
