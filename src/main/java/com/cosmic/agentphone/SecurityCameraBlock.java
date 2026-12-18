package com.cosmic.agentphone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SecurityCameraBlock extends Block {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE_NORTH = Block.box(4.5, 4.5, 3.0, 11.5, 11.5, 16.0);
    private static final VoxelShape SHAPE_SOUTH = Block.box(4.5, 4.5, 0.0, 11.5, 11.5, 13.0);
    private static final VoxelShape SHAPE_WEST  = Block.box(3.0, 4.5, 4.5, 16.0, 11.5, 11.5);
    private static final VoxelShape SHAPE_EAST  = Block.box(0.0, 4.5, 4.5, 13.0, 11.5, 11.5);

    public SecurityCameraBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_SOUTH;
            case WEST  -> SHAPE_WEST;
            case EAST  -> SHAPE_EAST;
            default    -> SHAPE_NORTH;
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            Direction facing = state.getValue(FACING);
            String camId = PhoneServerManager.registerCamera(sl, pos, facing);
            if (placer instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("[AgentPhone] Deployed Security Camera: " + camId + " (Hackable via Phone -> HACK)"), true);
            }
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            PhoneServerManager.unregisterCamera(sl, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            String camId = PhoneServerManager.getOrRegisterCamera(sl, pos, state.getValue(FACING));
            sp.displayClientMessage(Component.literal("[CCTV] " + camId + " online at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()), true);
        }
        return InteractionResult.SUCCESS;
    }
}
