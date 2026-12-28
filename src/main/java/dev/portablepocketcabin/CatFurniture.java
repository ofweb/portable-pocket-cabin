package dev.portablepocketcabin;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.*;

import java.util.ArrayList;
import java.util.List;

public final class CatFurniture {
	private static final List<Item> ITEMS = new ArrayList<>();
	static final TagKey<Block> HEAT = TagKey.create(Registries.BLOCK,PortablePocketCabin.id("cat_warmth"));
	static final TagKey<Block> BEDDING = TagKey.create(Registries.BLOCK,PortablePocketCabin.id("cat_bedding"));
	static final TagKey<Block> PERCH = TagKey.create(Registries.BLOCK,PortablePocketCabin.id("cat_perches"));
	static final IntegerProperty CONTENTS = IntegerProperty.create("contents",0,CatDiet.MAX);
	static final Block BOWL = piece("cat_bowl",Block.column(10,0,4));
	static final Block BED = piece("cat_bed",Block.column(16,0,4));
	static final Block TREE = piece("cat_tree",Shapes.or(Block.column(16,0,2),Block.column(5,2,14),Block.column(16,14,16)));
	static final Block POST = piece("scratching_post",Shapes.or(Block.column(14,0,2),Block.column(6,2,15)));
	static final Block SHELF = piece("cat_shelf",Block.column(16,13,16));
	static final Block HAMMOCK = piece("window_hammock",Block.column(16,7,10));
	static final Block BOX = piece("cat_box",Block.column(16,0,2));
	static final Block YARN = piece("yarn_ball",Block.column(6,0,6));
	static final Item WAND = item("feather_wand",null);
	static final Item TREAT = item("cat_treat",null);

	static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(entries -> ITEMS.forEach(entries::accept));
	}

	private static Item item(String name,Block b) {
		var key = ResourceKey.create(Registries.ITEM,PortablePocketCabin.id(name));
		var props = new Item.Properties().setId(key);
		Item item = b == null ? new Item(props) : new BlockItem(b,props.useBlockDescriptionPrefix());
		ITEMS.add(item);
		return Registry.register(BuiltInRegistries.ITEM,key,item);
	}

	private static Block piece(String name,VoxelShape shape) {
		var key = ResourceKey.create(Registries.BLOCK,PortablePocketCabin.id(name));
		var props = BlockBehaviour.Properties.of().setId(key).noOcclusion().strength(.6f).sound(SoundType.WOOD);
		var b = Registry.register(BuiltInRegistries.BLOCK,key,name.equals("cat_bowl") ? new Bowl(props.randomTicks(),shape) : new Piece(props,shape));
		item(name,b);
		return b;
	}

	private static class Piece extends Block {
		private final VoxelShape shape;
		Piece(Properties p,VoxelShape shape) { super(p); this.shape = shape; }
		@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) { return shape; }
	}

	private static final class Bowl extends Piece {
		Bowl(Properties p,VoxelShape shape) { super(p,shape); registerDefaultState(defaultBlockState().setValue(CONTENTS,0)); }
		@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(CONTENTS); }
		@Override protected boolean isRandomlyTicking(BlockState state) {
			return state.getValue(CONTENTS) == CatDiet.WATER;
		}

		@Override protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level,
				BlockPos pos, net.minecraft.util.RandomSource random) {
			if (isRandomlyTicking(state) && random.nextInt(12) == 0 && !CabinCorridors.isPaused(level,pos))
				level.setBlockAndUpdate(pos,state.setValue(CONTENTS,CatDiet.STALE));
		}
	}

	public static boolean soft(BlockState s) {
		return s.is(BEDDING) || s.is(BED) || s.is(HAMMOCK) || s.is(TREE) || s.is(BOX)
			|| s.is(BlockTags.BEDS) || s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS);
	}

	static boolean hazard(BlockState s) {
		return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK)
			|| s.is(Blocks.CACTUS) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.SWEET_BERRY_BUSH)
			|| s.is(Blocks.WITHER_ROSE) || s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.NETHER_PORTAL)
			|| s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY);
	}

	static boolean food(ItemStack stack) {
		return CatDiet.serving(stack) != CatDiet.EMPTY;
	}

	static InteractionResult use(ServerPlayer p,BlockPos pos,ItemStack held) {
		var level = p.level();
		var state = level.getBlockState(pos);
		if (!state.is(BOWL)) return InteractionResult.PASS;
		if (!CabinCorridors.mayChange(level,p.getUUID(),pos) || !p.mayBuild()
			|| p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)>36) return InteractionResult.FAIL;
		int next = held.is(Items.WATER_BUCKET) ? CatDiet.WATER : CatDiet.serving(held);
		int current = state.getValue(CONTENTS);
		if (next == CatDiet.EMPTY || current != CatDiet.EMPTY && !(current == CatDiet.STALE && next == CatDiet.WATER)) {
			Livestock.tell(p,CatDiet.name(current));
		} else if (level.setBlockAndUpdate(pos,state.setValue(CONTENTS,next))) {
			held.consume(1,p);
			if (next == CatDiet.WATER && !p.hasInfiniteMaterials()) p.getInventory().placeItemBackInInventory(new ItemStack(Items.BUCKET));
		}
		return InteractionResult.SUCCESS_SERVER;
	}
}
