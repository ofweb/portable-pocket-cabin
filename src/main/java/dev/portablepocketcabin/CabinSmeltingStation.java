package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FuelValues;
import java.util.*;
import java.util.function.Predicate;

/**
 * The smelting room's stations (B-0040): vanilla furnaces and blast furnaces with a recipe panel. Choosing a recipe
 * fills the input with up to a stack and an empty fuel slot with enough fuel for it, from installed storage first,
 * then the inventory. Output that a shift-click cannot fit in the inventory goes to storage. Transfers that touch
 * storage commit through the kitchen's receipts (ADR-0012).
 */
public final class CabinSmeltingStation {
	static final int INPUT = 0, FUEL = 1, RESULT = 2;
	private static final Map<AbstractContainerMenu, CabinSmeltingStation> OPEN = new IdentityHashMap<>();
	private final ServerPlayer player;
	private final UUID cabinId;
	private final BlockPos position;
	private final AbstractFurnaceMenu menu;
	private List<RecipeHolder<? extends AbstractCookingRecipe>> choices = List.of();
	private RecipeHolder<? extends AbstractCookingRecipe> selected;

	private CabinSmeltingStation(ServerPlayer player, CabinRecord cabin, BlockPos position, AbstractFurnaceMenu menu) {
		this.player = player; this.cabinId = cabin.uuid(); this.position = position.immutable(); this.menu = menu;
	}

	static boolean occupied(BlockPos pos) {
		return OPEN.values().stream().anyMatch(s -> s.position.equals(pos) && s.player.containerMenu == s.menu);
	}

	static InteractionResult open(ServerPlayer player, CabinRecord cabin, BlockPos pos) {
		if (!CabinStorage.mayUse(cabin, player.getUUID())) return InteractionResult.FAIL;
		if (!(player.level().getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)) return InteractionResult.FAIL;
		if (player.openMenu(furnace).isEmpty() || !(player.containerMenu instanceof AbstractFurnaceMenu menu)) return InteractionResult.FAIL;
		var station = new CabinSmeltingStation(player, cabin, pos, menu);
		OPEN.put(menu, station);
		station.sendChoices();
		return InteractionResult.SUCCESS_SERVER;
	}

	private CabinRecord cabin() { return CabinRegistry.get(player.level().getServer()).find(cabinId).orElse(null); }

	private AbstractFurnaceBlockEntity furnace() {
		return player.level().getBlockEntity(position) instanceof AbstractFurnaceBlockEntity furnace ? furnace : null;
	}

	private RecipeType<? extends AbstractCookingRecipe> type() {
		return player.level().getBlockState(position).is(Blocks.BLAST_FURNACE) ? RecipeType.BLASTING : RecipeType.SMELTING;
	}

	private boolean valid() {
		var cabin = cabin();
		if (cabin == null || !CabinStorage.mayUse(cabin, player.getUUID()) || cabin.upgrades().operationInProgress()
			|| !player.level().dimension().equals(PocketDimension.LEVEL_KEY)) return false;
		var station = CabinSmelting.stations(cabin, cabin.upgrades().smelting().level()).get(position);
		return station != null && player.level().getBlockState(position).getBlock() == station.getBlock()
			&& CabinSmelting.contains(cabin, player.blockPosition())
			&& player.distanceToSqr(position.getX() + .5, position.getY() + .5, position.getZ() + .5) <= 64;
	}

	/** A planned fill: the furnace's slots, the inventory and storage after it, and what storage gave and took. */
	record Plan(List<ItemStack> furnace, List<ItemStack> inventory, CabinStorageState storage,
		List<ItemStack> withdrawn, List<ItemStack> deposited) { }

