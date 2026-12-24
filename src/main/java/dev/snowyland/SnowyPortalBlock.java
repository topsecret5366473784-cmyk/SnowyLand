package dev.snowyland;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SnowyPortalBlock extends Block {
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<Direction.Axis> AXIS =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS;

    private static final VoxelShape X_SHAPE = Shapes.box(7.0 / 16.0, 0, 0, 9.0 / 16.0, 1, 1);
    private static final VoxelShape Z_SHAPE = Shapes.box(0, 0, 7.0 / 16.0, 1, 1, 9.0 / 16.0);

    public SnowyPortalBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X));
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(AXIS);
    }

    // Thin selectable plane, matching the Nether portal's orientation.
    // The block remains non-solid; this is an outline/interaction shape only.
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.X ? X_SHAPE : Z_SHAPE;
    }
}