package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.*;
import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.ProductionPolicy.*;

/** Plan a single real recipe at a time. Never debit a simulated input or hand a copy to a block inventory. */
final class ProductionQueue {
	enum Status { READY, RECIPE, LOCKED, STATION, INPUT, FUEL, FULL, CYCLE, PLANT, BUSY }
	record Plan(Status status,ProductionRecipe recipe,BlockPos station,CabinStorageState result,ItemStack missing,FurnaceProduction.Load load) {
		Plan(Status status,ProductionRecipe recipe,BlockPos station,CabinStorageState result,ItemStack missing) {
			this(status,recipe,station,result,missing,null);
		}
		Plan(Status status) { this(status,null,null,null,ItemStack.EMPTY); }
		boolean ready() { return status == Status.READY; }
	}

	static boolean production(String room) { return room.equals("craft") || room.equals("smelt"); }
	static int count(CabinStorageState storage,ItemStack sample) {
		return storage.count(sample);
	}

	private static BlockPos station(ServerLevel level,CabinRecord cabin,ProductionRecipe product) {
		boolean craft = product.room().equals("craft");
		var block = craft ? Blocks.CRAFTING_TABLE : product.recipe() instanceof BlastingRecipe ? Blocks.BLAST_FURNACE : Blocks.FURNACE;
		var stations = craft ? CabinCrafting.stations(cabin,cabin.upgrades().crafting().level())
			: CabinSmelting.stations(cabin,cabin.upgrades().smelting().level());
		BlockPos cold = null;
		for (var pos : stations.keySet()) {
			if (!level.isLoaded(pos) || !level.getBlockState(pos).is(block)) continue;
			if (craft) {
				if (!CabinStation.occupied(pos)) return pos;
				continue;
			}
			if (CabinSmeltingStation.occupied(pos) || !(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)
				|| !furnace.isEmpty()) continue;
			if (level.getBlockState(pos).getValue(BlockStateProperties.LIT)) {
				if (((FurnaceWork)furnace).cabinFinished()) return pos;
			} else if (cold == null) cold = pos;
		}
		return cold;
	}

	static Plan plan(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job) {
		if (job.batch().isPresent()) {
			var furnace = FurnaceProduction.find(level,cabin,job);
			if (furnace == null) return new Plan(Status.STATION);
			var step = ProductionRecipe.lookup(level.getServer(),job.step());
			var output = furnace.getItem(2);
			return new Plan(!output.isEmpty() && RoomJobs.put(storage,output.copy())==null ? Status.FULL : Status.READY,
				step,furnace.getBlockPos(),null,ItemStack.EMPTY);
		}
		var product = ProductionRecipe.lookup(level.getServer(),job.recipe());
		if (product == null || !job.room().equals(product.room())) return new Plan(Status.RECIPE);
		return new ProductionQueue(level,cabin,storage).next(product,new HashSet<>());
	}

	private final ServerLevel level;
	private final CabinRecord cabin;
	private final CabinStorageState storage;
	private final ProductionPolicy policy;
	private final List<ItemStack> available;
	private int budget = 32;

	private ProductionQueue(ServerLevel level,CabinRecord cabin,CabinStorageState storage) {
		this.level = level;
		this.cabin = cabin;
		this.storage = storage;
		this.policy = storage.automation().policy();
		this.available = RoomJobs.pool(storage);
	}

