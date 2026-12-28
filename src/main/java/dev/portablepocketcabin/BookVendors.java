package dev.portablepocketcabin;

import com.google.common.collect.ImmutableSet;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PoiHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.TickTask;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.List;

public final class BookVendors {
	static final ResourceKey<VillagerProfession> PROFESSION = ResourceKey.create(Registries.VILLAGER_PROFESSION, PortablePocketCabin.id("book_vendor"));
	static final ResourceKey<PoiType> JOB = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, PortablePocketCabin.id("bookstall"));
	private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, JOB.identifier());
	static final Block BOOKSTALL = Registry.register(BuiltInRegistries.BLOCK, BLOCK_KEY,
		new BookstallBlock(BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD).noOcclusion().setId(BLOCK_KEY)));
	private static final AttachmentType<String> SPECIALTY = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("book_specialty"), Codec.STRING);
	private static final AttachmentType<BlockPos> UNCLAIMED = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("generated_bookstall"), BlockPos.CODEC);

	enum Book {
		STORAGE(CabinItems.STORAGE_BOOK, 12, 36),
		CRAFTING(CabinItems.CRAFTING_BOOK, 12, 36),
		KITCHEN(CabinItems.KITCHEN_BOOK, 16, 48),
		SMELTING(CabinItems.SMELTING_BOOK, 16, 48),
		GREENHOUSE(CabinItems.GREENHOUSE_BOOK, 20, 60),
		ENCHANTING(CabinItems.ENCHANTING_BOOK, 24, 64),
		ARBORETUM(CabinItems.ARBORETUM_BOOK, 24, 64),
		LOADOUT(CabinItems.LOADOUT_BOOK, 16, 48),
		CRAFT_AUTOMATION(CabinItems.CRAFT_AUTOMATION_BOOK, 20, 60),
		SMELT_AUTOMATION(CabinItems.SMELT_AUTOMATION_BOOK, 20, 60),
		HARVEST_AUTOMATION(CabinItems.HARVEST_AUTOMATION_BOOK, 20, 60),
		REPLANT_AUTOMATION(CabinItems.REPLANT_AUTOMATION_BOOK, 20, 60),
		GROVE_AUTOMATION(CabinItems.GROVE_AUTOMATION_BOOK, 20, 60),
		ENCHANT_AUTOMATION(CabinItems.ENCHANT_AUTOMATION_BOOK, 20, 60),
		KITCHEN_AUTOMATION(CabinItems.KITCHEN_AUTOMATION_BOOK, 20, 60),
		BUTCHERY_AUTOMATION(CabinItems.BUTCHERY_AUTOMATION_BOOK, 20, 60),
		REPAIR_AUTOMATION(CabinItems.REPAIR_AUTOMATION_BOOK, 20, 60),
		LIQUID_STORAGE(CabinItems.LIQUID_STORAGE_BOOK, 16, 48),
		BREWING(CabinItems.BREWING_BOOK, 20, 60),
		BREW_AUTOMATION(CabinItems.BREW_AUTOMATION_BOOK, 20, 60),
		ALCHEMY(CabinItems.ALCHEMY_BOOK, 20, 60),
		ALCHEMY_AUTOMATION(CabinItems.ALCHEMY_AUTOMATION_BOOK, 20, 60),
		FARM_COW(CabinItems.FARM_COW, 20, 60),
		FARM_SHEEP(CabinItems.FARM_SHEEP, 20, 60),
		FARM_PIG(CabinItems.FARM_PIG, 20, 60),
		FARM_CHICKEN(CabinItems.FARM_CHICKEN, 20, 60),
		FARM_DUCK(CabinItems.FARM_DUCK, 20, 60),
		FARM_RABBIT(CabinItems.FARM_RABBIT, 20, 60),
		FARM_GOAT(CabinItems.FARM_GOAT, 20, 60),
		FARM_FEEDING(CabinItems.FARM_FEEDING, 20, 60),
		FARM_BREEDING(CabinItems.FARM_BREEDING, 20, 60),
		FARM_COLLECTION(CabinItems.FARM_COLLECTION, 20, 60),
		FARM_SURPLUS(CabinItems.FARM_SURPLUS, 20, 60),
		FARM_BEEKEEPING(CabinItems.FARM_BEEKEEPING, 20, 60),
		AQUACULTURE(CabinItems.AQUACULTURE_BOOK, 20, 60),
		STABLE(CabinItems.STABLE_BOOK, 20, 60);

		final Item item;
		final int price;
		final int premium;
		Book(Item item, int price, int premium) {
			this.item = item;
			this.price = price;
			this.premium = premium;
		}
		int orderCost(boolean master) { return master ? premium - 8 : premium; }
	}
	static final List<Book> CATALOGUE = List.of(Book.values());

	private BookVendors() {}

	static void register() {
		var key = ResourceKey.create(Registries.ITEM, JOB.identifier());
		Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(BOOKSTALL, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.accept(BOOKSTALL));
		PoiHelper.register(JOB.identifier(), 1, 1, BOOKSTALL);
		Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, PROFESSION,
			new VillagerProfession(Component.translatable("entity.portable_pocket_cabin.book_vendor"),
				poi -> poi.is(JOB), poi -> poi.is(JOB), ImmutableSet.of(), ImmutableSet.of(),
				SoundEvents.VILLAGER_WORK_LIBRARIAN, Int2ObjectMaps.emptyMap()));

		// During world generation the POI index is not ready. Take a single ticket after the entity loads.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof Villager vendor)) return;
			BlockPos pos = vendor.getAttached(UNCLAIMED);
			if (pos == null) return;
			var server = level.getServer();
			server.schedule(new TickTask(server.getTickCount() + 1, () -> {
				if (vendor.isRemoved() || vendor.removeAttached(UNCLAIMED) == null) return;
				if (level.getBlockState(pos).is(BOOKSTALL) && worksAt(vendor, pos)) {
					level.getPoiManager().take(poi -> poi.is(JOB), (poi, candidate) -> pos.equals(candidate), pos, 1);
					vendor.refreshBrain(level);
				}
			}));
		});
		BookOrderMenu.register();
	}

	static void assign(Villager vendor, BlockPos workstation) {
		vendor.setVillagerData(vendor.getVillagerData().withProfession(vendor.registryAccess(), PROFESSION));
		vendor.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(vendor.level().dimension(), workstation.immutable()));
		vendor.setAttached(UNCLAIMED, workstation.immutable());
	}

	static boolean worksAt(Villager vendor, BlockPos pos) {
		return vendor.getVillagerData().profession().is(PROFESSION) && vendor.getBrain().getMemory(MemoryModuleType.JOB_SITE)
			.filter(site -> site.dimension().equals(vendor.level().dimension()) && site.pos().equals(pos)).isPresent();
	}

	static List<Book> preferred(Holder<VillagerType> type) {
		if (type.is(VillagerType.DESERT)) return List.of(Book.ENCHANTING, Book.SMELTING);
		if (type.is(VillagerType.SAVANNA)) return List.of(Book.KITCHEN, Book.LOADOUT);
		if (type.is(VillagerType.TAIGA)) return List.of(Book.ARBORETUM, Book.SMELTING);
		if (type.is(VillagerType.JUNGLE) || type.is(VillagerType.SWAMP)) return List.of(Book.GREENHOUSE);
		return List.of(Book.STORAGE, Book.CRAFTING);
	}

	static Book choose(Holder<VillagerType> type, RandomSource random) {
		var local = preferred(type);
		var pool = random.nextInt(10) < 6 ? local : CATALOGUE.stream().filter(book -> !local.contains(book)).toList();
		return pool.get(random.nextInt(pool.size()));
	}

	/** Vanilla saves, discounts and restocks offers. Keep the specialty even across a novice losing the job. */
	public static void updateTrades(Villager vendor) {
		var data = vendor.getVillagerData();
		if (!data.profession().is(PROFESSION)) return;
		var offers = vendor.getOffers();
		var name = vendor.getAttachedOrCreate(SPECIALTY, () -> choose(data.type(), vendor.getRandom()).name());
		Book specialty = Book.valueOf(name);
		trade(offers, Items.EMERALD, specialty.price, specialty.item, 4, 5);
		trade(offers, Items.PAPER, 24, Items.EMERALD, 16, 2);
		if (data.level() >= 2) {
			trade(offers, Items.BOOK, 4, Items.EMERALD, 12, 10);
			trade(offers, Items.EMERALD, 9, Items.BOOKSHELF, 12, 5);
		}
		if (data.level() >= 3) {
			trade(offers, Items.INK_SAC, 5, Items.EMERALD, 12, 20);
			trade(offers, Items.EMERALD, 4, Items.WRITABLE_BOOK, 12, 10);
		}
	}

	private static void trade(MerchantOffers offers, Item from, int cost, Item to, int stock, int xp) {
		if (offers.stream().noneMatch(o -> o.getBaseCostA().is(from) && o.getResult().is(to)))
			offers.add(new MerchantOffer(new ItemCost(from, cost), new ItemStack(to), stock, xp, .05F));
	}
}
