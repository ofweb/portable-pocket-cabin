package dev.portablepocketcabin;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.animal.feline.Cat;

/** Only accepted, empty-handed petting interactions start a gesture. */
record CatStroke(int target, long start, long refreshed) {
	private static final AttachmentType<CatStroke> TYPE = AttachmentRegistry.<CatStroke>builder()
		.syncWith(StreamCodec.composite(ByteBufCodecs.VAR_INT, CatStroke::target,
			ByteBufCodecs.VAR_LONG, CatStroke::start, ByteBufCodecs.VAR_LONG, CatStroke::refreshed,
			CatStroke::new), AttachmentSyncPredicate.all())
		.buildAndRegister(PortablePocketCabin.id("cat_stroke"));

	static void register() {}

	static CatStroke get(Avatar player) { return player.getAttached(TYPE); }

	static void begin(ServerPlayer player, Cat cat, boolean ongoing) {
		if (!player.getMainHandItem().isEmpty()) return;
		var old = get(player);
		long now = player.level().getGameTime();
		long start = ongoing && old != null && old.target == cat.getId() ? old.start : now;
		player.setAttached(TYPE, new CatStroke(cat.getId(), start, now));
	}
}
