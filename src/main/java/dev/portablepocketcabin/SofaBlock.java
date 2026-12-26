package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;

/** Connections are relative to the facing of the seated player. Each section is its own seat. */
final class SofaBlock extends FurnitureBlock {
	private static final MapCodec<SofaBlock> CODEC = simpleCodec(SofaBlock::new);
	static final BooleanProperty LEFT = BooleanProperty.create("left");
	static final BooleanProperty RIGHT = BooleanProperty.create("right");
	private static final VoxelShape BODY = Shapes.or(box(0, 0, 0, 16, 10, 16), box(0, 10, 13, 16, 16, 16));
	private static final VoxelShape LEFT_ARM = box(0, 10, 0, 3, 13, 13);
	private static final VoxelShape RIGHT_ARM = box(13, 10, 0, 16, 13, 13);
	private static final List<Map<Direction, VoxelShape>> SHAPES = List.of(
		Kind.ARMCHAIR.shapes, Shapes.rotateHorizontal(Shapes.or(BODY, RIGHT_ARM)),
		Shapes.rotateHorizontal(Shapes.or(BODY, LEFT_ARM)), Shapes.rotateHorizontal(BODY));

	SofaBlock(Properties properties) {
		super(Kind.ARMCHAIR, properties);
		registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(RIGHT, false));
	}

	@Override
	protected MapCodec<SofaBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(LEFT, RIGHT);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int shape = (state.getValue(LEFT) ? 1 : 0) | (state.getValue(RIGHT) ? 2 : 0);
		return SHAPES.get(shape).get(state.getValue(FACING));
	}

	private BlockState connect(BlockState state, Direction side, BlockState adjacent) {
		var facing = state.getValue(FACING);
		if (side.getAxis() == facing.getAxis() || side.getAxis().isVertical()) return state;
		return state.setValue(side == facing.getClockWise() ? RIGHT : LEFT,
			adjacent.is(this) && facing == adjacent.getValue(FACING));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		var state = super.getStateForPlacement(context);
		var right = state.getValue(FACING).getClockWise();
		var pos = context.getClickedPos();
		state = connect(state, right, context.getLevel().getBlockState(pos.relative(right)));
		return connect(state, right.getOpposite(), context.getLevel().getBlockState(pos.relative(right.getOpposite())));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
		Direction side, BlockPos neighbor, BlockState adjacent, RandomSource random) {
		return connect(state, side, adjacent);
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		if (mirror == Mirror.NONE) return state;
		return super.mirror(state, mirror).setValue(LEFT, state.getValue(RIGHT)).setValue(RIGHT, state.getValue(LEFT));
	}
}
