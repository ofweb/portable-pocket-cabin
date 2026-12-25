package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Kept in the same registry record as stock, so completing work and advancing the queue save together. */
record CabinAutomationState(List<String> unlocked, List<Profile> profiles, List<Job> jobs, Map<Identifier,Integer> reserves, int burnTicks) {
	static final CabinAutomationState EMPTY = new CabinAutomationState(List.of(), List.of(), List.of(), Map.of(),0);
	record Profile(UUID player, boolean enabled, List<ItemStack> slots, List<ItemStack> removed, Set<Integer> ignored) {
		Profile(UUID player, boolean enabled, List<ItemStack> slots, List<ItemStack> removed) {
			this(player,enabled,slots,removed,Set.of());
		}
		static final Codec<Profile> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Profile::player),
			Codec.BOOL.fieldOf("enabled").forGetter(Profile::enabled),
			ItemStack.OPTIONAL_CODEC.listOf(41,41).optionalFieldOf("deposits").forGetter(p -> Optional.of(p.slots())),
			ItemStack.CODEC.listOf().fieldOf("removed").forGetter(Profile::removed),
			Codec.intRange(0,40).listOf().optionalFieldOf("ignored",List.of()).forGetter(p -> p.ignored.stream().sorted().toList())
		// Old "slots" were free previews. They must never be withdrawable or trigger an empty sweep.
		).apply(i,(id,on,paid,recent,skip) -> new Profile(id,on && paid.isPresent(),
			paid.orElseGet(() -> Collections.nCopies(41,ItemStack.EMPTY)),recent,Set.copyOf(skip))));
		Profile {
			ignored = Set.copyOf(ignored);
			slots = slots.stream().map(ItemStack::copy).toList();
			removed = removed.stream().map(ItemStack::copy).toList();
		}
		@Override public List<ItemStack> slots() { return slots.stream().map(ItemStack::copy).toList(); }
		@Override public List<ItemStack> removed() { return removed.stream().map(ItemStack::copy).toList(); }
	}
	record Job(String room, Identifier recipe, Identifier tool, int level, int remaining, int elapsed) {
		static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("room").forGetter(Job::room),
			Identifier.CODEC.fieldOf("recipe").forGetter(Job::recipe),
			Identifier.CODEC.fieldOf("tool").forGetter(Job::tool),
			Codec.intRange(1,255).fieldOf("level").forGetter(Job::level),
			Codec.intRange(1,64).fieldOf("remaining").forGetter(Job::remaining),
			Codec.INT.fieldOf("elapsed").forGetter(Job::elapsed)).apply(i, Job::new));
		Job progress(int count, int ticks) { return new Job(room, recipe, tool, level, count, ticks); }
	}
	static final Codec<CabinAutomationState> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.listOf().fieldOf("unlocked").forGetter(CabinAutomationState::unlocked),
		Profile.CODEC.listOf().fieldOf("profiles").forGetter(CabinAutomationState::profiles),
		Job.CODEC.listOf().fieldOf("jobs").forGetter(CabinAutomationState::jobs),
		Codec.unboundedMap(Identifier.CODEC,Codec.intRange(0,1000000)).fieldOf("reserves").forGetter(CabinAutomationState::reserves),
		Codec.intRange(0,1000000).optionalFieldOf("burn_ticks",0).forGetter(CabinAutomationState::burnTicks)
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
		if (loadoutBookInstalled()) return this;
		var next = new ArrayList<>(unlocked);
		next.add("loadout_book");
		return new CabinAutomationState(next,profiles,jobs,reserves,burnTicks);
	}
	CabinAutomationState fuel(int ticks) { return new CabinAutomationState(unlocked,profiles,jobs,reserves,ticks); }
	CabinAutomationState profiles(List<Profile> next) { return new CabinAutomationState(unlocked,next,jobs,reserves,burnTicks); }
	CabinAutomationState jobs(List<Job> next) { return new CabinAutomationState(unlocked,profiles,next,reserves,burnTicks); }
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
