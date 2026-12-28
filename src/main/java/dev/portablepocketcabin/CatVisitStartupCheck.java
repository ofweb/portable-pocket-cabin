package dev.portablepocketcabin;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;

/** Save a visitor in a host that packs before its next AI tick, then restart without loading that host. */
final class CatVisitStartupCheck {
	private static final UUID ADOPTER = UUID.fromString("12340000-0000-0000-0000-000000000004");
	private static final UUID RELEASER = UUID.fromString("12340000-0000-0000-0000-000000000005");
	private static final UUID ADOPTED = UUID.fromString("12340000-0000-0000-0000-000000000006");
	private static final UUID RELEASED = UUID.fromString("12340000-0000-0000-0000-000000000007");
	private static final UUID OWNER = UUID.fromString("12340000-0000-0000-0000-000000000001");
	private static final UUID GARDENER = UUID.fromString("12340000-0000-0000-0000-000000000003");
	private static final UUID HOST = UUID.fromString("12340000-0000-0000-0000-000000000002");

	static void onServerStarted(MinecraftServer server) {
		String mode = System.getProperty("portable-pocket-cabin.catVisit-test","");
		if (mode.isEmpty()) return;
		int start = server.getTickCount();
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s != server) return;
			int age = s.getTickCount() - start;
			if (mode.equals("seed")) {
				if (age == 10) setup(s);
				if (age == 60) {
					try { seed(s); }
					finally { s.halt(false); }
				}
			} else if (age == 200) {
				try { verify(s); }
				finally { s.halt(false); }
			}
		});
	}

	private static void check(boolean ok,String message) {
		if (!ok) throw new IllegalStateException(message);
	}

	private static void pet(MinecraftServer server,CabinRecord c) {
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		var pet = EntityTypes.CAT.create(server.overworld(),EntitySpawnReason.COMMAND);
		if (c.owner().equals(ADOPTER)) pet.setUUID(ADOPTED);
		if (c.owner().equals(RELEASER)) pet.setUUID(RELEASED);
		pet.snapTo(new BlockPos(0,230,0),0,0);
		server.overworld().getChunkAt(pet.blockPosition());
		pet.setCustomName(Component.literal(c.owner().equals(OWNER) ? "Nutmeg" : "Pepper"));
		pet.setTame(true,true);
		pet.setOwnerReference(EntityReference.of(c.owner()));
		var data = HouseCats.get(server);
		check(server.overworld().addFreshEntity(pet) && data.adopt(level,c,pet),"Adopt");
		var h = data.homes.get(c.uuid());
		data.save(new HouseCats.Home(h.cabin(),h.cat(),h.bed(),true,h.favourite(),h.lastSeen()));
	}

	private static void setup(MinecraftServer server) {
		var home = CabinLoungeStartupCheck.install(server,OWNER,0);
		var host = CabinLoungeStartupCheck.install(server,HOST,60);
		var gardener = CabinArboretumStartupCheck.grow(server,CabinArboretumStartupCheck.deployed(server,GARDENER),1);
		CabinArboretumStartupCheck.deployed(server,ADOPTER);
		CabinArboretumStartupCheck.deployed(server,RELEASER);
		server.overworld().setChunkForced(0,0,true);
		CabinSimulation.sync(server);
		var lounge = CabinLoungeData.get(server);
		check(lounge.invite(home.uuid(),host.uuid(),0) && lounge.accept(home.uuid(),"A",host.uuid(),"B",1)>=0,"Connect");
		pet(server,home);
		pet(server,host);
		pet(server,gardener);
	}

	// Save mismatched halves of each transfer, then let the next server process reconcile them.
	private static void splitSaves(MinecraftServer server) {
		var registry = CabinRegistry.get(server);
		var data = HouseCats.get(server);
		var adopter = registry.findByOwner(ADOPTER).orElseThrow();
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		var centre = PocketDimension.cellCenter(adopter.cellIndex()).above();
		pocket.setBlockAndUpdate(centre,Blocks.STONE.defaultBlockState());
		pet(server,adopter);
		var adopted = data.homeForCat(ADOPTED);
		check(adopted != null && !adopted.bed().equals(centre),"Adoption uses an alternate landing");
		data.remove(adopted);

		var releaser = registry.findByOwner(RELEASER).orElseThrow();
		pet(server,releaser);
		var old = data.homeForCat(RELEASED);
		var outside = server.overworld();
		var dest = new BlockPos(7,230,7);
		outside.setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());
		check(data.release(old,data.active.get(RELEASED).cat,outside,dest),"Release before stale home save");
		data.save(old);
	}

	private static void verifyTransfers(MinecraftServer server) {
		var data = HouseCats.get(server);
		var registry = CabinRegistry.get(server);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		var outside = server.overworld();
		var adopter = registry.findByOwner(ADOPTER).orElseThrow();
		var home = data.homeForCat(ADOPTED);
		check(home != null && home.cabin().equals(adopter.uuid()) && !home.visits()
			&& !home.bed().equals(PocketDimension.cellCenter(adopter.cellIndex()).above())
			&& data.active.containsKey(ADOPTED) && HouseCats.protectedCat(pocket.getEntity(ADOPTED))
			&& outside.getEntity(ADOPTED) == null,"Recover the marked cat at its alternate landing with visits off");
		var releaser = registry.findByOwner(RELEASER).orElseThrow();
		var freed = outside.getEntity(RELEASED);
		check(freed != null && !freed.entityTags().contains(HouseCats.MARK) && pocket.getEntity(RELEASED) == null
			&& data.homeForCat(RELEASED) == null && !data.homes.containsKey(releaser.uuid())
			&& !data.active.containsKey(RELEASED),"Exterior cat clears both stale home indexes");
		outside.setChunkForced(0,0,false);
	}

	private static void seed(MinecraftServer server) {
		var registry = CabinRegistry.get(server);
		var home = registry.findByOwner(OWNER).orElseThrow();
		var host = registry.findByOwner(HOST).orElseThrow();
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		var data = HouseCats.get(server);
		var guest = data.active.get(data.homes.get(home.uuid()).cat());
		check(guest != null && data.active.containsKey(data.homes.get(host.uuid()).cat()),"Both cats loaded");
		check(HouseCats.ready(server,home) && HouseCats.ready(server,host),"Both cabins ready");
		int salmon = CatDiet.serving(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SALMON));
		CatDiet.ate(guest.cat,salmon);
		CatDiet.ate(guest.cat,salmon);
		check(CatDiet.favourite(guest.cat)==salmon && salmon!=0,"Learn favourite before visiting");
		check(guest.visit(home),"Guest starts visiting");
		check(HouseCats.inside(host,guest.cat.blockPosition()),"Guest arrived");
		var h = data.homes.get(host.uuid());
		var privateHost = new HouseCats.Home(h.cabin(),h.cat(),h.bed(),false,h.favourite(),h.lastSeen());
		data.save(privateHost);
		guest.checkVisit();
		check(HouseCats.inside(home,guest.cat.blockPosition()),"Return when host withdraws permission");
		data.save(h);
		check(guest.visit(home),"Visit again after restoring permission");
		var center = PocketDimension.cellCenter(home.cellIndex());
		var original = new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
		for (var p : BlockPos.betweenClosed(center.offset(-3,1,-3),center.offset(3,5,3))) {
			if (!PocketDimension.isWithinUsable(home.cellIndex(),5,p)) continue;
			original.put(p.immutable(),level.getBlockState(p));
			level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
		}
		data.save(privateHost);
		guest.checkVisit();
		check(HouseCats.inside(host,guest.cat.blockPosition()),"Blocked home defers return after permission withdrawal");
		original.forEach(level::setBlockAndUpdate);
		check(guest.home(home),"Clear home is reachable");
		data.save(h);
		check(guest.visit(home),"Repeat visit");
		registry.beginPacking(host.uuid(),HOST);
		registry.finishPacking(host.uuid());
		// Save a second travelling cat in a different dimension, before its next AI tick.
		var gardener = registry.findByOwner(GARDENER).orElseThrow();
		var grove = CabinArboretum.level(server);
		var walker = data.active.get(data.homes.get(gardener.uuid()).cat());
		var path = CabinArboretum.world(gardener,CabinArboretum.ARRIVAL);
		check(walker != null && Livestock.move(walker.cat,grove,path) != null
			&& data.grove.visiting(walker.cat.getUUID()),"Physical cat entered grove");
		for (int i = 0; i < CatCareMemory.LIMIT * 4; i++) CatCareMemory.remember(guest.cat,home,OWNER);
		splitSaves(server);
		server.saveEverything(false,true,false);
		PortablePocketCabin.LOGGER.info("CAT_VISIT_INSTALLATION_TEST_PASSED");
	}

	private static void verify(MinecraftServer server) {
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		var registry = CabinRegistry.get(server);
		var home = registry.findByOwner(OWNER).orElseThrow();
		var host = registry.findByOwner(HOST).orElseThrow();
		check(!CabinSimulation.isTicketed(server,host.cellIndex()),"Host remains packed");
		var data = HouseCats.get(server);
		var id = data.homes.get(home.uuid()).cat();
		var cat = level.getEntity(id);
		check(cat != null && cat.getName().getString().equals("Nutmeg") && HouseCats.inside(home,cat.blockPosition()),
			"Original visiting cat returns to its own cabin");
		check(!CatVisits.get(server).pending(id) && data.active.containsKey(id),"Home AI restored and visit cleared");
		check(CatDiet.name(CatDiet.favourite(data.active.get(id).cat)).equals("salmon"),"Remember favourite after restart");
		check(!level.isLoaded(PocketDimension.cellCenter(host.cellIndex())),"Host chunk unloads after temporary lookup");
		var gardener = registry.findByOwner(GARDENER).orElseThrow();
		var walker = data.homes.get(gardener.uuid()).cat();
		check(data.active.containsKey(walker) && !data.grove.visiting(walker)
			&& CabinArboretum.level(server).getEntity(walker) == null
			&& HouseCats.inside(gardener,data.active.get(walker).cat.blockPosition()),"Grove cat returns on restart");
		check(CatCareMemory.recent(data.active.get(id).cat).equals(java.util.Collections.nCopies(CatCareMemory.LIMIT,OWNER)),
			"Bounded care history survives visiting and restart");
		verifyTransfers(server);
		PortablePocketCabin.LOGGER.info("CAT_VISIT_RECOVERY_TEST_PASSED");
	}
}
