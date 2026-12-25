package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Orders live in the player's save with their inventory so payment and delivery share the same save boundary.
 * The paper slip is informational. Orders survive the loss of the slip, the bookstall or the vendor.
 */
final class BookOrders {
	record Order(UUID vendor, BookVendors.Book book, long readyAt) {
		static final Codec<Order> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("vendor").forGetter(Order::vendor),
			Codec.STRING.xmap(BookVendors.Book::valueOf, BookVendors.Book::name).fieldOf("book").forGetter(Order::book),
			Codec.LONG.fieldOf("ready_at").forGetter(Order::readyAt)
		).apply(instance, Order::new));
	}

	private static final AttachmentType<List<Order>> ORDERS = AttachmentRegistry.create(
		PortablePocketCabin.id("book_orders"), builder -> builder.persistent(Order.CODEC.listOf()).copyOnDeath());
	private BookOrders() {}

	static void register() {}
	static List<Order> pending(ServerPlayer player) { return player.getAttachedOrElse(ORDERS, List.of()); }
	static long now(ServerPlayer player) { return player.level().getServer().overworld().getGameTime(); }
	static int emeralds(ServerPlayer player) {
		return player.getInventory().getNonEquipmentItems().stream().filter(BookOrders::payment)
			.mapToInt(ItemStack::getCount).sum();
	}

	private static boolean payment(ItemStack stack) {
		return stack.is(Items.EMERALD) && !stack.has(DataComponents.CUSTOM_NAME) && stack.getComponentsPatch().isEmpty();
	}

	static boolean place(ServerPlayer player, UUID vendor, BookVendors.Book book, boolean master) {
		int due = book.orderCost(master);
		var orders = new ArrayList<>(pending(player));
		if (orders.stream().anyMatch(order -> order.vendor().equals(vendor)) || emeralds(player) < due) return false;
		for (var stack : player.getInventory().getNonEquipmentItems()) {
			if (!payment(stack)) continue;
			int take = Math.min(due, stack.getCount());
			stack.shrink(take);
			due -= take;
			if (due == 0) break;
		}
		int days = master ? 2 : 3;
		var order = new Order(vendor, book, now(player) + days * 24000L);
		orders.add(order);
		orders.sort(Comparator.comparingLong(Order::readyAt));
		player.setAttached(ORDERS, List.copyOf(orders));
		var receipt = new ItemStack(Items.PAPER);
		receipt.set(DataComponents.CUSTOM_NAME, Component.translatable("bookstall.portable_pocket_cabin.receipt"));
		receipt.set(DataComponents.LORE, new ItemLore(List.of(new ItemStack(book.item).getHoverName(),
			Component.translatable("bookstall.portable_pocket_cabin.cost", book.orderCost(master), days),
			Component.translatable("bookstall.portable_pocket_cabin.pickup"))));
		player.getInventory().placeItemBackInInventory(receipt);
		player.getInventory().setChanged();
		return true;
	}

	static boolean collect(ServerPlayer player, long now) {
		var orders = pending(player);
		if (orders.isEmpty() || orders.getFirst().readyAt() > now) return false;
		var book = new ItemStack(orders.getFirst().book().item);
		var main = player.getInventory().getNonEquipmentItems();
		if (main.stream().noneMatch(stack -> stack.isEmpty() ||
				(ItemStack.isSameItemSameComponents(stack, book) && stack.getCount() < stack.getMaxStackSize()))) return false;
		if (!player.getInventory().add(book)) return false;
		if (orders.size() == 1) player.removeAttached(ORDERS);
		else player.setAttached(ORDERS, List.copyOf(orders.subList(1, orders.size())));
		player.getInventory().setChanged();
		return true;
	}
}
