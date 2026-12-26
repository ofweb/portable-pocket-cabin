package dev.portablepocketcabin;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.animal.feline.Cat;

import dev.portablepocketcabin.CatMotion.Action;

/** Transient, sent on transitions and on tracking start. Clients advance the pose locally. */
record CatSignal(Action action, long start, int duration) {
	private static final AttachmentType<CatSignal> KEY = AttachmentRegistry.<CatSignal>builder()
		.syncWith(StreamCodec.composite(
			ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), CatSignal::action,
			ByteBufCodecs.VAR_LONG, CatSignal::start, ByteBufCodecs.VAR_INT, CatSignal::duration,
			CatSignal::new), AttachmentSyncPredicate.all())
		.buildAndRegister(PortablePocketCabin.id("cat_signal"));

	static void register() {}
	static CatSignal get(Cat cat) { return cat.getAttached(KEY); }
	static void clear(Cat cat) { cat.removeAttached(KEY); }

	static void face(Cat cat, BlockPos point) {
		double dx = point.getX()+.5-cat.getX(), dz = point.getZ()+.5-cat.getZ();
		float yaw = (float)Math.toDegrees(Math.atan2(-dx,dz));
		cat.setYRot(yaw);
		cat.setYBodyRot(yaw);
		cat.setYHeadRot(yaw);
		cat.getLookControl().setLookAt(point.getX()+.5,point.getY()+.5,point.getZ()+.5,90,70);
	}

	static void lap(Cat cat, long settled) {
		var last = get(cat);
		if (last == null || last.action != Action.LAP || last.start != settled)
			cat.setAttached(KEY,new CatSignal(Action.LAP,settled,720));
	}

	static void show(Cat cat, Action action, int duration) {
		long now = cat.level().getGameTime();
		var last = get(cat);
		if (last == null || last.action != action || now - last.start >= last.duration)
			cat.setAttached(KEY, new CatSignal(action, now, duration));
	}
}
