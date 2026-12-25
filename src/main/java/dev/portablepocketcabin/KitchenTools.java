package dev.portablepocketcabin;

import net.minecraft.world.item.*;
import static dev.portablepocketcabin.ProductionPolicy.id;

/** Only plain tools, including previously worn ones. No automatic use of named or enchanted tools. */
final class KitchenTools {
	static CabinStorageState use(CabinStorageState storage,Item item,int uses) {
		if (item==null) return storage;
		var key=id(new ItemStack(item));
		var state=storage.automation();
		if (state.policy().locks().containsKey(key)) return null;
		int keep=state.reserves().getOrDefault(key,0);
		for (var stack : storage.stacks()) {
			if (!stack.is(item)) continue;
			var plain=new ItemStack(item);
			if (plain.isDamageableItem()) plain.setDamageValue(stack.getDamageValue());
			if (!ItemStack.isSameItemSameComponents(stack,plain) || keep-- > 0) continue;
			if (!stack.isDamageableItem() || uses==0) return storage;
			int n=Math.min(uses,stack.getMaxDamage()-stack.getDamageValue());
			storage=storage.withdraw(stack,1).state();
			stack.setDamageValue(stack.getDamageValue()+n);
			if (stack.getDamageValue()<stack.getMaxDamage()) storage=RoomJobs.put(storage,stack);
			uses-=n;
			if (uses==0) return storage;
		}
		return null;
	}
}
