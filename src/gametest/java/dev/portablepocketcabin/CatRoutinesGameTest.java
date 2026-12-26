package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

public final class CatRoutinesGameTest {
	@GameTest public void recurringActivities(GameTestHelper h) {
		var level = h.getLevel();
		var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
		var spot = new BlockPos(4,70,2);
		CatRoutines.observe(cat,false,spot,23900);
		CatRoutines.observe(cat,false,spot,24100);
		CatRoutines.observe(cat,false,spot,24300);
		var first = CatRoutines.history(cat).getFirst();
		h.assertTrue(first.confidence()==1 && !first.expected(47700),"One meal across dawn cannot establish a habit");
		CatRoutines.observe(cat,true,spot,47800);
		CatRoutines.observe(cat,false,spot,48100);
		CatRoutines.observe(cat,false,spot,71900);
		var supper = CatRoutines.history(cat).getLast();
		h.assertTrue(supper.confidence()==3 && !supper.cooking() && supper.expected(95600)
			&& !supper.expected(95000) && !supper.expected(95950),"Expect the next meal shortly beforehand only");
		h.assertTrue(!CatRoutines.history(cat).getFirst().expected(95500),"Cooking is a separate habit");
		CatRoutines.observe(cat,false,spot,96100);
		supper = CatRoutines.history(cat).getLast();
		h.assertTrue(supper.expected(119900),"Anticipation crosses dawn");
		CatRoutines.attempted(cat,supper,119900);
		var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
		cat.saveWithoutId(output);
		var restored = EntityTypes.CAT.create(level,EntitySpawnReason.LOAD);
		restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),output.buildResult()));
		var saved = CatRoutines.history(restored).getLast();
		h.assertTrue(!saved.expected(119950) && saved.expected(239900),"Cooldown survives reload and time away does not cost votes");
		CatRoutines.attempted(restored,saved,239900);
		h.assertTrue(!CatRoutines.history(restored).getLast().expected(263900),"Unconfirmed expectations fade");
		for (int i=0; i<10; i++) CatRoutines.observe(restored,true,spot.east(i),300000);
		h.assertTrue(CatRoutines.history(restored).size()==6,"Keep a bounded history");
		h.succeed();
	}
}
