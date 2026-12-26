package dev.portablepocketcabin;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.feline.Cat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.IntUnaryOperator;

/** A short history of successful direct feeds and strokes, saved with the physical cat. */
final class CatCareMemory {
	static final int LIMIT = 12;
	private static final AttachmentType<List<UUID>> RECENT = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("cat_care"), UUIDUtil.STRING_CODEC.listOf(0, LIMIT));

	private CatCareMemory() {}

	// Initialise the persistent attachment before any saved entities load.
	static void register() {}

	static List<UUID> recent(Cat cat) {
		return cat.getAttachedOrElse(RECENT, List.of());
	}

	static void remember(Cat cat, CabinRecord home, UUID carer) {
		if (!home.isHousehold(carer)) return;
		var next = new ArrayList<>(recent(cat));
		next.removeIf(id -> !home.isHousehold(id));
		if (next.size() == LIMIT) next.removeFirst();
		next.add(carer);
		cat.setAttached(RECENT, List.copyOf(next));
	}

	/** Everyone starts with four chances. Each recent interaction adds one, independent of time away. */
	static ServerPlayer choose(Cat cat, CabinRecord home, List<ServerPlayer> nearby, IntUnaryOperator draw) {
		var recent = recent(cat);
		ServerPlayer choice = null;
		int total = 0;
		for (var p : nearby) {
			if (!p.isAlive() || p.isSpectator() || !home.isHousehold(p.getUUID())) continue;
			int chances = 4 + Collections.frequency(recent, p.getUUID());
			total += chances;
			if (choice == null || draw.applyAsInt(total) < chances) choice = p;
		}
		return choice;
	}
}
