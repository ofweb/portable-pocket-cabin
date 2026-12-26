package dev.portablepocketcabin;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.chicken.ChickenVariant;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.CowVariant;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.pig.PigVariant;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.DyeColor;

/** Only public model attributes. No entity identities, names, inventories or players. */
sealed interface WindowCreatures {
	record Cattle(Holder<CowVariant> variant) implements WindowCreatures {}
	record Swine(Holder<PigVariant> variant) implements WindowCreatures {}
	record Poultry(Holder<ChickenVariant> variant) implements WindowCreatures {}
	record Fleece(DyeColor color,boolean sheared) implements WindowCreatures {}
	enum Monster implements WindowCreatures { CREEPER, SPIDER, SKELETON, ZOMBIE }

	static WindowCreatures appearance(Mob mob) {
		if (!mob.isAlive() || mob.isInvisible()) return null;
		var type=mob.getType();
		if (type==EntityTypes.COW) return new Cattle(((Cow)mob).getVariant());
		if (type==EntityTypes.PIG) return new Swine(((Pig)mob).getVariant());
		if (type==EntityTypes.CHICKEN) return new Poultry(((Chicken)mob).getVariant());
		if (type==EntityTypes.SHEEP) {
			var sheep=(Sheep)mob;
			return new Fleece(sheep.getColor(),sheep.isSheared());
		}
		if (type==EntityTypes.CREEPER) return Monster.CREEPER;
		if (type==EntityTypes.SPIDER) return Monster.SPIDER;
		if (type==EntityTypes.SKELETON) return Monster.SKELETON;
		if (type==EntityTypes.ZOMBIE) return Monster.ZOMBIE;
		return null;
	}

	default void write(RegistryFriendlyByteBuf b) {
		switch (this) {
			case Cattle c -> { b.writeByte(0); CowVariant.STREAM_CODEC.encode(b,c.variant); }
			case Swine p -> { b.writeByte(1); PigVariant.STREAM_CODEC.encode(b,p.variant); }
			case Poultry c -> { b.writeByte(2); ChickenVariant.STREAM_CODEC.encode(b,c.variant); }
			case Fleece s -> { b.writeByte(3); b.writeEnum(s.color); b.writeBoolean(s.sheared); }
			case Monster m -> { b.writeByte(4); b.writeEnum(m); }
		}
	}

	static WindowCreatures read(RegistryFriendlyByteBuf b) {
		return switch (b.readUnsignedByte()) {
			case 0 -> new Cattle(CowVariant.STREAM_CODEC.decode(b));
			case 1 -> new Swine(PigVariant.STREAM_CODEC.decode(b));
			case 2 -> new Poultry(ChickenVariant.STREAM_CODEC.decode(b));
			case 3 -> new Fleece(b.readEnum(DyeColor.class),b.readBoolean());
			case 4 -> b.readEnum(Monster.class);
			default -> throw new IllegalArgumentException("Invalid window creature");
		};
	}
}