	private Plan next(ProductionRecipe product,Set<Identifier> parents) {
		if (--budget < 0 || parents.size() >= 8 || parents.contains(id(product.result()))) return new Plan(Status.CYCLE);
		var rule = product.rule(policy);
		if (!RoomJobs.installed(cabin,product.room()) || !storage.automation().unlocked().contains(product.room()))
			return new Plan(Status.LOCKED);
		// Old saves may have a finite paid room order from before individual commissioning.
		if (rule == null && parents.isEmpty() && !policy.recipes().containsKey(product.key()))
			rule = new Rule(id(product.result()));
		if (rule == null || rule.mode() == OFF) return new Plan(Status.RECIPE);
		var station = station(level,cabin,product);
		if (station == null) return new Plan(Status.STATION);
		var pool = new ArrayList<>(available);
		pool.removeIf(stack -> parents.contains(id(stack)));
		pool.sort(Comparator.comparing(rule::preferred).reversed());
		var demands = new ArrayList<CookingRecipe.Counted>();
		for (var input : product.inputs()) {
			var restricted = input;
			if (rule.preference() == ONLY) {
				// Restrict only groups with marked alternatives, leaving mandatory ingredients intact.
				var preferences=rule;
				var selected = input.items().map(item -> item.value()).filter(item -> preferences.preferred(new ItemStack(item))).toList();
				if (!selected.isEmpty()) restricted = Ingredient.of(selected.stream());
			}
			demands.add(new CookingRecipe.Counted(restricted,1));
		}
		var paid = RoomJobs.allocate(storage,demands,pool);
		if (paid == null) {
			// Find the first unsatisfied prefix using the same overlap-aware matcher as the final craft.
			for (int n=1; n<=demands.size(); n++) {
				if (CookingAllocation.allocate(demands.subList(0,n),pool).isPresent()) continue;
				var input = demands.get(n-1).ingredient();
				var path = new HashSet<>(parents);
				path.add(id(product.result()));
				var candidates = new ArrayList<ProductionRecipe>();
				for (var entry : policy.recipes().entrySet()) {
					var candidate = entry.getValue();
					if (candidate.mode() == OFF || policy.locks().containsKey(candidate.product())) continue;
					var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(candidate.product()).orElse(null);
					if (item == null || !input.test(new ItemStack(item))) continue;
					var child = ProductionRecipe.lookup(level.getServer(),entry.getKey());
					if (child != null && child.enabled(policy)) candidates.add(child);
				}
				var preferences = rule;
				candidates.sort(Comparator.comparing((ProductionRecipe p) -> preferences.preferred(p.result())).reversed());
				Plan blocked = null;
				for (var child : candidates) {
					var plan = next(child,path);
					if (plan.ready()) return plan;
					if (blocked == null) blocked = plan;
					if (budget <= 0) break;
				}
				if (blocked != null) return blocked;
				var missing = input.items().findFirst().map(item -> new ItemStack(item.value())).orElse(ItemStack.EMPTY);
				return new Plan(Status.INPUT,product,station,null,missing);
			}
			return new Plan(Status.INPUT);
		}
		CabinStorageState result;
		if (product.recipe() instanceof AbstractCookingRecipe furnace) {
			var input = new SingleRecipeInput(paid.choices().getFirst());
			if (!furnace.matches(input,level)) return new Plan(Status.RECIPE);
			return FurnaceProduction.prepare(level,station,product,paid);
		} else result = RoomJobs.craft(level,(CraftingRecipe)product.recipe(),paid);
		return result == null ? new Plan(Status.FULL) : new Plan(Status.READY,product,station,result,ItemStack.EMPTY);
	}

