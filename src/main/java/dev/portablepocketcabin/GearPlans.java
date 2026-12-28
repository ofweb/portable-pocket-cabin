package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import java.util.*;
import static dev.portablepocketcabin.CabinAutomationState.Job;

/** A template is a specification. It contains neither a paid item nor a copy of one. */
record GearPlans(int tier, boolean repair, List<Template> templates) {
	static final String ROOM = "equipment", REPAIR = "repair_book";
	static final GearPlans EMPTY = new GearPlans(0,false,List.of());
	static final Codec<GearPlans> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(0,5).fieldOf("tier").forGetter(GearPlans::tier),
		Codec.BOOL.fieldOf("repair").forGetter(GearPlans::repair),
		Template.CODEC.listOf(0,32).fieldOf("templates").forGetter(GearPlans::templates)
	).apply(i,GearPlans::new));

	GearPlans { templates = List.copyOf(templates); }
	int slots() { return tier == 0 ? 0 : 1 << tier; }
	int price(boolean anvil) { return anvil ? 8 : 2 << tier; }
	Template at(int slot) { return templates.stream().filter(t -> t.slot()==slot && slot<slots()).findFirst().orElse(null); }
	Template find(Identifier key) { return templates.stream().filter(t -> t.slot()<slots() && t.key().equals(key)).findFirst().orElse(null); }
	GearPlans replace(int slot,Template template) {
		var list = new ArrayList<>(templates);
		list.removeIf(t -> t.slot()==slot);
		if (template!=null) list.add(template);
		return new GearPlans(tier,repair,list);
	}
	static CabinStorageState save(CabinStorageState storage,GearPlans plans) {
		var state=storage.automation();
		return storage.withAutomation(state.policy(state.policy().gear(plans)));
	}
	// Resolve the slot against the current cabin, never a client preview or a stale template.
	static CabinStorageState request(CabinRecord cabin, UUID actor, int slot, int amount, RegistryAccess access, long now) {
		if (!cabin.owner().equals(actor) || !CabinSimulation.shouldSimulate(cabin) || amount<1 || amount>64
			|| !RoomJobs.installed(cabin,ROOM)) return null;
		var storage=cabin.upgrades().storage();
		var state=storage.automation();
		if (storage.level()==0 || !storage.sessions().isEmpty() || !state.unlocked().contains(ROOM)) return null;
		var template=state.policy().gear().at(slot);
		if (template==null || template.mode()==ProductionPolicy.OFF
			|| template.result(cabin.upgrades().enchanting(),access).isEmpty()
			|| state.jobs().stream().anyMatch(j -> j.recipe().equals(template.key()))) return null;
		var jobs=new ArrayList<>(state.jobs());
		if (jobs.isEmpty()) state=state.policy(state.policy().checked(now));
		jobs.add(template.order(amount,false));
		return storage.withAutomation(state.jobs(jobs));
	}

	static CabinStorageState purchase(CabinStorageState storage,boolean anvil) {
		var state = storage.automation();
		var plans = state.policy().gear();
		if (!state.unlocked().contains(anvil ? REPAIR : ROOM) || (anvil ? plans.repair : plans.tier==5)) return null;
		int cost = plans.price(anvil);
		var item = new ItemStack(anvil ? Items.IRON_INGOT : Items.AMETHYST_SHARD);
		if (CabinAutomation.available(storage,item)<cost) return null;
		return save(storage.withdraw(item,cost).state(),new GearPlans(plans.tier+(anvil ? 0 : 1),anvil || plans.repair,plans.templates));
	}

	record Template(int slot,Identifier base,Map<Identifier,Integer> levels,int mode,int min,int max) {
		static final Codec<Template> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.intRange(0,31).fieldOf("slot").forGetter(Template::slot),
			Identifier.CODEC.fieldOf("base").forGetter(Template::base),
			Codec.unboundedMap(Identifier.CODEC,Codec.intRange(1,255)).fieldOf("levels").forGetter(Template::levels),
			Codec.intRange(0,2).fieldOf("mode").forGetter(Template::mode),
			Codec.intRange(1,64).fieldOf("min").forGetter(Template::min),
			Codec.intRange(1,64).fieldOf("max").forGetter(Template::max)
		).apply(i,Template::new));
		Template { levels = Map.copyOf(levels); }
		Template targets(int value,int low,int high) { return new Template(slot,base,levels,value,low,high); }
		Identifier key() { return PortablePocketCabin.id("equipment/"+slot); }
		Job order(int count,boolean stock) { return new Job(ROOM,key(),base,1,count,0,stock,key()); }
		ItemStack plain() { return BuiltInRegistries.ITEM.getOptional(base).map(ItemStack::new).orElse(ItemStack.EMPTY); }
		int ticks() { return 200 * levels.values().stream().mapToInt(Integer::intValue).sum(); }
		int shards() {
			int n=0, total=0;
			for (int level : levels.values().stream().sorted(Comparator.reverseOrder()).toList())
				total += ++n * level;
			return total;
		}

		// Recheck at execution as a data pack or room change can invalidate a previously valid selection.
		ItemStack result(CabinEnchantingState library, RegistryAccess access) {
			var item = plain();
			if (!item.isDamageableItem() || !CabinEnchantmentLibrary.vanilla(item) || levels.isEmpty()) return ItemStack.EMPTY;
			var registry = access.lookupOrThrow(Registries.ENCHANTMENT);
			for (var e : levels.entrySet().stream().sorted(Map.Entry.<Identifier,Integer>comparingByValue().reversed()).toList()) {
				var holder = registry.get(e.getKey()).orElse(null);
				int level=e.getValue();
				if (holder==null || !e.getKey().getNamespace().equals("minecraft") || level<1 || level>library.limit()
					|| level>library.known().getOrDefault(e.getKey(),0) || level>holder.value().getMaxLevel()
					|| !holder.value().isSupportedItem(item) || CabinEnchantmentLibrary.enchantments(item).keySet().stream()
						.anyMatch(other -> !Enchantment.areCompatible(holder,other))) return ItemStack.EMPTY;
				item.enchant(holder,level);
			}
			return item;
		}
	}
}
