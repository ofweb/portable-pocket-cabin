package dev.portablepocketcabin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import java.util.*;

/** One requested vanilla step. Simulate the complete transfer before writing either inventory. */
final class ManualBrewing {
	private CabinStorageState storage;
	private final List<ItemStack> inventory = new ArrayList<>(), withdrawn = new ArrayList<>();
	private final ServerPlayer player;
	private final CabinRecord cabin;
	private final BrewingStandBlockEntity stand;

	ManualBrewing(ServerPlayer player,CabinRecord cabin,BrewingStandBlockEntity stand) {
		this.player = player;
		this.cabin = cabin;
		this.stand = stand;
		storage = cabin.upgrades().storage();
		for (int i=0;i<player.getInventory().getContainerSize();i++) inventory.add(player.getInventory().getItem(i).copy());
	}

	private boolean take(ItemStack sample) {
		for (int i=0;i<36;i++) {
			var held = inventory.get(i);
			if (!ItemStack.isSameItemSameComponents(sample,held)) continue;
			held.shrink(1);
			return true;
		}
		if (BrewingProduction.available(storage,sample)==0) return false;
		var transfer = storage.withdraw(sample,1);
		storage = transfer.state();
		withdrawn.add(transfer.moved());
		return true;
	}

	record Result(boolean ready,String message) {
		Result(String message) { this(false,message); }
	}
	Result fill(BrewingRecipes.Step step,int count,boolean commit) {
		if (stand==null) return new Result("Select an installed stand");
		var work = (BrewingWork)stand;
		if (work.cabinBatch()!=null) return new Result("Automation is using this stand");
		if (work.cabinTime()>0) return new Result("Brewing • " + Math.ceilDiv(work.cabinTime(),20) + "s left");
		if (BrewingProduction.open(player.level(),stand)) return new Result("Stand is in use");
		if (!storage.sessions().isEmpty() || !cabin.upgrades().kitchen().pending().isEmpty()) return new Result("Storage busy");
		var receipt = (ReceiptStation)stand;
		var items = new ArrayList<>(receipt.receiptContents());
		if (!items.get(3).isEmpty()) return new Result("Clear the ingredient slot");
		for (int i=0;i<3;i++) {
			if (!items.get(i).isEmpty()) {
				if (i>=count || !ItemStack.matches(step.input(),items.get(i))) return new Result("Check bottles or choose the next step");
			} else if (i<count) {
				if (!take(step.input()) && !(ItemStack.matches(step.input(),BrewingRecipes.water())
					&& player.level().getBlockState(CabinBrewing.basin(cabin)).is(Blocks.WATER_CAULDRON)
					&& take(new ItemStack(Items.GLASS_BOTTLE)))) return new Result("Need " + step.input().getHoverName().getString());
				items.set(i,step.input().copy());
			}
		}
		if (work.cabinFuel()==0 && items.get(4).isEmpty()) {
			var fuel = new ItemStack(Items.BLAZE_POWDER);
			if (!take(fuel)) return new Result("Need blaze powder fuel");
			items.set(4,fuel);
		}
		if (!take(step.reagent())) return new Result("Need " + step.reagent().getHoverName().getString());
		items.set(3,step.reagent().copy());
		if (commit && !CabinKitchenStorage.commit(player,cabin,List.of(new CabinKitchenStorage.StationAfter(receipt,items)),
			inventory,storage,withdrawn,List.of())) return new Result("Waiting for transfer recovery");
		return new Result(true,"Ready • inventory first, then storage");
	}
}
