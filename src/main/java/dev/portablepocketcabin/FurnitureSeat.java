package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Temporary anchor. Only occupied seats have an entity. */
final class FurnitureSeat extends Entity {
	private Block seat;
	private Direction front = Direction.NORTH;

	FurnitureSeat(EntityType<? extends FurnitureSeat> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	static InteractionResult sit(BlockState state, Level level, BlockPos pos, Player player) {
		if (player.isSpectator() || player.isPassenger() || player.isSleeping() || !player.isAlive())
			return InteractionResult.FAIL;
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer rider)) return InteractionResult.SUCCESS;
		if (!CabinCorridors.mayChange(server, rider.getUUID(), pos)
			|| !level.getEntitiesOfClass(FurnitureSeat.class, new AABB(pos)).isEmpty()
			|| !level.noCollision(player, new AABB(pos.above()))
			|| !level.getFluidState(pos.above()).isEmpty()) return InteractionResult.FAIL;
		var anchor = new FurnitureSeat(CabinFurniture.SEAT, level);
		anchor.setPos(Vec3.upFromBottomCenterOf(pos, 10.0 / 16));
		anchor.seat = state.getBlock();
		anchor.front = state.getValue(FurnitureBlock.FACING);
		anchor.setYRot(anchor.front.toYRot());
		if (anchor.exit(rider) == null || !server.addFreshEntity(anchor)) return InteractionResult.FAIL;
		if (!rider.startRiding(anchor, true, false)) {
			anchor.discard();
			return InteractionResult.FAIL;
		}
		anchor.positionRider(rider);
		rider.forceSetRotation(anchor.front.toYRot(), false, 0, false);
		return InteractionResult.SUCCESS;
	}

	private Vec3 exit(LivingEntity passenger) {
		for (var side : new Direction[]{front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()}) {
			BlockPos feet = blockPosition().relative(side);
			if (!level().getFluidState(feet).isEmpty() || !level().getFluidState(feet.above()).isEmpty()) continue;
			Vec3 target = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), feet, true);
			if (target != null && DismountHelper.canDismountTo(level(), target, passenger, passenger.getPose())) return target;
		}
		return null;
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		Vec3 target = exit(passenger);
		return target != null ? target : super.getDismountLocationForPassenger(passenger);
	}

	@Override
	public void tick() {
		if (!(level() instanceof ServerLevel server)) return;
		var state = server.getBlockState(blockPosition());
		if (!isVehicle() || seat == null || !state.is(seat) || state.getValue(FurnitureBlock.FACING) != front
			|| !server.noCollision(this, new AABB(blockPosition().above()))) {
			ejectPassengers();
			discard();
		}
	}

	// Minecraft rejects noSave vehicle types. Exclude anchors from chunk saves instead.
	// A root vehicle restored with a reconnecting player has no seat and dismounts on tick.
	@Override public boolean shouldBeSaved() { return false; }
	@Override protected void defineSynchedData(SynchedEntityData.Builder data) {}
	@Override protected void readAdditionalSaveData(ValueInput input) {}
	@Override protected void addAdditionalSaveData(ValueOutput output) {}
	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
}
