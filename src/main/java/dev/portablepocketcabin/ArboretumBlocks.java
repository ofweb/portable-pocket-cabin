package dev.portablepocketcabin;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import java.util.function.Function;

/** The arboretum's own blocks (B-0023). They are part of the cabin, so they cannot be broken or moved, and have no items. */
final class ArboretumBlocks {
	static final Block ARBORETUM_DOOR = register("arboretum_door", properties -> new ArboretumDoorBlock(ArboretumDoorBlock.Leads.INTO_GROVE, properties), fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block AQUACULTURE_DOOR = register("aquaculture_door", properties -> new ArboretumDoorBlock(ArboretumDoorBlock.Leads.AQUACULTURE, properties), fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block STABLE_DOOR = register("stable_door", properties -> new ArboretumDoorBlock(ArboretumDoorBlock.Leads.STABLE, properties), fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block PEN_DOOR = register("pen_door", properties -> new ArboretumDoorBlock(ArboretumDoorBlock.Leads.HERD, properties), fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block GROVE_DOOR = register("grove_door", properties -> new ArboretumDoorBlock(ArboretumDoorBlock.Leads.TO_CABIN, properties), fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block RETURN_DOOR = register("return_door", properties -> new ArboretumDoorBlock(ArboretumDoorBlock.Leads.HOME, properties), fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block PLANTING_BOARD = register("planting_board", PlantingBoardBlock::new, fixed().sound(SoundType.WOOD).noOcclusion());

	static final Block BASKET = register("hanging_basket", CultureBlock::new, fixed().sound(SoundType.WOOD).noOcclusion());
	static final Block PEDESTAL = register("culture_pedestal", CultureBlock::new,
		fixed().sound(SoundType.AMETHYST).noOcclusion().lightLevel(s -> s.getValue(CultureBlock.STAGE)==0 ? 2 : 5+3*((s.getValue(CultureBlock.STAGE)-1)%4)));

	private ArboretumBlocks() { }

	private static BlockBehaviour.Properties fixed() {
		return BlockBehaviour.Properties.of().strength(-1.0F, 3_600_000.0F).noLootTable().pushReaction(PushReaction.BLOCK);
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, PortablePocketCabin.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}

	static void register() { }
}
