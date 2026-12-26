package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;
import java.util.Map;

class FurnitureBlock extends HorizontalDirectionalBlock {
	private static final MapCodec<FurnitureBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(block -> block.kind),
		FurnitureBlock.<FurnitureBlock>propertiesCodec()).apply(instance, FurnitureBlock::new));

	enum Kind implements StringRepresentable {
		ARMCHAIR(true, Shapes.or(box(0, 0, 0, 16, 10, 16), box(0, 10, 13, 16, 16, 16),
			box(0, 10, 0, 3, 13, 13), box(13, 10, 0, 16, 13, 13))),
		ROCKER(true, Shapes.or(box(1, 0, 0, 15, 10, 16), box(2, 10, 12, 14, 16, 15))),
		CHAIR(true, Shapes.or(box(2, 0, 2, 14, 10, 14), box(2, 10, 12, 14, 16, 14))),
		BENCH(true, box(0, 0, 2, 16, 10, 14)),
		TABLE(false, Shapes.or(box(0, 13, 0, 16, 16, 16), box(1, 0, 1, 15, 13, 15))),
		BOOKSHELF(false, Shapes.block()),
		NIGHTSTAND(false, Shapes.or(box(0, 14, 0, 16, 16, 16), box(1, 0, 1, 15, 14, 15))),
		SHELF(false, Shapes.or(box(0, 13, 3, 16, 16, 16), box(2, 6, 13, 4, 13, 16), box(12, 6, 13, 14, 13, 16)));

		final boolean seat;
		final Map<Direction, VoxelShape> shapes;

		Kind(boolean seat, VoxelShape shape) {
			this.seat = seat;
			shapes = Shapes.rotateHorizontal(shape);
		}

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	final Kind kind;

	FurnitureBlock(Kind kind, Properties properties) {
		super(properties);
		this.kind = kind;
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends FurnitureBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		var direction = context.getHorizontalDirection().getOpposite();
		if (kind == Kind.SHELF && context.getClickedFace().getAxis().isHorizontal()) direction = context.getClickedFace();
		return defaultBlockState().setValue(FACING, direction);
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		if (kind != Kind.SHELF) return true;
		Direction front = state.getValue(FACING);
		BlockPos wall = pos.relative(front.getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, front);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
		Direction side, BlockPos neighbor, BlockState adjacent, RandomSource random) {
		return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return kind.shapes.get(state.getValue(FACING));
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!kind.seat || !player.getMainHandItem().isEmpty() || player.isShiftKeyDown()) return InteractionResult.PASS;
		return FurnitureSeat.sit(state, level, pos, player);
	}
}
