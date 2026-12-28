package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Kept in the same registry record as stock, so completing work and advancing the queue save together. */
record CabinAutomationState(List<String> unlocked, List<Profile> profiles, List<Job> jobs, Map<Identifier,Integer> reserves, int burnTicks, ProductionPolicy policy, Optional<CraftReservation> craft) {
	CabinAutomationState(List<String> unlocked,List<Profile> profiles,List<Job> jobs,Map<Identifier,Integer> reserves,int burnTicks,ProductionPolicy policy) {
		this(unlocked,profiles,jobs,reserves,burnTicks,policy,Optional.empty());
	}
	CabinAutomationState craft(Optional<CraftReservation> hold) {
		return new CabinAutomationState(unlocked,profiles,jobs,reserves,burnTicks,policy,hold);
	}
	CabinAutomationState(List<String> unlocked,List<Profile> profiles,List<Job> jobs,Map<Identifier,Integer> reserves,int burnTicks) {
		this(unlocked,profiles,jobs,reserves,burnTicks,ProductionPolicy.EMPTY);
	}
	static final CabinAutomationState EMPTY = new CabinAutomationState(List.of(), List.of(), List.of(), Map.of(),0);
	record Profile(UUID player, boolean enabled, List<ItemStack> slots, List<ItemStack> removed, Set<Integer> ignored, Map<Integer,Integer> repairs) {
		Profile(UUID player, boolean enabled, List<ItemStack> slots, List<ItemStack> removed, Set<Integer> ignored) {
			this(player,enabled,slots,removed,ignored,Map.of());
		}
		Profile(UUID player, boolean enabled, List<ItemStack> slots, List<ItemStack> removed) {
			this(player,enabled,slots,removed,Set.of());
		}
		private static final Codec<Integer> SLOT=Codec.STRING.comapFlatMap(text -> {
			try {
				int i=Integer.parseInt(text);
				if (i>=0 && i<41) return com.mojang.serialization.DataResult.success(i);
			} catch (NumberFormatException ignored) { }
			return com.mojang.serialization.DataResult.error(() -> "Invalid loadout slot "+text);
		},Object::toString);
		static final Codec<Profile> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Profile::player),
			Codec.BOOL.fieldOf("enabled").forGetter(Profile::enabled),
			ItemStack.OPTIONAL_CODEC.listOf(41,41).optionalFieldOf("deposits").forGetter(p -> Optional.of(p.slots())),
			ItemStack.CODEC.listOf().fieldOf("removed").forGetter(Profile::removed),
			Codec.intRange(0,40).listOf().optionalFieldOf("ignored",List.of()).forGetter(p -> p.ignored.stream().sorted().toList()),
			Codec.unboundedMap(SLOT, Codec.intRange(1,100))
				.optionalFieldOf("repairs",Map.of()).forGetter(Profile::repairs)
		// Old "slots" were free previews. They must never be withdrawable or trigger an empty sweep.
		).apply(i,(id,on,paid,recent,skip,repairs) -> new Profile(id,on && paid.isPresent(),
			paid.orElseGet(() -> Collections.nCopies(41,ItemStack.EMPTY)),recent,Set.copyOf(skip),repairs)));
		Profile {
			ignored = Set.copyOf(ignored);
			repairs = Map.copyOf(repairs);
			slots = slots.stream().map(ItemStack::copy).toList();
			removed = removed.stream().map(ItemStack::copy).toList();
		}
		@Override public List<ItemStack> slots() { return slots.stream().map(ItemStack::copy).toList(); }
		@Override public List<ItemStack> removed() { return removed.stream().map(ItemStack::copy).toList(); }
	}
	record Job(String room, Identifier recipe, Identifier tool, int level, int remaining, int elapsed, boolean stock, Identifier step, Optional<UUID> batch) {
		Job(String room,Identifier recipe,Identifier tool,int level,int remaining,int elapsed,boolean stock,Identifier step) {
			this(room,recipe,tool,level,remaining,elapsed,stock,step,Optional.empty());
		}
		Job firing(Identifier id,int ticks,UUID token) {
			return new Job(room,recipe,tool,level,remaining,ticks,stock,id,Optional.of(token));
		}
		Job(String room,Identifier recipe,Identifier tool,int level,int remaining,int elapsed) {
			this(room,recipe,tool,level,remaining,elapsed,false,recipe);
		}
		static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("room").forGetter(Job::room),
			Identifier.CODEC.fieldOf("recipe").forGetter(Job::recipe),
			Identifier.CODEC.fieldOf("tool").forGetter(Job::tool),
			Codec.intRange(1,255).fieldOf("level").forGetter(Job::level),
			Codec.intRange(1,1000000).fieldOf("remaining").forGetter(Job::remaining),
			Codec.INT.fieldOf("elapsed").forGetter(Job::elapsed),
			Codec.BOOL.optionalFieldOf("stock",false).forGetter(Job::stock),
			Identifier.CODEC.optionalFieldOf("step").forGetter(j -> Optional.of(j.step)),
			UUIDUtil.STRING_CODEC.optionalFieldOf("batch").forGetter(Job::batch)
		).apply(i,(room,id,tool,level,n,time,stock,step,batch) -> new Job(room,id,tool,level,n,time,stock,step.orElse(id),batch)));
		Job step(Identifier id, int ticks) { return new Job(room,recipe,tool,level,remaining,ticks,stock,id); }
		Job progress(int count, int ticks) { return new Job(room, recipe, tool, level, count, ticks, stock, recipe); }
	}
	static final Codec<CabinAutomationState> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.listOf().fieldOf("unlocked").forGetter(CabinAutomationState::unlocked),
		Profile.CODEC.listOf().fieldOf("profiles").forGetter(CabinAutomationState::profiles),
		Job.CODEC.listOf().fieldOf("jobs").forGetter(CabinAutomationState::jobs),
		Codec.unboundedMap(Identifier.CODEC,Codec.intRange(0,1000000)).fieldOf("reserves").forGetter(CabinAutomationState::reserves),
		Codec.intRange(0,1000000).optionalFieldOf("burn_ticks",0).forGetter(CabinAutomationState::burnTicks),
		ProductionPolicy.CODEC.optionalFieldOf("production",ProductionPolicy.EMPTY).forGetter(CabinAutomationState::policy),
		CraftReservation.CODEC.optionalFieldOf("craft_hold").forGetter(CabinAutomationState::craft)
	).apply(i, CabinAutomationState::new));

	CabinAutomationState {
		unlocked = List.copyOf(unlocked);
		profiles = List.copyOf(profiles);
		jobs = List.copyOf(jobs);
		reserves = Map.copyOf(reserves);
	}
	// Distinct from the experimental "loadout" command unlock on older worlds.
	boolean loadoutBookInstalled() { return unlocked.contains("loadout_book"); }
	CabinAutomationState installLoadoutBook() {
		return install("loadout_book");
	}
	CabinAutomationState install(String room) {
		if (unlocked.contains(room)) return this;
		var next = new ArrayList<>(unlocked);
		next.add(room);
		return new CabinAutomationState(next,profiles,jobs,reserves,burnTicks,policy,craft);
	}
	CabinAutomationState policy(ProductionPolicy next) { return new CabinAutomationState(unlocked,profiles,jobs,reserves,burnTicks,next,craft); }
	CabinAutomationState reserves(Map<Identifier,Integer> next) { return new CabinAutomationState(unlocked,profiles,jobs,next,burnTicks,policy,craft); }
	CabinAutomationState profiles(List<Profile> next) { return new CabinAutomationState(unlocked,next,jobs,reserves,burnTicks,policy,craft); }
	CabinAutomationState jobs(List<Job> next) { return new CabinAutomationState(unlocked,profiles,next,reserves,burnTicks,policy,craft); }
	Profile profile(UUID id) {
		return profiles.stream().filter(p -> p.player.equals(id)).findFirst()
			.orElseGet(() -> new Profile(id,false,Collections.nCopies(41,ItemStack.EMPTY),List.of()));
	}
	CabinAutomationState save(Profile profile) {
		var list = new ArrayList<>(forget(profile.player).profiles);
		list.add(profile);
		return profiles(list);
	}
	CabinAutomationState revoke(UUID player) {
		var old = profile(player);
		if (old.slots.stream().allMatch(ItemStack::isEmpty)) return forget(player);
		return save(new Profile(player,false,old.slots,List.of(),Set.of()));
	}
	CabinAutomationState forget(UUID player) { return profiles(profiles.stream().filter(r -> !r.player.equals(player)).toList()); }
}
