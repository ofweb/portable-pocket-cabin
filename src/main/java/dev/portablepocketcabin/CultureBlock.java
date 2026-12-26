package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A sealed greenhouse wall niche. The cabin record owns all resources. */
final class CultureBlock extends Block {
	static final IntegerProperty STAGE=IntegerProperty.create("stage",0,16);
	private static final MapCodec<CultureBlock> CODEC=simpleCodec(CultureBlock::new);
	CultureBlock(Properties properties) { super(properties); }
	@Override protected MapCodec<CultureBlock> codec() { return CODEC; }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(STAGE); }
}