	/**
	 * Plans filling a furnace for a recipe: other input moves to the inventory, then storage; the input slot gets as
	 * much of one matching ordinary item as fits; an empty fuel slot gets enough of the longest-burning ordinary fuel.
	 * Storage comes before the inventory each time. {@code storage} is null when the cabin has none. Empty when the
	 * displaced input cannot fit or there is nothing to fill.
	 */
	static Optional<Plan> plan(Predicate<ItemStack> input, int cookTime, List<ItemStack> furnace, List<ItemStack> inventory,
		CabinStorageState storage, FuelValues fuels, boolean blasting) {
		var slots = new ArrayList<>(furnace.stream().map(ItemStack::copy).toList());
		var items = new ArrayList<>(inventory.stream().map(ItemStack::copy).toList());
		var main = items.subList(0, Math.min(36, items.size()));
		var withdrawn = new ArrayList<ItemStack>();
		var deposited = new ArrayList<ItemStack>();
		CabinStorageState stored = storage;
		// Input of another kind makes way: to the inventory first, then storage.
		ItemStack current = slots.get(INPUT);
		if (!current.isEmpty() && !input.test(current)) {
			ItemStack rest = CabinKitchenStorage.insert(main, current);
			if (!rest.isEmpty() && stored != null) {
				var transfer = stored.deposit(rest, rest.getCount());
				stored = transfer.state();
				if (!transfer.moved().isEmpty()) deposited.add(transfer.moved());
				rest = rest.copyWithCount(rest.getCount() - transfer.moved().getCount());
			}
			if (!rest.isEmpty()) return Optional.empty();
			slots.set(INPUT, ItemStack.EMPTY);
		}
		// The kind to smelt: what is already in, or the first ordinary match in storage, then the inventory.
		ItemStack kind = slots.get(INPUT).isEmpty() ? null : slots.get(INPUT);
		if (kind == null && stored != null)
			kind = stored.stacks().stream().filter(stack -> input.test(stack) && CabinStation.ordinary(stack)).findFirst().orElse(null);
		if (kind == null) kind = main.stream().filter(stack -> input.test(stack) && CabinStation.ordinary(stack)).findFirst().orElse(null);
		if (kind == null || !CabinStation.ordinary(kind)) return Optional.empty();
		ItemStack want = kind.copyWithCount(1);
		int room = want.getMaxStackSize() - slots.get(INPUT).getCount();
		int added = 0;
		if (room > 0 && stored != null) {
			var transfer = stored.withdraw(want, room);
			stored = transfer.state();
			if (!transfer.moved().isEmpty()) { withdrawn.add(transfer.moved()); added += transfer.moved().getCount(); }
		}
		for (ItemStack stack : main) {
			if (added >= room) break;
			if (!ItemStack.isSameItemSameComponents(stack, want)) continue;
			int take = Math.min(room - added, stack.getCount());
			stack.shrink(take);
			added += take;
		}
		int total = slots.get(INPUT).getCount() + added;
		slots.set(INPUT, want.copyWithCount(total));
		// Fuel for the batch, only into an empty fuel slot: the fuel that burns longest per item, storage first on a tie.
		if (slots.get(FUEL).isEmpty() && total > 0) {
			ItemStack fuel = null;
			int best = 0;
			var candidates = new ArrayList<ItemStack>();
			if (stored != null) candidates.addAll(stored.stacks());
			candidates.addAll(main);
			for (ItemStack stack : candidates) {
				if (!CabinStation.ordinary(stack) || ItemStack.isSameItemSameComponents(stack, want)) continue;
				// Vanilla blast furnaces halve the burn duration of each fuel item.
				int burn = fuels.burnDuration(stack) / (blasting ? 2 : 1);
				if (burn > best) { best = burn; fuel = stack.copyWithCount(1); }
			}
			if (fuel != null) {
				int needed = Math.min(fuel.getMaxStackSize(), Math.max(1, (int) Math.ceil((double) total * cookTime / best)));
				int got = 0;
				if (stored != null) {
					var transfer = stored.withdraw(fuel, needed);
					stored = transfer.state();
					if (!transfer.moved().isEmpty()) { withdrawn.add(transfer.moved()); got += transfer.moved().getCount(); }
				}
				for (ItemStack stack : main) {
					if (got >= needed) break;
					if (!ItemStack.isSameItemSameComponents(stack, fuel)) continue;
					int take = Math.min(needed - got, stack.getCount());
					stack.shrink(take);
					got += take;
				}
				if (got > 0) slots.set(FUEL, fuel.copyWithCount(got));
			} else if (stored != null) {
				var lava = new ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET);
				var paid = fuels.burnDuration(lava) > 0 ? LiquidStorage.supply(stored, lava) : null;
				if (paid != null) {
					stored = paid;
					withdrawn.add(lava);
					slots.set(FUEL, lava);
				}
			}
		}
		return Optional.of(new Plan(List.copyOf(slots), List.copyOf(items), stored, List.copyOf(withdrawn), List.copyOf(deposited)));
	}

	/** Fills the furnace for the chosen recipe, through a receipt when storage is involved. */
	private void fill(RecipeHolder<? extends AbstractCookingRecipe> recipe) {
		if (!valid()) return;
		var cabin = cabin();
		var furnace = furnace();
		if (furnace == null) return;
		boolean withStorage = cabin.upgrades().storage().level() > 0;
		if (withStorage && cabin.upgrades().kitchen().pendingFor(player.getUUID()).isPresent()) return;
		var inventory = new ArrayList<ItemStack>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) inventory.add(player.getInventory().getItem(slot).copy());
		var station = (ReceiptStation) furnace;
		var plan = plan(recipe.value().input(), recipe.value().cookingTime(), station.receiptContents(), inventory,
			withStorage ? cabin.upgrades().storage() : null, player.level().fuelValues(), type() == RecipeType.BLASTING).orElse(null);
		if (plan == null) return;
		if (withStorage) {
			CabinKitchenStorage.commit(player, cabin, List.of(new CabinKitchenStorage.StationAfter(station, plan.furnace())),
				plan.inventory(), plan.storage(), plan.withdrawn(), plan.deposited());
		} else {
			for (int slot = 0; slot < plan.furnace().size(); slot++) furnace.setItem(slot, plan.furnace().get(slot));
			for (int slot = 0; slot < plan.inventory().size(); slot++) player.getInventory().setItem(slot, plan.inventory().get(slot));
			furnace.setChanged();
			player.getInventory().setChanged();
		}
		menu.broadcastChanges();
	}

	/** After a shift-click on the output, what the inventory could not take goes to storage. */
	private void overflow() {
		var cabin = cabin();
		var furnace = furnace();
		if (!valid() || furnace == null || cabin.upgrades().storage().level() == 0
			|| cabin.upgrades().kitchen().pendingFor(player.getUUID()).isPresent()) return;
		var station = (ReceiptStation) furnace;
		var contents = new ArrayList<>(station.receiptContents());
		ItemStack output = contents.get(RESULT);
		if (output.isEmpty()) return;
		var transfer = cabin.upgrades().storage().deposit(output, output.getCount());
		if (transfer.moved().isEmpty()) return;
		contents.set(RESULT, output.copyWithCount(output.getCount() - transfer.moved().getCount()));
		var inventory = new ArrayList<ItemStack>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) inventory.add(player.getInventory().getItem(slot).copy());
		if (CabinKitchenStorage.commit(player, cabin, List.of(new CabinKitchenStorage.StationAfter(station, contents)), inventory,
			transfer.state(), List.of(), List.of(transfer.moved()))) {
			// A full inventory bypasses the vanilla result slot. Partial moves already cleared its recipe ledger.
			furnace.awardUsedRecipesAndPopExperience(player);
			furnace.setChanged();
		}
		menu.broadcastChanges();
	}

	private void sendChoices() {
		if (!valid()) return;
		var cabin = cabin();
		var available = new ArrayList<ItemStack>(cabin.upgrades().storage().stacks());
		for (int slot = 0; slot < 36; slot++) available.add(player.getInventory().getItem(slot));
		var furnace = furnace();
		if (furnace != null) available.add(furnace.getItem(INPUT));
		var result = new ArrayList<RecipeHolder<? extends AbstractCookingRecipe>>();
		for (var holder : player.level().getServer().getRecipeManager().getRecipes())
			if (holder.value() instanceof AbstractCookingRecipe recipe && recipe.getType() == type())
				result.add((RecipeHolder<? extends AbstractCookingRecipe>) holder);
		// What can be smelted now comes first, then the rest, each alphabetically.
		Predicate<RecipeHolder<? extends AbstractCookingRecipe>> ready = holder ->
			available.stream().anyMatch(stack -> holder.value().input().test(stack) && CabinStation.ordinary(stack));
		result.sort(Comparator.comparing((RecipeHolder<? extends AbstractCookingRecipe> holder) -> !ready.test(holder)).thenComparing(this::title));
		choices = List.copyOf(result);
		CabinStationPayload.send(player, menu.containerId, choices.stream().map(holder -> new CabinStationPayload.Entry(title(holder),
			icon(holder), ready.test(holder), holder == selected)).toList());
	}

	private ItemStack icon(RecipeHolder<? extends AbstractCookingRecipe> holder) {
		return holder.value().display().stream().findFirst().map(display -> display.result().resolveForFirstStack(
			SlotDisplayContext.fromLevel(player.level()))).orElse(new ItemStack(Items.FURNACE));
	}

	private String title(RecipeHolder<? extends AbstractCookingRecipe> holder) {
		String result = icon(holder).getHoverName().getString();
		String from = holder.value().input().items().findFirst().map(item -> new ItemStack(item).getHoverName().getString()).orElse("");
		return from.isEmpty() ? result : result + " from " + from;
	}

	// Hooks from the menu mixins.

	public static boolean button(AbstractContainerMenu menu, Player actor, int button) {
		var station = OPEN.get(menu);
		if (station == null || button < 10000) return false;
		if (actor != station.player || !station.valid()) return true;
		int index = button - 10000;
		if (index >= 0 && index < station.choices.size()) {
			station.selected = station.choices.get(index);
			station.fill(station.selected);
			station.sendChoices();
		}
		return true;
	}

	/** The vanilla recipe book's placement on a room furnace fills the same way. */
	public static boolean place(AbstractContainerMenu menu, RecipeHolder<?> recipe) {
		var station = OPEN.get(menu);
		if (station == null) return false;
		if (recipe.value() instanceof AbstractCookingRecipe cooking && cooking.getType() == station.type()) {
			station.selected = (RecipeHolder<? extends AbstractCookingRecipe>) recipe;
			station.fill(station.selected);
			station.sendChoices();
		}
		return true;
	}

	public static boolean beforeClick(AbstractContainerMenu menu, Player actor) {
		var station = OPEN.get(menu);
		return station == null || actor == station.player && station.valid();
	}

	public static void afterClick(AbstractContainerMenu menu, int slot, ContainerInput input) {
		var station = OPEN.get(menu);
		if (station == null) return;
		if (slot == RESULT && input == ContainerInput.QUICK_MOVE) station.overflow();
		station.sendChoices();
	}

	public static void close(AbstractContainerMenu menu) { OPEN.remove(menu); }

	static void register() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (var station : List.copyOf(OPEN.values())) {
				if (station.player.containerMenu != station.menu) OPEN.remove(station.menu);
				else if (!station.valid()) station.player.closeContainer();
			}
		});
	}
}
