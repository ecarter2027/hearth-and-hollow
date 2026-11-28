package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A writing desk doubles as a workbench: right-click it for a crafting grid. */
public class WritingDeskBlock extends FacingShapedBlock {
    private static final Component TITLE = Component.translatable("container.hearthhollow.writing_desk");

    public WritingDeskBlock(Properties props, VoxelShape north) {
        super(props, north);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ContainerLevelAccess access = ContainerLevelAccess.create(level, pos);
        WritingDeskBlock desk = this;
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new CraftingMenu(id, inventory, access) {
            @Override
            public boolean stillValid(Player who) {
                return stillValid(access, who, desk);
            }
        }, TITLE));
        player.awardStat(Stats.INTERACT_WITH_CRAFTING_TABLE);
        return InteractionResult.CONSUME;
    }
}
