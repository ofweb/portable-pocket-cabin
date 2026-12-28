package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;

import java.util.*;

public final class HouseCatGameTest {
	@GameTest public void delayedReleaseCannotClearAReplacement(GameTestHelper h) {
		var old = new HouseCats.Home(UUID.randomUUID(),UUID.randomUUID(),BlockPos.ZERO,false,Optional.empty(),0);
		var replacement = new HouseCats.Home(old.cabin(),UUID.randomUUID(),old.bed(),false,Optional.empty(),0);
		var data = new HouseCats(List.of(old));
		data.remove(old);
		data.save(replacement);
		data.remove(old);
		h.assertTrue(data.homeForCat(old.cat()) == null && replacement.equals(data.homeForCat(replacement.cat()))
			&& replacement.equals(data.homes.get(old.cabin())),"Delayed release must leave the new home and both indexes consistent");
		h.succeed();
	}

	@GameTest public void catMemoryRoundTrip(GameTestHelper h) {
		var bed = new BlockPos(10,65,10);
		var home = new HouseCats.Home(UUID.randomUUID(),UUID.randomUUID(),bed,true,Optional.of(bed.east()),700);
		var data = new HouseCats(List.of(home));
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored = HouseCats.CODEC.parse(ops,HouseCats.CODEC.encodeStart(ops,data).getOrThrow()).getOrThrow();
		h.assertTrue(restored.homes.get(home.cabin()).equals(home),"Cat identity, access and favourite survive saves");
		boolean rejected = false;
		try { restored.save(new HouseCats.Home(UUID.randomUUID(),home.cat(),bed,false,Optional.empty(),1)); }
		catch (IllegalArgumentException ex) { rejected = true; }
		h.assertTrue(rejected,"Cannot assign the same cat to two cabins");
		h.succeed();
	}

}
