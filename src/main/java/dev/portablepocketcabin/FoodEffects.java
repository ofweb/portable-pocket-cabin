package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

import static dev.portablepocketcabin.FoodFamily.*;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;
import static net.minecraft.world.entity.ai.attributes.Attributes.*;

/** Food contributes a single removable modifier per attribute. No vanilla effects are replaced. */
public final class FoodEffects {
	private static final AttachmentType<Float> CHOCOLATE_LEFT = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("food_absorption"), Codec.FLOAT);
	private static final AttachmentType<Float> VISION = AttachmentRegistry.<Float>builder()
		.syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.targetOnly())
		.buildAndRegister(PortablePocketCabin.id("food_vision"));

	static void register() {
		// Initialize the synchronized attachment on both sides.
	}

	public static float vision(Player player) {
		return player.getAttachedOrElse(VISION, 0f);
	}

	public static float fraction(Player player, FoodFamily family) {
		return (float) (FoodDiet.value(player, family) / 100);
	}

	private static double bonus(Map<FoodFamily, Double> values, FoodFamily family) {
		return values.getOrDefault(family, 0.0) / 100;
	}

	static void apply(ServerPlayer player, Map<FoodFamily, Double> values, int dietHearts) {
		double fish = bonus(values, FISH);
		double poultry = bonus(values, POULTRY);
		modify(player, WATER_MOVEMENT_EFFICIENCY, fish, ADD_VALUE);
		modify(player, OXYGEN_BONUS, fish, ADD_VALUE);
		modify(player, MOVEMENT_SPEED, poultry + bonus(values, SUGAR), ADD_MULTIPLIED_TOTAL);
		modify(player, JUMP_STRENGTH, Math.sqrt(1 + poultry) - 1, ADD_MULTIPLIED_TOTAL);
		modify(player, BLOCK_BREAK_SPEED, bonus(values, SHELLFISH) + bonus(values, CAFFEINE), ADD_MULTIPLIED_TOTAL);
		toolSpeed(player, bonus(values, SHELLFISH));
		modify(player, ATTACK_DAMAGE, bonus(values, RED_MEAT), ADD_MULTIPLIED_TOTAL);
		modify(player, KNOCKBACK_RESISTANCE, bonus(values, PORK), ADD_VALUE);
		modify(player, MAX_HEALTH, 20 * bonus(values, DAIRY) + dietHearts * 2, ADD_VALUE);
		double chocolate = 20 * bonus(values, CHOCOLATE);
		float excess = player.getAttachedOrElse(CHOCOLATE_LEFT, 0f) - (float) chocolate;
		if (excess > 0) player.setAbsorptionAmount(player.getAbsorptionAmount() - excess);
		modify(player, MAX_ABSORPTION, chocolate, ADD_VALUE);
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
		if (player.getAbsorptionAmount() > player.getMaxAbsorption()) player.setAbsorptionAmount(player.getMaxAbsorption());

		float vision = (float) Math.min(1, bonus(values, MUSHROOM));
		if (vision != vision(player)) player.setAttached(VISION, vision);
	}

	/** Refill only on eating chocolate, without refilling absorption from other sources. */
	static void chocolate(ServerPlayer player, double percent) {
		float before = player.getAbsorptionAmount();
		float remaining = player.getAttachedOrElse(CHOCOLATE_LEFT, 0f);
		player.setAbsorptionAmount(before + Math.max(0, (float) (percent / 5) - remaining));
		player.setAttached(CHOCOLATE_LEFT, remaining + (player.getAbsorptionAmount() - before));
	}

	/** Spend the temporary chocolate hearts first. Preserve unspent hearts from other sources on expiry. */
	public static void spent(ServerPlayer player, float amount) {
		if (amount <= 0) return;
		float remaining = player.getAttachedOrElse(CHOCOLATE_LEFT, 0f);
		if (remaining > 0) player.setAttached(CHOCOLATE_LEFT, Math.max(0f, remaining - amount));
	}

	/** Re-evaluate the transient swing modifier when the main hand changes, including off-hand swaps. */
	public static void toolSpeed(ServerPlayer player, double bonus) {
		modify(player, ATTACK_SPEED, player.getMainHandItem().has(DataComponents.TOOL) ? bonus : 0, ADD_MULTIPLIED_TOTAL);
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		var instance = player.getAttribute(attribute);
		if (instance == null) return;
		var id = PortablePocketCabin.id("food_bonus");
		if (amount == 0) instance.removeModifier(id);
		else instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}
}
