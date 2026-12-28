package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SurvivalBalanceGameTest {
	// Exercise the real funds and purchases without a second copy of the world builder.
	private static final CabinUpgradeService.UpgradeEffect CLEAR = new CabinUpgradeService.UpgradeEffect() {
		public CabinUpgradeService.Outcome validate(CabinRecord c, CabinUpgradeCatalog.Offer offer) {
			return CabinUpgradeService.Outcome.success("Clear");
		}
		public void apply(CabinRecord c, CabinUpgradeState.Installation install) {}
		public void refresh(CabinRecord c) {}
	};

	@GameTest
	public void payForAllExpansionsAndStorageTiers(GameTestHelper h) {
		var registry = new CabinRegistry();
		var owner = UUID.randomUUID();
		var id = registry.create(owner).uuid();
		registry.beginDeployment(id,owner,new CabinExterior(Level.OVERWORLD,new BlockPos(10,100,10),Direction.NORTH));
		registry.markInteriorGenerated(id);
		var cabin = registry.finishDeployment(id);
		var definitions = CabinUpgradeDefinitions.current();
		var world = definitions.resolve(33L);
		var totals = new HashMap<String,Integer>();
		for (int step=1;step<=9;step++) {
			int size=3+2*step;
			var offer=CabinUpgradeCatalog.next(cabin,world,definitions).orElseThrow();
			h.assertTrue(offer.targetSize()==size && !offer.locked(),"Next expansion to "+size);
			cabin=buy(h,registry,cabin,offer,world,totals);
			h.assertTrue(cabin.progression().generalSize()==size,"Installed size "+size);
		}
		h.assertTrue(CabinUpgradeCatalog.next(cabin,world,definitions).isEmpty()
			&& totals.equals(Map.of("oak_planks",252,"amethyst_block",45,"obsidian",108)),
			"Nine expansions end at 21x21 with the documented costs: "+totals);
		totals.clear();
		cabin=registry.updateUpgradeState(id,cabin.upgrades().withStorage(CabinStorageState.EMPTY.reveal()));
		for (int tier=1;tier<=6;tier++) {
			var offer=CabinUpgradeCatalog.offer(cabin,CabinUpgradeState.Target.storage(tier),world,definitions).orElseThrow();
			cabin=buy(h,registry,cabin,offer,world,totals);
			h.assertTrue(cabin.upgrades().storage().capacity()==(54 << (tier-1)),"Storage tier "+tier);
		}
		var last=CabinUpgradeCatalog.offer(cabin,CabinUpgradeState.Target.storage(6),world,definitions).orElseThrow();
		h.assertTrue(last.complete() && last.requirements().isEmpty() && totals.equals(Map.of(
			"chest",2,"iron_ingot",4,"amethyst_block",24,"copper_ingot",128,"redstone",40,
			"ender_pearl",1,"crying_obsidian",1,"quartz",1,"shulker_shell",2)),
			"Storage ends at 1,728 stacks with the documented costs: "+totals);
		h.succeed();
	}

	private static CabinRecord buy(GameTestHelper h, CabinRegistry registry, CabinRecord cabin,
			CabinUpgradeCatalog.Offer offer, WorldAttunement world, Map<String,Integer> totals) {
		var definitions=CabinUpgradeDefinitions.current();
		var id=cabin.uuid();
		var owner=cabin.owner();
		for (var cost:offer.requirements()) {
			var stack=new ItemStack(BuiltInRegistries.ITEM.getOptional(cost.itemId()).orElseThrow(),cost.count()+1);
			var paid=CabinUpgradeService.deposit(registry,id,owner,offer.target(),stack,world,definitions,CLEAR);
			h.assertTrue(paid.success() && stack.getCount()==1,"Leave excess "+cost.itemId()+" with the contributor");
			totals.merge(cost.itemId().getPath(),paid.accepted(),Integer::sum);
		}
		var funded=registry.find(id).orElseThrow();
		long revision=funded.upgrades().fundRevision();
		if (offer.target().equals(CabinUpgradeState.Target.generalSpace(5))) {
			var repriced=new CabinUpgradeDefinitions.Definitions(3,5,definitions.woodPool(),List.of(
				new CabinUpgradeDefinitions.Expansion(5,List.of(new CabinUpgradeDefinitions.Ingredient(null,true,13)))));
			var rejected=CabinUpgradeService.install(registry,id,owner,offer.target(),revision,world,repriced,CLEAR,()->{});
			h.assertTrue(!rejected.success() && !rejected.message().isBlank() && registry.find(id).orElseThrow().equals(funded),
				"Changed requirements must not consume or rewrite an existing fund");
		}
		var result=CabinUpgradeService.install(registry,id,owner,offer.target(),revision,world,definitions,CLEAR,()->{});
		var updated=registry.find(id).orElseThrow();
		h.assertTrue(result.success() && updated.upgrades().fund(offer.target()).isEmpty(),"Install once: "+result.message());
		return updated;
	}

	@GameTest
	public void attunementSamplesEveryAvailableWoodWithoutDuplicateWeight(GameTestHelper h) {
		var definitions=CabinUpgradeDefinitions.current();
		var available=definitions.woodPool().stream().filter(id->CabinMaterialProfiles.woodProfile(id).isPresent()).toList();
		h.assertTrue(available.size()>=10 && available.stream().distinct().count()==available.size(),"One entry per available wood");
		var selections=new HashMap<Identifier,Integer>();
		for (int seed=0;seed<8192;seed++) selections.merge(definitions.resolve(seed).woodProfile(),1,Integer::sum);
		double expected=8192.0/available.size();
		for (var wood:available) {
			int actual=selections.getOrDefault(wood,0);
			h.assertTrue(Math.abs(actual-expected)<expected*0.2,"Unexpected attunement weight for "+wood+": "+actual);
		}
		h.succeed();
	}
}
