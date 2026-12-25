package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.EnumSet;
import java.util.List;

public final class BookVendorGameTest {
	@GameTest
	public void biomeWeightsStillAllowEveryBook(GameTestHelper helper) {
		var random = RandomSource.create(8438L);
		for (var type : List.of(VillagerType.DESERT, VillagerType.PLAINS, VillagerType.SNOW, VillagerType.TAIGA,
				VillagerType.SAVANNA, VillagerType.SWAMP, VillagerType.JUNGLE)) {
			var holder = BuiltInRegistries.VILLAGER_TYPE.getOrThrow(type);
			var preferred = BookVendors.preferred(holder);
			var found = EnumSet.noneOf(BookVendors.Book.class);
			int local = 0;
			for (int i = 0; i < 2000; i++) {
				var book = BookVendors.choose(holder, random);
				found.add(book);
				if (preferred.contains(book)) local++;
			}
			helper.assertTrue(local > 1100 && local < 1300 && found.containsAll(BookVendors.CATALOGUE),
				"Every biome offers all eight titles with about 60% local specialties");
		}
		helper.succeed();
	}

	@GameTest
	public void aBookVendorKeepsOneSpecialty(GameTestHelper helper) {
		var level = helper.getLevel();
		var vendor = helper.spawn(EntityTypes.VILLAGER, 1, 1, 1);
		var stall = helper.absolutePos(new BlockPos(1, 1, 2));
		level.setBlockAndUpdate(stall, BookVendors.BOOKSTALL.defaultBlockState());
		BookVendors.assign(vendor, stall);
		helper.assertTrue(vendor.getOffers().size() == 2, "Novice sells the specialty and buys paper");
		var specialty = vendor.getOffers().getFirst().getResult().getItem();
		helper.assertTrue(specialty instanceof CabinBookItem, "The first offer is a cabin book");
		vendor.getOffers().getFirst().increaseUses();
		vendor.restock();
		vendor.setVillagerData(vendor.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.NONE)
			.withType(level.registryAccess(), VillagerType.DESERT));
		BookVendors.assign(vendor, stall);
		vendor.setVillagerData(vendor.getVillagerData().withLevel(5));
		var offers = vendor.getOffers();
		BookVendors.updateTrades(vendor);
		helper.assertTrue(offers.size() == 6 && offers.getFirst().getResult().is(specialty)
			&& offers.stream().filter(o -> o.getResult().getItem() instanceof CabinBookItem).count() == 1,
			"Restock, workstation replacement and leveling neither change nor duplicate the specialty");
		helper.succeed();
	}

	@GameTest
	public void specialOrdersArePersonalDurableAndRedeemableOnce(GameTestHelper helper) {
		var level = helper.getLevel();
		var stall = helper.absolutePos(new BlockPos(1, 1, 2));
		level.setBlockAndUpdate(stall, BookVendors.BOOKSTALL.defaultBlockState());
		var vendor = helper.spawn(EntityTypes.VILLAGER, 1, 1, 1);
		BookVendors.assign(vendor, stall);
		var buyer = helper.makeMockServerPlayerInLevel();
		var other = helper.makeMockServerPlayerInLevel();
		buyer.snapTo(stall.north(), 0, 0);
		var inventory = buyer.getInventory();
		var named = new ItemStack(Items.EMERALD, 64);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
		inventory.setItem(0, named);
		inventory.setItem(1, new ItemStack(Items.EMERALD, 35));
		var menu = new BookOrderMenu(1, inventory, stall);
		helper.assertTrue(!menu.clickMenuButton(buyer, BookOrderMenu.BUY), "No orders from novices");
		vendor.setVillagerData(vendor.getVillagerData().withLevel(4));
		menu = new BookOrderMenu(2, inventory, stall);
		helper.assertTrue(!menu.clickMenuButton(buyer, BookOrderMenu.BUY) && BookOrders.emeralds(buyer) == 35, "Insufficient funds stay put");
		inventory.setItem(2, new ItemStack(Items.EMERALD, 40));
		helper.assertTrue(menu.clickMenuButton(buyer, BookOrderMenu.BUY) && BookOrders.emeralds(buyer) == 39 && named.getCount() == 64,
			"Expert orders cost 36 ordinary emeralds across stacks");
		helper.assertTrue(!menu.clickMenuButton(buyer, BookOrderMenu.BUY) && BookOrders.emeralds(buyer) == 39,
			"No second order at the same vendor");
		var order = BookOrders.pending(buyer).getFirst();
		var codec = BookOrders.Order.CODEC;
		helper.assertTrue(codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, order).getOrThrow()).getOrThrow().equals(order)
			&& order.readyAt() == BookOrders.now(buyer) + 72000L, "Order and deadline round trip");
		helper.assertTrue(!BookOrders.collect(other, order.readyAt()) && !BookOrders.collect(buyer, order.readyAt() - 1), "Personal, no early redemption");
		vendor.discard();
		level.setBlockAndUpdate(stall, Blocks.AIR.defaultBlockState());
		helper.assertTrue(!menu.stillValid(buyer), "Broken stall closes the menu");
		for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.STONE, 64));
		helper.assertTrue(!BookOrders.collect(buyer, order.readyAt()) && BookOrders.pending(buyer).size() == 1, "Full inventory preserves the order");
		inventory.setItem(0, ItemStack.EMPTY);
		helper.assertTrue(BookOrders.collect(buyer, order.readyAt()) && inventory.getItem(0).is(CabinItems.STORAGE_BOOK)
			&& !BookOrders.collect(buyer, order.readyAt()), "Lost receipt and vendor do not prevent single redemption");
		helper.succeed();
	}
}
