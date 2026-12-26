package dev.portablepocketcabin;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

import java.util.List;

final class CabinFurniture {
	private CabinFurniture() {}

	static final Block ARMCHAIR = piece("armchair", FurnitureBlock.Kind.ARMCHAIR);
	static final Block SOFA = CookingBlocks.register("sofa", SofaBlock::new, wood());
	static final Block ROCKING_CHAIR = piece("rocking_chair", FurnitureBlock.Kind.ROCKER);
	static final Block DINING_CHAIR = piece("dining_chair", FurnitureBlock.Kind.CHAIR);
	static final Block BENCH = piece("bench", FurnitureBlock.Kind.BENCH);
	static final Block DINING_TABLE = piece("dining_table", FurnitureBlock.Kind.TABLE);
	static final Block BOOKSHELF = piece("cabin_bookshelf", FurnitureBlock.Kind.BOOKSHELF);
	static final Block BEDSIDE_TABLE = piece("bedside_table", FurnitureBlock.Kind.NIGHTSTAND);
	static final Block WALL_SHELF = piece("wall_shelf", FurnitureBlock.Kind.SHELF);
	static final Block RUG = CookingBlocks.register("woven_rug", CarpetBlock::new,
		Properties.of().strength(.2F).sound(SoundType.WOOL).noOcclusion());
	static final List<Block> ALL = List.of(ARMCHAIR, SOFA, ROCKING_CHAIR, DINING_CHAIR, BENCH, DINING_TABLE,
		BOOKSHELF, BEDSIDE_TABLE, WALL_SHELF, RUG);

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE,
		PortablePocketCabin.id("furniture_seat"));
	static final EntityType<FurnitureSeat> SEAT = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
		EntityType.Builder.<FurnitureSeat>of(FurnitureSeat::new, MobCategory.MISC)
			.sized(.1F, .1F).passengerAttachments(0F).noSummon().noLootTable()
			.clientTrackingRange(5).build(KEY));

	private static Properties wood() {
		return Properties.of().strength(2).sound(SoundType.WOOD).noOcclusion();
	}

	private static Block piece(String name, FurnitureBlock.Kind kind) {
		return CookingBlocks.register(name, properties -> new FurnitureBlock(kind, properties), wood());
	}

	static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(entries -> ALL.forEach(entries::accept));
	}
}
