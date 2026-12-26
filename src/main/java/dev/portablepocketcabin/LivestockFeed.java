package dev.portablepocketcabin;

import net.minecraft.world.item.*;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

final class LivestockFeed {
	static final Item SCRAPS=Butchery.item("vegetable_scraps",new Item.Properties());
	static final Item SILAGE=Butchery.item("silage",new Item.Properties());
	static final Item HAY=feed("hay_mix"), POULTRY=feed("poultry_mix"), MASH=feed("pig_mash"), RABBIT=feed("rabbit_mix");
	static final Item RICH_HAY=feed("balanced_hay"), RICH_POULTRY=feed("balanced_poultry"),
		RICH_MASH=feed("balanced_mash"), RICH_RABBIT=feed("balanced_rabbit");
	private static Item feed(String id) { return Butchery.item(id,new Item.Properties()); }
	static void register() {
		net.fabricmc.fabric.api.registry.CompostableRegistry.INSTANCE.add(SCRAPS,.3F);
	}
	static List<Item> foods(Kind k) {
		return switch(k) {
			case COW,SHEEP,GOAT -> List.of(RICH_HAY,SILAGE,HAY,Items.WHEAT);
			case DUCK,CHICKEN -> List.of(RICH_POULTRY,POULTRY,Items.WHEAT_SEEDS,Items.BEETROOT_SEEDS,Items.MELON_SEEDS,Items.PUMPKIN_SEEDS);
			case PIG -> List.of(RICH_MASH,MASH,Items.POTATO,Items.CARROT,Items.BEETROOT,SCRAPS);
			case RABBIT -> List.of(RICH_RABBIT,RABBIT,Items.CARROT,Items.DANDELION);
		};
	}
	static int quality(Kind k,Item item) {
		var foods=foods(k);
		if(!foods.contains(item)) return 0;
		if(foods.getFirst()==item) return 30;
		if(item==SILAGE) return 26;
		if(item==SCRAPS) return 12;
		return item==HAY || item==POULTRY || item==MASH || item==RABBIT ? 23:15;
	}
	record Meal(CabinStorageState storage,int quality) {}
	static Meal take(CabinStorageState storage,Kind k) {
		for(var item:foods(k)) {
			var sample=new ItemStack(item);
			if(CabinAutomation.available(storage,sample)>0) return new Meal(storage.withdraw(sample,1).state(),quality(k,item));
		}
		return null;
	}
	/** Pay a 64-point batch atomically. Use hay bales first, then crops and finally loose trimmings. */
	static CabinStorageState compact(CabinStorageState s) {
		int left=64;
		for(var item:List.of(Items.HAY_BLOCK,Items.WHEAT,Items.BEETROOT,Items.CARROT,SCRAPS,Items.SHORT_GRASS)) {
			var sample=new ItemStack(item);
			int units=item==Items.HAY_BLOCK?18:item==SCRAPS || item==Items.SHORT_GRASS?1:2;
			int n=Math.min(left/units,CabinAutomation.available(s,sample));
			if(n==0) continue;
			s=s.withdraw(sample,n).state();
			left-=units*n;
			if(left==0) return s;
		}
		return null;
	}
}
