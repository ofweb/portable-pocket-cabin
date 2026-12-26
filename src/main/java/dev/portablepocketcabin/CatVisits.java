package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A visitor's last physical chunk is only a lookup hint. Never construct a cat from this record. */
final class CatVisits extends SavedData {
	private static final Codec<CatVisits> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, ChunkPos.CODEC)
		.fieldOf("visitors").codec().xmap(CatVisits::new, data -> data.chunks);
	private static final SavedDataType<CatVisits> TYPE = new SavedDataType<>(PortablePocketCabin.id("cat_visits"),
		() -> new CatVisits(Map.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	// Loading only. A packed host must not start simulating just because a visitor needs to get home.
	private static final TicketType LOOKUP = new TicketType(100, TicketType.FLAG_LOADING);
	private final Map<UUID,ChunkPos> chunks;
	private final Map<UUID,Long> attempted = new HashMap<>();

	private CatVisits(Map<UUID,ChunkPos> saved) {
		chunks = new HashMap<>(saved);
	}

	static CatVisits get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	void track(Cat cat) {
		var chunk = cat.chunkPosition();
		if (!chunk.equals(chunks.put(cat.getUUID(),chunk))) setDirty();
	}

	boolean pending(UUID cat) {
		return chunks.containsKey(cat);
	}

	void clear(UUID cat) {
		if (chunks.remove(cat) != null) setDirty();
		attempted.remove(cat);
	}

	// One automatic lookup per outage. A failed search is retried only on explicit recall or restart.
	boolean lookup(ServerLevel level, UUID cat, boolean recall) {
		var chunk = chunks.get(cat);
		if (chunk == null) return false;
		long now = Livestock.clock(level);
		Long last = attempted.get(cat);
		if (last == null || recall && now - last >= 200) {
			level.getChunkSource().addTicketWithRadius(LOOKUP,chunk,0);
			attempted.put(cat,now);
			return true;
		}
		return now - last < 100;
	}

	void recover(MinecraftServer server, HouseCats data) {
		if (chunks.isEmpty() || server.getTickCount() % 20 != 0) return;
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		if (level == null) return;
		for (var id : java.util.List.copyOf(chunks.keySet())) {
			var h = data.homeForCat(id);
			if (h == null) { clear(id); continue; }
			if (data.active.containsKey(id)) continue;
			var home = CabinRegistry.get(server).find(h.cabin()).orElse(null);
			if (HouseCats.ready(server,home) && level.isLoaded(h.bed())) lookup(level,id,false);
		}
	}
}
