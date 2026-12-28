package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;

public final class ProductKnowledgeGameTest {
	@GameTest
	public void playerDepositsRememberOnlySafeProducts(GameTestHelper h) {
		var original = CabinStorageState.EMPTY.reveal().upgrade(1);
		var recent = new ArrayList<ItemStack>();
		var named = new ItemStack(Items.TORCH);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("My torch"));
		var storage = original.receive(named,1,recent).state()
			.receive(new ItemStack(CabinItems.LOADOUT_BOOK),1,recent).state();
		h.assertTrue(storage.count(named)==1 && storage.automation().policy().products().isEmpty(),
			"Keep custom stacks and books without teaching their data");
		var plain = new ItemStack(Items.TORCH);
		h.assertTrue(storage.receive(plain,0,recent).state().automation().policy().products().isEmpty(),
			"A refused deposit cannot teach a product");
		storage = storage.receive(plain,1,recent).state().withdraw(plain,1).state();
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var saved = CabinStorageState.CODEC.encodeStart(ops,storage).getOrThrow();
		var restored = CabinStorageState.CODEC.parse(ops,saved).getOrThrow();
		h.assertTrue(restored.count(plain)==0 && restored.count(named)==1
			&& restored.automation().policy().products().equals(Set.of(ProductionPolicy.id(plain))),
			"Keep only the plain product identity after withdrawal and reload");
		h.assertTrue(restored.automation().policy().recipes().isEmpty() && restored.automation().unlocked().isEmpty()
			&& original.automation().policy().products().isEmpty(),"Templates do not grant recipes, unlocks or shared knowledge");
		h.succeed();
	}

	@GameTest
	public void onlyOwnerActivatesRevealedRoomAutomation(GameTestHelper h) {
		var cabin = new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),688,CabinLifecycle.PACKED);
		var storage = CabinStorageState.EMPTY.reveal().upgrade(1);
		var base = cabin.upgrades().withStorage(storage);
		var books = Map.of("craft",CabinItems.CRAFT_AUTOMATION_BOOK,"smelt",CabinItems.SMELT_AUTOMATION_BOOK,
			"harvest",CabinItems.HARVEST_AUTOMATION_BOOK,"replant",CabinItems.REPLANT_AUTOMATION_BOOK,
			"grove",CabinItems.GROVE_AUTOMATION_BOOK);
		books.forEach((action,item) -> {
			var book = CabinBookItem.from(new ItemStack(item));
			var revealed = book.reveal(base);
			h.assertTrue(book.revealed(revealed) && !book.revealed(base)
				&& !revealed.storage().automation().unlocked().contains(action),"Book only reveals "+action);
			h.assertTrue(book.revealed(base.withStorage(storage.withAutomation(storage.automation().install(action)))),
				"Existing grants still count as installed books");
			h.assertTrue(CabinBookItem.activate(CabinRegistry.copyUpgrades(cabin,revealed),cabin.owner(),action)==null,
				"Activation requires the room");
		});
		var room = base.withCrafting(new CabinCraftingState(true,1));
		var book = CabinBookItem.from(new ItemStack(CabinItems.CRAFT_AUTOMATION_BOOK));
		var ready = CabinRegistry.copyUpgrades(cabin,book.reveal(room));
		h.assertTrue(CabinBookItem.activate(CabinRegistry.copyUpgrades(cabin,room),cabin.owner(),"craft")==null
			&& CabinBookItem.activate(ready,UUID.randomUUID(),"craft")==null,"Require book and owner");
		var activated = CabinBookItem.activate(ready,cabin.owner(),"craft");
		var upgraded = CabinRegistry.copyUpgrades(ready,room.withStorage(storage.withAutomation(activated)));
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored = CabinRecord.CODEC.parse(ops,CabinRecord.CODEC.encodeStart(ops,upgraded).getOrThrow()).getOrThrow();
		var actions = restored.upgrades().storage().automation().unlocked();
		h.assertTrue(actions.contains("craft") && !actions.contains("smelt")
			&& CabinBookItem.activate(restored,cabin.owner(),"craft")==null,"Only the selected action persists, once");
		h.succeed();
	}
}
