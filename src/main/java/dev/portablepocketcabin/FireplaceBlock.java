package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** Enclosed decorative hearth. The flame is part of the model, never a fire block. */
final class FireplaceBlock extends HorizontalDirectionalBlock {
	private static final MapCodec<FireplaceBlock> CODEC = simpleCodec(FireplaceBlock::new);
	static final Block FIREPLACE = CookingBlocks.register("fireplace", FireplaceBlock::new,
		Properties.of().strength(2, 6).noOcclusion().lightLevel(state -> state.getValue(LIT) ? 14 : 0));

	static void register() {
		GrandFireplace.register();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(entries -> entries.accept(FIREPLACE));
	}

	private FireplaceBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, true));
	}

	@Override
	protected MapCodec<FireplaceBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, LIT);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
		if (level instanceof ServerLevel server) {
			if (!player.mayBuild() || !CabinCorridors.mayChange(server, player.getUUID(), pos)) return InteractionResult.FAIL;
			level.setBlockAndUpdate(pos, state.cycle(LIT));
			level.playSound(null, pos, state.getValue(LIT) ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.FLINTANDSTEEL_USE,
				SoundSource.BLOCKS, .6F, 1F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		embers(state, level, pos, random);
	}

	static void embers(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT)) return;
		if (random.nextInt(10) == 0) {
			level.playLocalSound(pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS,
				.35F + random.nextFloat() * .15F, .85F + random.nextFloat() * .25F, false);
		}
		if (random.nextInt(5) == 0) {
			var front = state.getValue(FACING);
			var side = front.getClockWise();
			double offset = (random.nextDouble() - .5) * .44;
			level.addParticle(ParticleTypes.LAVA,
				pos.getX() + .5 + front.getStepX() * .38 + side.getStepX() * offset, pos.getY() + .31,
				pos.getZ() + .5 + front.getStepZ() * .38 + side.getStepZ() * offset, 0, .02, 0);
		}
	}
}