	static CabinStorageState catchUp(ServerLevel level,CabinRecord cabin,long now) {
		var storage = cabin.upgrades().storage();
		var state = storage.automation();
		long last = state.policy().checked();
		// New orders can never inherit time accumulated before they were created.
		if (last < 0 || last > now || state.jobs().isEmpty()) last = now-20;
		// These slices run synchronously. An input/output trial stays valid until any job commits.
		var plans = new HashMap<Identifier,Plan>();
		for (int i=0; i<32 && now-last>=20; i++) {
			var next = advance(level,CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage)),20,plans);
			last += 20;
			if (next == storage || next.automation().jobs().isEmpty() && !KitchenProduction.active(next.automation()) && !BrewingProduction.stock(next.automation())) {
				last = now;
				storage = next;
				break;
			}
			storage = next;
		}
		if (state.jobs().isEmpty() && storage == cabin.upgrades().storage()) return storage;
		var current = storage.automation();
		return storage.withAutomation(current.policy(current.policy().checked(last)));
	}

	private static List<Job> queue(ServerLevel level,CabinRecord cabin,CabinStorageState storage) {
		var state = storage.automation();
		var jobs = new ArrayList<>(state.jobs());
		var policy = state.policy();
		for (var entry : policy.recipes().entrySet()) {
			var rule = entry.getValue();
			if (rule.mode() != STOCK) continue;
			var product = ProductionRecipe.lookup(level.getServer(),entry.getKey());
			if (product == null || !product.enabled(policy)) continue;
			int stock = count(storage,product.result());
			if (stock >= rule.min() || jobs.stream().anyMatch(j -> j.recipe().equals(product.key()))) continue;
			int batches = Math.ceilDiv(rule.max()-stock,product.result().getCount());
			jobs.add(new Job(product.room(),product.key(),Identifier.withDefaultNamespace("air"),1,batches,0,true,product.key()));
		}
		BrewingProduction.restock(level,storage,jobs);
		KitchenProduction.restock(level,storage,jobs);
		GearProduction.restock(level,cabin,storage,jobs);
		jobs.sort(Comparator.comparing((Job job) -> job.batch().isEmpty()).thenComparing(Job::stock));
		return jobs;
	}

	static CabinStorageState advance(ServerLevel level,CabinRecord cabin,int ticks) {
		return advance(level,cabin,ticks,new HashMap<>());
	}

	private static CabinStorageState advance(ServerLevel level,CabinRecord cabin,int ticks,Map<Identifier,Plan> plans) {
		var server = level.getServer();
		var storage = cabin.upgrades().storage();
		var next = new ArrayList<Job>();
		var used = new HashSet<String>();
		for (var job : queue(level,cabin,storage)) {
			var state = storage.automation();
			if (job.room().equals(BrewingPlans.ROOM)) {
				var update = BrewingProduction.advance(level,cabin,storage,job,ticks);
				if (update.storage()!=storage) plans.clear();
				storage = update.storage();
				if (update.job()!=null) next.add(update.job());
				continue;
			}
			if (job.room().equals(KitchenPlans.KITCHEN) || job.room().equals(KitchenPlans.BUTCHERY)) {
				var update=new KitchenProduction(level,cabin,storage).advance(job,true);
				if (update.storage()!=storage) plans.clear();
				storage=update.storage();
				if (update.job()!=null) next.add(update.job());
				continue;
			}
			if (job.room().equals("cook")) continue; // Old command jobs never held inputs.
			if (!RoomJobs.installed(cabin,job.room()) || !state.unlocked().contains(job.room()) || !RoomJobs.valid(server,job)) {
				next.add(job);
				continue;
			}
			if (job.batch().isPresent()) {
				var update = FurnaceProduction.advance(level,cabin,storage,job,ticks);
				storage = update.storage();
				plans.clear();
				job = update.job();
				if (job == null) continue;
				if (!update.completed()) {
					used.add("smelt");
					next.add(job);
					continue;
				}
				state = storage.automation();
				// Refill immediately so a continuous run gets the full burn time.
			}
			boolean equipment = job.room().equals(GearPlans.ROOM);
			var template = equipment ? state.policy().gear().find(job.recipe()) : null;
			if (equipment && job.stock()) {
				if (template==null || template.mode()!=STOCK) continue;
				var output=template.result(cabin.upgrades().enchanting(),level.registryAccess());
				if (output.isEmpty()) { next.add(job); continue; }
				int deficit=template.max()-storage.count(output);
				if (deficit<=0) continue;
				if (deficit!=job.remaining()) job=job.progress(deficit,0).step(job.step(),job.elapsed());
			} else if (job.stock()) {
				var p = ProductionRecipe.lookup(server,job.recipe());
				if (p == null || !p.enabled(state.policy())) continue;
				var rule = p.rule(state.policy());
				int deficit = rule.max()-count(storage,p.result());
				if (rule.mode()!=STOCK || deficit <= 0) continue;
				int remaining = Math.ceilDiv(deficit,p.result().getCount());
				if (remaining != job.remaining()) job = job.progress(remaining,0).step(job.step(),job.elapsed());
			}
			Plan plan = null;
			if (equipment || production(job.room())) {
				plan=plans.get(job.recipe());
				if (plan==null) {
					plan=equipment ? GearProduction.plan(level,cabin,storage,template) : plan(level,cabin,storage,job);
					plans.put(job.recipe(),plan);
				}
			}
			if (plan != null && !plan.ready()) {
				next.add(job);
				continue;
			}
			var action = plan == null || plan.recipe()==null ? job : plan.recipe().job(1);
			if (!used.add(action.room().equals(GearPlans.ROOM) ? "enchant" : action.room())) {
				next.add(job);
				continue;
			}
			int time = action.room().equals(GearPlans.ROOM) ? template.ticks() : RoomJobs.duration(server,action);
			int elapsed = (job.step().equals(action.recipe()) ? job.elapsed() : 0)+ticks;
			if (plan != null && plan.load()!=null) {
				next.add(FurnaceProduction.start(level,plan,job));
				storage = plan.result();
				plans.clear();
				continue;
			}
			if (elapsed < time) {
				next.add(job.step(action.recipe(),elapsed));
				continue;
			}
			var result = plan != null ? plan.result() : RoomJobs.garden(job.room())
				? (GardenJobs.work(server,cabin,job.room()) ? storage : null) : RoomJobs.produce(level,cabin,storage,job);
			if (result == null) next.add(job.step(action.recipe(),time));
			else {
				storage = result;
				plans.clear();
				int left = job.remaining() - (action.recipe().equals(job.recipe()) ? 1 : 0);
				if (left > 0) next.add(job.progress(left,0));
			}
		}
		return next.equals(storage.automation().jobs()) ? storage : storage.withAutomation(storage.automation().jobs(next));
	}
}
