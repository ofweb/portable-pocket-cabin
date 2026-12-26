package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import static dev.portablepocketcabin.GrandFireplace.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** One shared stack for both niches. A paid log burns only when the damper is open. */
final class Firewood extends BlockEntity {
	static final int CAPACITY = 8;
	static final int LOG_SECONDS = 1200;
	private ItemStack logs = ItemStack.EMPTY;
	private int seconds;

	Firewood(BlockPos pos, BlockState state) {
		super(FIREWOOD, pos, state);
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.store("logs", ItemStack.OPTIONAL_CODEC, logs);
		out.putInt("seconds", seconds);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		logs = in.read("logs", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		seconds = Math.clamp(in.getIntOr("seconds", 0), 0, LOG_SECONDS);
	}

	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (!logs.isEmpty()) Block.popResource(level, pos, logs.split(logs.getCount()));
	}

	private void message(Player player, String key) {
		if (player instanceof ServerPlayer serverPlayer)
			serverPlayer.sendSystemMessage(Component.translatable("fireplace.portable_pocket_cabin." + key, logs.getCount(), CAPACITY), true);
	}

	void store(ItemStack stack, Player player) {
		if (!stack.getComponentsPatch().isEmpty() || !logs.isEmpty() && !ItemStack.isSameItemSameComponents(logs, stack)) {
			message(player, "matching");
			return;
		}
		if (logs.getCount() < Math.min(CAPACITY, stack.getMaxStackSize())) {
			if (logs.isEmpty()) logs = stack.copyWithCount(1);
			else logs.grow(1);
			stack.consume(1, player);
			updateRacks();
		}
		message(player, "count");
	}

	void retrieve(Player player) {
		if (!logs.isEmpty()) {
			player.getInventory().placeItemBackInInventory(logs.split(1));
			updateRacks();
		}
		message(player, "count");
	}

	private void updateRacks() {
		setChanged();
		var front = getBlockState().getValue(FACING);
		for (var section : Section.values()) {
			if (!section.rack()) continue;
			var pos = section.at(worldPosition, front);
			var part = level.getBlockState(pos);
			if (matches(part, front, section)) {
				boolean visible = logs.getCount() > (section == Section.LEFT ? 0 : CAPACITY / 2);
				level.setBlock(pos, part.setValue(STACKED, visible), Block.UPDATE_CLIENTS);
			}
		}
	}

	void changeFinish() {
		var style = getBlockState().cycle(FINISH);
		var front = style.getValue(FACING);
		level.setBlock(worldPosition, style, Block.UPDATE_CLIENTS);
		for (var section : Section.values()) {
			var pos = section.at(worldPosition, front);
			var part = level.getBlockState(pos);
			if (matches(part, front, section)) level.setBlock(pos, part.setValue(FINISH, style.getValue(FINISH)), Block.UPDATE_CLIENTS);
		}
	}

	void toggleFire() {
		var state = getBlockState();
		level.setBlockAndUpdate(worldPosition, state.cycle(LIT));
		level.playSound(null, worldPosition, state.getValue(LIT) ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.FLINTANDSTEEL_USE,
			SoundSource.BLOCKS, .6F, 1F);
	}

	void toggleStoking(Player player) {
		var state = getBlockState();
		if (!state.getValue(STOKED) && !loadLog()) {
			message(player, "empty");
			return;
		}
		level.setBlockAndUpdate(worldPosition, state.cycle(STOKED).setValue(LIT, true));
		message(player, state.getValue(STOKED) ? "ambient" : "stoked");
	}

	private boolean loadLog() {
		if (seconds > 0) return true;
		if (logs.isEmpty()) return false;
		logs.shrink(1);
		seconds = LOG_SECONDS;
		updateRacks();
		return true;
	}

	void tick(ServerLevel server) {
		if (server.getGameTime() % 20 != 0) return;
		elapseSecond(server);
	}

	void elapseSecond(ServerLevel server) {
		if (server.dimension() == PocketDimension.LEVEL_KEY) {
			var cabin = CabinRegistry.get(server.getServer()).findByCell(PocketDimension.cellIndexAt(worldPosition).orElse(-1L));
			if (cabin.isEmpty() || !CabinSimulation.shouldSimulate(cabin.get()) || CabinCorridors.isPaused(server, worldPosition)) return;
		}
		if (seconds > 0) seconds--;
		if (!loadLog()) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(STOKED, false).setValue(LIT, false));
		setChanged();
	}
}
