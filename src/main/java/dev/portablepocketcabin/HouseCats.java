package dev.portablepocketcabin;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** One live vanilla entity per home. Never recreate an unloaded animal from a snapshot. */
public final class HouseCats extends SavedData {
	static final String MARK = "ppc.house_cat";
	record Home(UUID cabin, UUID cat, BlockPos bed, boolean visits, Optional<BlockPos> favourite, long lastSeen) {
		static final Codec<Home> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("cabin").forGetter(Home::cabin),
			UUIDUtil.STRING_CODEC.fieldOf("cat").forGetter(Home::cat),
			BlockPos.CODEC.fieldOf("bed").forGetter(Home::bed),
			Codec.BOOL.fieldOf("visits").forGetter(Home::visits),
			BlockPos.CODEC.optionalFieldOf("favourite").forGetter(Home::favourite),
			Codec.LONG.fieldOf("last_seen").forGetter(Home::lastSeen)
		).apply(i, Home::new));
	}

	static final Codec<HouseCats> CODEC = Home.CODEC.listOf().fieldOf("homes").codec()
		.xmap(HouseCats::new, data -> List.copyOf(data.homes.values()));
	private static final SavedDataType<HouseCats> TYPE = new SavedDataType<>(PortablePocketCabin.id("house_cats"),
		() -> new HouseCats(List.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	final Map<UUID, Home> homes = new HashMap<>();
	private final Map<UUID, UUID> byCat = new HashMap<>();
	final CatGroveVisit grove = new CatGroveVisit();
	final Map<UUID, HouseCatGoal> active = new HashMap<>();

	HouseCats(List<Home> saved) {
		for (var h : saved) {
			if (homes.put(h.cabin, h) != null || byCat.put(h.cat,h.cabin) != null)
				throw new IllegalArgumentException("Duplicate cat or cabin");
		}
	}

	static HouseCats get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	void save(Home h) {
		if (!h.cat.equals(homes.getOrDefault(h.cabin,h).cat) || !h.cabin.equals(byCat.getOrDefault(h.cat,h.cabin)))
			throw new IllegalArgumentException("A cat can only have one home");
		byCat.put(h.cat,h.cabin);
		homes.put(h.cabin,h);
		setDirty();
	}

	Home homeForCat(UUID cat) { return homes.get(byCat.get(cat)); }

	void remove(Home h) {
		if (!homes.remove(h.cabin, h)) return;
		byCat.remove(h.cat, h.cabin);
		active.remove(h.cat);
		setDirty();
	}

	public static boolean protectedCat(Object entity) {
		return entity instanceof Cat cat && (cat.level().dimension() == PocketDimension.LEVEL_KEY || CabinArboretum.isArboretum(cat.level())) && cat.entityTags().contains(MARK);
	}

	static void register() {
		CatFurniture.register();
		CatCareMemory.register();
		CatDiet.register();
		CatSignal.register();
		CatStroke.register();
		CatPlaces.register();
		CatBedtime.register();
		CatRoutines.register();
		// Check visitors before the packing code can remove simulation tickets from the host.
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			var data = get(server);
			for (var goal : List.copyOf(data.active.values())) goal.checkVisit();
			CatVisits.get(server).recover(server,data);
			data.grove.tick(server,data);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity,source,amount) -> !protectedCat(entity));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity,source) -> {
			if (!protectedCat(entity) || !(entity.level() instanceof ServerLevel level)) return;
			// Administrative removal should not leave an owner permanently locked out.
			var data = get(level.getServer());
			var h = data.homes.get(data.byCat.get(entity.getUUID()));
			if (h != null) data.remove(h);
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity,level) -> {
			if (!(entity instanceof Cat cat) || cat.getOwnerReference() == null) return;
			var data = get(level.getServer());
			var h = data.homes.get(data.byCat.get(cat.getUUID()));
			if (level.dimension() != PocketDimension.LEVEL_KEY && !CabinArboretum.isArboretum(level)) {
				// The physical cat made it outside before the saved record was cleared.
				if (h != null || cat.entityTags().contains(MARK)) {
					if (h != null) data.remove(h);
					CatVisits.get(level.getServer()).clear(cat.getUUID());
					cat.removeTag(MARK);
				}
				if (CatSignal.get(cat) != null) CatSignal.clear(cat);
				return;
			}
			if (h == null && !cat.entityTags().contains(MARK)) return;
			var c = CabinRegistry.get(level.getServer()).findByOwner(cat.getOwnerReference().getUUID()).orElse(null);
			if (c == null || h != null && !c.uuid().equals(h.cabin)) return;
			if (h == null) {
				// The entity was saved in the pocket before world data was flushed.
				if (data.homes.containsKey(c.uuid())) return;
				var bed = PocketDimension.cellCenter(c.cellIndex()).above();
				// An interrupted adoption may have used a different landing because the centre was blocked.
				if (level.dimension() == PocketDimension.LEVEL_KEY &&
					PocketDimension.isWithinUsable(c.cellIndex(),c.progression().generalSize(),cat.blockPosition())
					&& safe(level,cat,cat.blockPosition())) bed = cat.blockPosition().immutable();
				h = new Home(c.uuid(),cat.getUUID(),bed,false,Optional.empty(),0);
				data.save(h);
			}
			cat.addTag(MARK);
			CatSignal.show(cat,CatMotion.Action.IDLE,Integer.MAX_VALUE);
			cat.removeAllGoals(g -> true);
			if (CabinArboretum.isArboretum(level)) { data.grove.loaded(cat); return; }
			var goal = new HouseCatGoal(data,level,cat,c.uuid());
			data.active.put(cat.getUUID(),goal);
			cat.getGoalSelector().addGoal(0,goal);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity,level) -> {
			if (entity instanceof Cat cat && CabinArboretum.isArboretum(level)) get(level.getServer()).grove.unloaded(cat);
			if (entity instanceof Cat cat && level.dimension() == PocketDimension.LEVEL_KEY) {
				var visits = CatVisits.get(level.getServer());
				if (visits.pending(cat.getUUID())) visits.track(cat);
				get(level.getServer()).active.remove(cat.getUUID());
			}
		});
		UseEntityCallback.EVENT.register((player,world,hand,entity,hit) -> {
			if (!(player instanceof ServerPlayer p) || !protectedCat(entity)) return InteractionResult.PASS;
			var goal = get(p.level().getServer()).active.get(entity.getUUID());
			if (goal == null || p.isSpectator() || p.distanceToSqr(entity) > 36) return InteractionResult.FAIL;
			return goal.interact(p,player.getItemInHand(hand));
		});
		UseBlockCallback.EVENT.register((player,world,hand,hit) -> {
			if (!(player instanceof ServerPlayer p) || world.dimension() != PocketDimension.LEVEL_KEY || p.isSpectator())
				return InteractionResult.PASS;
			var server = p.level().getServer();
			var data = get(server);
			var own = CabinRegistry.get(server).findByOwner(p.getUUID()).orElse(null);
			var h = own == null ? null : data.homes.get(own.uuid());
			var goal = h == null ? null : data.active.get(h.cat);
			if (goal != null && goal.carried && p.getItemInHand(hand).isEmpty()) {
				var target = hit.getBlockPos().relative(hit.getDirection());
				if (p.distanceToSqr(Vec3.atCenterOf(target)) > 36 || !goal.place(own,target)) {
					Livestock.tell(p,"Choose a clear, dry spot inside your own cabin.");
					return InteractionResult.FAIL;
				}
				return InteractionResult.SUCCESS_SERVER;
			}
			return CatFurniture.use(p,hit.getBlockPos(),p.getItemInHand(hand));
		});
	}

	static LiteralArgumentBuilder<CommandSourceStack> commands() {
		var root = Commands.literal("cat").executes(ctx -> command(ctx.getSource().getPlayerOrException(),"status"));
		for (String action : List.of("adopt","release","recall","sit","roam","visits","private","visit"))
			root.then(Commands.literal(action).executes(ctx -> command(ctx.getSource().getPlayerOrException(),action)));
		return root;
	}

	private static int result(ServerPlayer p,String s,boolean ok) {
		Livestock.tell(p,s);
		return ok ? 1 : 0;
	}

	static int command(ServerPlayer p,String action) {
		var s = p.level().getServer();
		var c = CabinRegistry.get(s).findByOwner(p.getUUID()).orElse(null);
		var level = s.getLevel(PocketDimension.LEVEL_KEY);
		if (p.isSpectator() || c == null || level == null || !ready(s,c))
			return result(p,"Deploy your cabin and finish any upgrades first.",false);
		var data = get(s);
		var h = data.homes.get(c.uuid());
		if (action.equals("adopt")) {
			if (h != null) return result(p,"A cat already lives here.",false);
			var exterior = c.exterior().orElseThrow();
			if (p.level().dimension() != exterior.dimension() || !p.blockPosition().closerThan(exterior.anchor(),9)
				|| !CabinReconciliation.hasValidProjection(s,c)) return result(p,"Stand beside your deployed cabin.",false);
			var cat = p.level().getEntitiesOfClass(Cat.class,p.getBoundingBox().inflate(4),
				a -> a.isAlive() && a.distanceToSqr(p) <= 16 && p.hasLineOfSight(a)).stream()
				.min(Comparator.comparingDouble(a -> p.distanceToSqr(a))).orElse(null);
			if (cat == null) return result(p,"Bring a tamed cat within four blocks.",false);
			if (!cat.isTame() || cat.getOwnerReference() == null) return result(p,"Tame this cat first.",false);
			if (!cat.getOwnerReference().matches(p)) return result(p,"This cat belongs to someone else.",false);
			if (!data.adopt(level,c,cat)) return result(p,"Check the cat is free and the main room has a safe landing.",false);
			return result(p,"Your cat is home. Use /cabin cat for its status.",true);
		}
		if (h == null) return result(p,"Stand outside with your cat and use /cabin cat adopt.",false);
		if (action.equals("private") || action.equals("visits")) {
			boolean visits = action.equals("visits");
			data.save(new Home(h.cabin,h.cat,h.bed,visits,h.favourite,h.lastSeen));
			return result(p,visits ? "Visits enabled with consenting lounge neighbours." : "Visits disabled.",true);
		}
		if (data.grove.visiting(h.cat)) {
			if (action.equals("recall") && (p.level() == level && inside(c,p.blockPosition()) || CabinArboretum.inGrove(p,c)))
				return data.grove.recall(s,h,c) ? result(p,"Your cat is home.",true)
					: result(p,"Clear a safe landing at home. Your cat will retry.",false);
			return result(p,"Your cat is in the arboretum. Use /cabin cat recall to bring it home.",action.equals("status"));
		}
		var goal = data.active.get(h.cat);
		if (goal == null && action.equals("recall") && p.level() == level && inside(c,p.blockPosition())
			&& CatVisits.get(s).lookup(level,h.cat,true))
			return result(p,"Looking for your visiting cat. Keep a landing clear at home.",true);
		if (goal == null) return result(p,"Your cat is not loaded. Try again after entering the cabin.",false);
		if (action.equals("status")) return result(p,goal.description() + (h.visits ? " • Visits on" : " • Private"),true);
		if (p.level() != level || !inside(c,p.blockPosition())) return result(p,"Enter your cabin first.",false);
		if (action.equals("release")) {
			var dest = SafeDestinationResolver.resolveForCabin(p,c).orElse(null);
			if (dest == null || dest.level().dimension() != c.exterior().orElseThrow().dimension()
				|| !CabinReconciliation.hasValidProjection(s,c) || !data.release(h,goal.cat,dest.level(),dest.feet()))
				return result(p,"No safe landing outside. Your cat stays home.",false);
			return result(p,"Your cat is outside again.",true);
		}
		if (action.equals("visit")) {
			boolean ok = goal.visit(c);
			return result(p,ok ? "Off to see a neighbour." : "Both homes need free cats, visits on and a connected lounge.",ok);
		}
		if (!goal.home(c)) return result(p,"Clear a safe landing in your main room.",false);
		goal.cat.setOrderedToSit(action.equals("sit"));
		goal.cat.setInSittingPose(action.equals("sit"));
		return result(p,action.equals("sit") ? "Staying here." : "Free to explore.",true);
	}

	boolean adopt(ServerLevel level,CabinRecord c,Cat cat) {
		if (!ready(level.getServer(),c) || level.dimension() != PocketDimension.LEVEL_KEY || cat.level() == level || !cat.isTame()
			|| cat.getOwnerReference() == null || !cat.getOwnerReference().getUUID().equals(c.owner())
			|| homes.containsKey(c.uuid()) || byCat.containsKey(cat.getUUID()) || cat.isNoAi() || cat.isLeashed()
			|| cat.isVehicle() || cat.isPassenger() || cat.isInLove() || !cat.addTag(MARK)) return false;
		var pos = landing(level,c,cat,PocketDimension.cellCenter(c.cellIndex()).above());
		if (pos == null) { cat.removeTag(MARK); return false; }
		var h = new Home(c.uuid(),cat.getUUID(),pos,false,Optional.empty(),0);
		save(h);
		var moved = (Cat)Livestock.move(cat,level,pos);
		if (moved == null) {
			remove(h);
			cat.removeTag(MARK);
			return false;
		}
		moved.setOrderedToSit(false);
		moved.setInSittingPose(false);
		return true;
	}

	boolean release(Home h,Cat cat,ServerLevel outside,BlockPos pos) {
		if (h == null || !h.equals(homes.get(h.cabin)) || !protectedCat(cat) || !cat.getUUID().equals(h.cat)
			|| outside.dimension() == PocketDimension.LEVEL_KEY || !safe(outside,cat,pos)) return false;
		var moved = (Cat)Livestock.move(cat,outside,pos);
		if (moved == null) return false;
		CatVisits.get(outside.getServer()).clear(h.cat);
		moved.removeTag(MARK);
		CatSignal.clear(moved);
		moved.setLying(false);
		moved.setInSittingPose(true);
		moved.setOrderedToSit(true);
		remove(h);
		return true;
	}

	static boolean ready(MinecraftServer server,CabinRecord c) {
		return c != null && CabinSimulation.shouldSimulate(c) && c.exterior().isPresent() && !CabinCorridors.hasPending(server,c.uuid());
	}

	static boolean inside(CabinRecord c,BlockPos pos) {
		if (AquacultureRoom.inside(c,pos) || LivestockRoom.inside(c,pos) != null) return true;
		int size = c.progression().generalSize();
		if (PocketDimension.isWithinUsable(c.cellIndex(),size,pos)) return true;
		for (var r : c.progression().rooms()) {
			var room = r.space().orElse(null);
			if (room != null && room.contains(c.cellIndex(),pos) && !room.shell(c.cellIndex(),pos)) return true;
		}
		for (var corridor : c.progression().corridors())
			if (CabinCorridorLayout.volume(c.cellIndex(),size,corridor).contains(pos) && !CabinCorridorLayout.isShell(c,pos)) return true;
		return false;
	}

	static BlockPos landing(ServerLevel level,CabinRecord c,Cat cat,BlockPos near) {
		level.getChunkAt(near);
		for (var p : BlockPos.withinManhattan(near,c.progression().generalSize(),2,c.progression().generalSize()))
			if (PocketDimension.isWithinUsable(c.cellIndex(),c.progression().generalSize(),p) && safe(level,cat,p)) return p.immutable();
		return null;
	}

	static boolean safe(ServerLevel level,Cat cat,BlockPos p) {
		if (!level.isLoaded(p) || !level.getWorldBorder().isWithinBounds(p) || !level.getFluidState(p).isEmpty()) return false;
		var floor = level.getBlockState(p.below());
		if (!floor.isFaceSturdy(level,p.below(),net.minecraft.core.Direction.UP) || CatFurniture.hazard(floor)
			|| CatFurniture.hazard(level.getBlockState(p))) return false;
		return level.noCollision(cat,cat.getDimensions(cat.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(p)));
	}
}
