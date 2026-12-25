package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** A lounge's list index is its permanent address. Neither removal nor a restart recycles a room. */
final class CabinLoungeData extends SavedData {
	static final int CAPACITY = 8;
	record Member(UUID cabin, String ownerName, int slot) {
		static final Codec<Member> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.STRING_CODEC.fieldOf("cabin").forGetter(Member::cabin),
			Codec.STRING.fieldOf("owner_name").forGetter(Member::ownerName),
			Codec.intRange(0, CAPACITY - 1).fieldOf("slot").forGetter(Member::slot)
		).apply(instance, Member::new));
	}

	record Hall(List<Member> members, Optional<UUID> archivedBy) {
		static final Codec<Hall> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Member.CODEC.listOf().fieldOf("members").forGetter(Hall::members),
			UUIDUtil.STRING_CODEC.optionalFieldOf("archived_by").forGetter(Hall::archivedBy)
		).apply(instance, Hall::new));

		Hall {
			members = List.copyOf(members);
			if (members.isEmpty() != archivedBy.isPresent()
				|| members.stream().map(Member::slot).distinct().count() != members.size()) {
				throw new IllegalArgumentException("Invalid lounge membership");
			}
		}

		Member at(int slot) {
			return members.stream().filter(m -> m.slot() == slot).findFirst().orElse(null);
		}
	}

	// An invite is only good for the specific membership the inviter saw. It expires on restart.
	private record Invitation(UUID guest, Hall snapshot, long deadline) { }
	private final Map<UUID, Invitation> invites = new HashMap<>();
	private final List<Hall> halls = new ArrayList<>();
	private final Map<UUID, Integer> byCabin = new HashMap<>();

	static final Codec<CabinLoungeData> CODEC = Hall.CODEC.listOf().fieldOf("halls").codec()
		.xmap(CabinLoungeData::new, data -> List.copyOf(data.halls));
	private static final SavedDataType<CabinLoungeData> TYPE = new SavedDataType<>(
		PortablePocketCabin.id("lounges"), () -> new CabinLoungeData(List.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	CabinLoungeData(List<Hall> saved) {
		for (Hall hall : saved) {
			for (Member member : hall.members()) {
				if (byCabin.putIfAbsent(member.cabin(), halls.size()) != null)
					throw new IllegalArgumentException("Cabin already has a lounge");
			}
			halls.add(hall);
		}
	}

	static CabinLoungeData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	int address(UUID cabin) { return byCabin.getOrDefault(cabin, -1); }
	Hall hall(long index) { return index >= 0 && index < halls.size() ? halls.get((int) index) : null; }

	boolean invite(UUID host, UUID guest, long time) {
		Hall current = hall(address(host));
		if (host.equals(guest) || byCabin.containsKey(guest) || current != null && current.members().size() == CAPACITY)
			return false;
		invites.entrySet().removeIf(entry -> entry.getValue().deadline() <= time);
		invites.put(host, new Invitation(guest, current, time + 20 * 120));
		return true;
	}

	int accept(UUID host, String hostName, UUID guest, String guestName, long time) {
		int index = address(host);
		Hall current = hall(index);
		Invitation invitation = invites.get(host);
		if (invitation == null || !invitation.guest().equals(guest) || current != invitation.snapshot()
			|| time >= invitation.deadline() || byCabin.containsKey(guest)) return -1;
		invites.remove(host);
		invites.remove(guest);
		if (current == null) {
			index = halls.size();
			if (index > PocketDimension.MAX_CELL_INDEX) return -1;
			halls.add(new Hall(List.of(new Member(host, hostName, 0), new Member(guest, guestName, 1)), Optional.empty()));
			byCabin.put(host, index);
		} else {
			var members = new ArrayList<>(current.members());
			int slot = 0;
			while (current.at(slot) != null) slot++;
			members.add(new Member(guest, guestName, slot));
			halls.set(index, new Hall(members, Optional.empty()));
		}
		byCabin.put(guest, index);
		setDirty();
		return index;
	}

	int leave(UUID cabin) {
		int index = address(cabin);
		if (index < 0) return -1;
		var remaining = hall(index).members().stream().filter(member -> !member.cabin().equals(cabin)).toList();
		halls.set(index, new Hall(remaining, remaining.isEmpty() ? Optional.of(cabin) : Optional.empty()));
		byCabin.remove(cabin);
		invites.remove(cabin);
		setDirty();
		return index;
	}

	boolean restore(int index, UUID cabin, String ownerName) {
		Hall archived = hall(index);
		if (byCabin.containsKey(cabin) || archived == null || !archived.archivedBy().equals(Optional.of(cabin))) return false;
		halls.set(index, new Hall(List.of(new Member(cabin, ownerName, 0)), Optional.empty()));
		byCabin.put(cabin, index);
		invites.remove(cabin);
		setDirty();
		return true;
	}
}
