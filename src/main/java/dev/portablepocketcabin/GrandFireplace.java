package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.Locale;
import java.util.Set;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** Only the centre at floor level owns an item, a block entity and a loot table. */
abstract class GrandFireplace extends HorizontalDirectionalBlock {
	enum Finish implements StringRepresentable {
		STONE, BRICK, SLATE;
		@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
	}

	enum Section implements StringRepresentable {
		LEFT(1, 0), RIGHT(-1, 0), LEFT_BEAM(1, 1), RIGHT_BEAM(-1, 1), DAMPER(0, 1), FLUE(0, 2);

		final int x, y;
		Section(int x, int y) { this.x = x; this.y = y; }
		@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
		BlockPos at(BlockPos base, Direction facing) { return base.relative(facing.getClockWise(), x).above(y); }
		BlockPos base(BlockPos pos, Direction facing) { return pos.relative(facing.getClockWise(), -x).below(y); }
		boolean rack() { return y == 0; }
	}

	static final EnumProperty<Finish> FINISH = EnumProperty.create("finish", Finish.class);
	static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);
	static final BooleanProperty STACKED = BooleanProperty.create("stacked");
	static final BooleanProperty STOKED = BooleanProperty.create("stoked");
	static final Block HEARTH = CookingBlocks.register("grand_fireplace", Hearth::new,
		masonry().lightLevel(state -> state.getValue(LIT) ? (state.getValue(STOKED) ? 15 : 13) : 0));
	private static final ResourceKey<Block> PART_KEY = ResourceKey.create(Registries.BLOCK, PortablePocketCabin.id("grand_fireplace_part"));
	static final Block PART = Registry.register(BuiltInRegistries.BLOCK, PART_KEY, new Part(masonry().noLootTable().setId(PART_KEY)));
	static final BlockEntityType<Firewood> FIREWOOD = CookingBlocks.registerEntity("grand_fireplace",
		new BlockEntityType<>(Firewood::new, Set.of(HEARTH)));

	static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(entries -> entries.accept(HEARTH));
	}

	private static Properties masonry() {
		return Properties.of().strength(2, 6).noOcclusion().pushReaction(PushReaction.BLOCK);
	}

	GrandFireplace(Properties properties) { super(properties); }

	static final class Hearth extends GrandFireplace implements EntityBlock {
		private static final MapCodec<Hearth> CODEC = simpleCodec(Hearth::new);

		Hearth(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(FINISH, Finish.STONE)
				.setValue(LIT, true).setValue(STOKED, false));
		}

		@Override protected MapCodec<Hearth> codec() { return CODEC; }
		@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(FACING, FINISH, LIT, STOKED);
		}

		@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Firewood(pos, state); }

		@Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
			if (level.isClientSide() || type != FIREWOOD || !state.getValue(LIT) || !state.getValue(STOKED)) return null;
			return (world, pos, current, entity) -> ((Firewood) entity).tick((ServerLevel) world);
		}

		@Override public BlockState getStateForPlacement(BlockPlaceContext context) {
			var level = context.getLevel();
			var base = context.getClickedPos();
			var player = context.getPlayer();
			var front = context.getHorizontalDirection().getOpposite();
			if (!clear(level, base, player, true)) return null;
			for (var section : Section.values()) {
				if (!clear(level, section.at(base, front), player, section.rack())) return null;
			}
			return defaultBlockState().setValue(FACING, front);
		}

		private boolean clear(Level level, BlockPos pos, Player player, boolean floor) {
			if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isEmptyBlock(pos)
				|| !level.isUnobstructed(defaultBlockState(), pos, CollisionContext.empty())
				|| floor && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) return false;
			return !(level instanceof ServerLevel server) || player != null && canModify(server, pos, player)
				&& !CabinProtection.isProtected(server, pos);
		}

		@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
			var front = state.getValue(FACING);
			for (var section : Section.values()) {
				var target = section.at(pos, front);
				if (!level.getBlockState(pos).is(HEARTH)) return;
				if (!level.isEmptyBlock(target) || !level.setBlockAndUpdate(target, PART.defaultBlockState()
					.setValue(SECTION, section).setValue(FACING, front).setValue(FINISH, state.getValue(FINISH)))) {
					if (level instanceof ServerLevel server) server.destroyBlock(pos, placer instanceof Player p && !p.isCreative());
					return;
				}
			}
		}

		@Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
			var front = state.getValue(FACING);
			for (var section : Section.values()) {
				var target = section.at(pos, front);
				if (matches(level.getBlockState(target), front, section)) level.removeBlock(target, false);
			}
		}

		@Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
			FireplaceBlock.embers(state, level, pos, random);
		}
	}

	static boolean matches(BlockState state, Direction front, Section section) {
		return state.is(PART) && state.getValue(FACING) == front && state.getValue(SECTION) == section;
	}

	static final class Part extends GrandFireplace {
		private static final MapCodec<Part> CODEC = simpleCodec(Part::new);

		Part(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(FINISH, Finish.STONE).setValue(STACKED, false));
		}

		@Override protected MapCodec<Part> codec() { return CODEC; }
		@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(FACING, FINISH, SECTION, STACKED);
		}

		@Override protected BlockState mirror(BlockState state, Mirror mirror) {
			if (mirror == Mirror.NONE) return state;
			return super.mirror(state, mirror).setValue(SECTION, switch (state.getValue(SECTION)) {
				case LEFT -> Section.RIGHT;
				case RIGHT -> Section.LEFT;
				case LEFT_BEAM -> Section.RIGHT_BEAM;
				case RIGHT_BEAM -> Section.LEFT_BEAM;
				default -> state.getValue(SECTION);
			});
		}

		@Override protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean data) {
			return new ItemStack(HEARTH);
		}

		@Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
			if (level instanceof ServerLevel server && player.isCreative()) removeHearth(server, pos, state, false);
			return super.playerWillDestroy(level, pos, state, player);
		}

		@Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
			removeHearth(level, pos, state, true);
		}

		private void removeHearth(ServerLevel level, BlockPos pos, BlockState state, boolean drops) {
			var front = state.getValue(FACING);
			var base = state.getValue(SECTION).base(pos, front);
			var hearth = level.getBlockState(base);
			if (hearth.is(HEARTH) && hearth.getValue(FACING) == front) level.destroyBlock(base, drops);
		}
	}

	private static boolean canModify(ServerLevel level, BlockPos pos, Player player) {
		return player.mayBuild() && !player.isSpectator() && level.mayInteract(player, pos)
			&& CabinCorridors.mayChange(level, player.getUUID(), pos);
	}

	private Firewood accessible(ServerLevel level, BlockState state, BlockPos pos, Player player) {
		var front = state.getValue(FACING);
		var base = state.is(PART) ? state.getValue(SECTION).base(pos, front) : pos;
		if (!canModify(level, pos, player) || !canModify(level, base, player)) return null;
		return level.getBlockEntity(base) instanceof Firewood rack && rack.getBlockState().getValue(FACING) == front ? rack : null;
	}

	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
		Player player, InteractionHand hand, BlockHitResult hit) {
		if (!stack.is(ItemTags.LOGS_THAT_BURN) || !state.is(PART) || !state.getValue(SECTION).rack())
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level instanceof ServerLevel server) {
			var rack = accessible(server, state, pos, player);
			if (rack == null) return InteractionResult.FAIL;
			rack.store(stack, player);
		}
		return InteractionResult.SUCCESS;
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
		if (level instanceof ServerLevel server) {
			var rack = accessible(server, state, pos, player);
			if (rack == null) return InteractionResult.FAIL;
			if (state.is(HEARTH)) rack.toggleFire();
			else switch (state.getValue(SECTION)) {
				case LEFT, RIGHT -> rack.retrieve(player);
				case DAMPER -> rack.toggleStoking(player);
				case FLUE -> rack.changeFinish();
				case LEFT_BEAM, RIGHT_BEAM -> { return InteractionResult.PASS; }
			}
		}
		return InteractionResult.SUCCESS;
	}
}
