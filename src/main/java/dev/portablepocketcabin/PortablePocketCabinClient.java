package dev.portablepocketcabin;

import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screens.MenuScreens;
import java.util.Map;

public final class PortablePocketCabinClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		CabinStationClient.register();
		FoodBenefitClient.register();
		LiveCabinWindow.register();
		CatBlinkLayer.register();
		CatFaceLayer.register();
		net.minecraft.client.renderer.entity.EntityRenderers.register(CabinFurniture.SEAT, net.minecraft.client.renderer.entity.NoopRenderer::new);
		MenuScreens.register(CabinUpgradeMenu.TYPE, CabinUpgradeScreen::new);
		MenuScreens.register(CabinEnchantingMenu.TYPE, CabinEnchantingScreen::new);
		MenuScreens.register(CabinArboretumMenu.TYPE, CabinArboretumScreen::new);
		MenuScreens.register(CabinStorageMenu.TYPE, CabinStorageScreen::new);
		MenuScreens.register(LoadoutMenu.TYPE, LoadoutScreen::new);
		AquacultureClient.register();
		MenuScreens.register(StableMenu.TYPE, net.minecraft.client.gui.screens.inventory.ContainerScreen::new);
		MenuScreens.register(AquacultureMenu.TYPE, net.minecraft.client.gui.screens.inventory.ContainerScreen::new);
		MenuScreens.register(LivestockMenu.TYPE, LivestockScreen::new);
		MenuScreens.register(CabinMailbox.TYPE, net.minecraft.client.gui.screens.inventory.ContainerScreen::new);
		MenuScreens.register(BookOrderMenu.TYPE, BookOrderScreen::new);
		MenuScreens.register(AutomationMenu.TYPE, AutomationScreen::new);
		MenuScreens.register(GearMenu.TYPE, GearScreen::new);
		MenuScreens.register(KitchenMenu.TYPE, KitchenScreen::new);
		MenuScreens.register(AlchemyMenu.TYPE, AlchemyScreen::new);
		MenuScreens.register(BrewingMenu.TYPE, BrewingScreen::new);
		for (CookingMenu.Kind kind : CookingMenu.Kind.values()) MenuScreens.register(CookingMenu.type(kind), CookingScreen::new);
		BlockEntityRenderers.register(CookingBlocks.SKILLET_ENTITY, CookingItemsRenderer.skillet());
		BlockEntityRenderers.register(CookingBlocks.GRILL_ENTITY, CookingItemsRenderer.grill());
		BlockEntityRenderers.register(CookingBlocks.AEBLESKIVE_PAN_ENTITY, CookingItemsRenderer.aebleskivePan());
		BlockEntityRenderers.register(CookingBlocks.AGEING_SHELF_ENTITY, CookingItemsRenderer.ageingShelf());
		BlockEntityRenderers.register(CookingBlocks.DRYING_RACK_ENTITY, CookingItemsRenderer.dryingRack());
		CookbookItem.opener = CookbookScreen::open;
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(CookbookAvailability.Reply.TYPE,
			(reply, context) -> {
				if (reply.station()) CookingScreen.fillable = reply.recipes();
				else CookbookScreen.available = reply.recipes();
			});
		BlockEntityRenderers.register(CookingBlocks.CUTTING_BOARD_ENTITY, CookingItemsRenderer.cuttingBoard());
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(PlantNeeds.Sync.TYPE,
			(sync, context) -> {
				PlantNeeds.client = Map.copyOf(sync.needs());
				PlantNeeds.clientTraded = java.util.Set.copyOf(sync.traded());
			});
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(CarcassData.Sync.TYPE,
			(sync, context) -> CarcassData.client = Map.copyOf(sync.carcasses()));
		BlockEntityRenderers.register(Butchery.HANGING_HOOK_ENTITY, HangingHookRenderer::new);
		net.minecraft.client.renderer.entity.EntityRenderers.register(Butchery.DUCK, net.minecraft.client.renderer.entity.ChickenRenderer::new);
		BlockEntityRenderers.register(Butchery.BUTCHER_BLOCK_ENTITY, CookingItemsRenderer.butcherBlock());
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			Integer quality = stack.get(Seasoning.DISH_QUALITY);
			if (quality != null) {
				lines.add(Math.min(1, lines.size()), net.minecraft.network.chat.Component.translatable("tooltip.portable_pocket_cabin.quality." + quality)
					.withStyle(net.minecraft.ChatFormatting.GOLD));
			}
			Butchery.CarcassState carcass = stack.get(Butchery.CARCASS);
			if (carcass != null) {
				int at = Math.min(1, lines.size());
				if (carcass.fleece().isPresent()) {
					lines.add(at, net.minecraft.network.chat.Component.translatable("tooltip.portable_pocket_cabin.carcass.fleece",
						net.minecraft.network.chat.Component.translatable("color.minecraft." + carcass.fleece().get().getSerializedName()))
						.withStyle(net.minecraft.ChatFormatting.GRAY));
				}
				if (carcass.scalded()) lines.add(at, net.minecraft.network.chat.Component.translatable("tooltip.portable_pocket_cabin.carcass.scalded")
					.withStyle(net.minecraft.ChatFormatting.GRAY));
				if (carcass.bled()) lines.add(at, net.minecraft.network.chat.Component.translatable("tooltip.portable_pocket_cabin.carcass.bled")
					.withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		});
	}
}
