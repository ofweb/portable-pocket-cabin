package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

/** Repair the actual loadout item on copies inside the existing recoverable entry transaction. */
final class GearRepairs {
	static BlockPos anvil(CabinRecord cabin) {
		return CabinEnchanting.stations(cabin,cabin.upgrades().enchanting().level()).entrySet().stream()
			.filter(e -> e.getValue().is(Blocks.ANVIL)).map(Map.Entry::getKey).findFirst().orElse(null);
	}
	static boolean ready(ServerLevel level, CabinRecord cabin) {
		var pos=anvil(cabin);
		return pos!=null && level.isLoaded(pos) && level.getBlockState(pos).is(BlockTags.ANVIL)
			&& level.players().stream().noneMatch(p -> p.containerMenu instanceof AnvilMenu && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))<=64);
	}
	record Result(CabinStorageState storage,int count) {}
	static Result apply(CabinStorageState storage, List<ItemStack> output, CabinAutomationState.Profile profile, Set<Integer> locked) {
		var state=storage.automation();
		if (!state.unlocked().contains(GearPlans.REPAIR) || !state.policy().gear().repair() || !profile.enabled())
			return new Result(storage,0);
		var deposits=profile.slots();
		int repaired=0;
		for (int i=0;i<41;i++) {
			int threshold=profile.repairs().getOrDefault(i,0);
			if (threshold==0 || locked.contains(i) || profile.ignored().contains(i)) continue;
			var item=output.get(i);
			if (!item.isDamaged() || !CabinLoadouts.matches(deposits.get(i),item)
				|| (long)(item.getMaxDamage()-item.getDamageValue())*100 >= (long)item.getMaxDamage()*threshold) continue;
			int perUnit=Math.max(1,item.getMaxDamage()/4);
			var fixed=item.copy();
			for (var material : storage.stacks()) {
				if (!fixed.isValidRepairItem(material) || ProductionPolicy.special(material)) continue;
				int units=Math.min(Math.ceilDiv(fixed.getDamageValue(),perUnit),CabinAutomation.available(storage,material));
				if (units<=0) continue;
				var transfer=storage.withdraw(material,units);
				storage=transfer.state();
				fixed.setDamageValue(Math.max(0,fixed.getDamageValue()-transfer.moved().getCount()*perUnit));
				if (!fixed.isDamaged()) break;
			}
			if (fixed.getDamageValue()!=item.getDamageValue()) {
				output.set(i,fixed);
				repaired++;
			}
		}
		return new Result(storage,repaired);
	}
}
