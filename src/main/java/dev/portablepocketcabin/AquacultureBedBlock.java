package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.*;

/** Water-filled, non-harvestable displays. Only the server ledger can release a crop. */
final class AquacultureBedBlock extends Block {
	static final IntegerProperty STAGE=IntegerProperty.create("stage",0,27);
	static final MapCodec<AquacultureBedBlock> CODEC=simpleCodec(AquacultureBedBlock::new);
	static final Block BED=create();
	static void register(){}
	private static Block create(){
		var id=ResourceKey.create(Registries.BLOCK,PortablePocketCabin.id("aquatic_bed"));
		return Registry.register(BuiltInRegistries.BLOCK,id,new AquacultureBedBlock(Properties.of().setId(id)
			.noCollision().noOcclusion().strength(-1,3600000).noLootTable().pushReaction(PushReaction.BLOCK)));
	}
	private AquacultureBedBlock(Properties p){super(p);}
	@Override protected MapCodec<AquacultureBedBlock> codec(){return CODEC;}
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(STAGE);}
	@Override protected FluidState getFluidState(BlockState state){return Fluids.WATER.getSource(false);}
	static BlockState stage(AquacultureState.Pool p){
		if(p.bed()==AquacultureState.Bed.NONE)return Blocks.WATER.defaultBlockState();
		return BED.defaultBlockState().setValue(STAGE,4*(p.bed().ordinal()-1)+3*p.growth()/p.bed().minutes);
	}
}
