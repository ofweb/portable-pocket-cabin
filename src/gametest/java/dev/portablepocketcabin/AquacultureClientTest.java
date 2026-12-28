package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import java.util.*;

final class AquacultureClientTest {
	static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
	static void run(ClientGameTestContext ctx,TestSingleplayerContext world,UUID id){
		world.getServer().runOnServer(server->{
			var r=CabinRegistry.get(server);
			var p=world.getConnection().getServerPlayer();
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			var c=r.find(id).orElseThrow();
			PocketDimension.applyGeneralSpaceExpansion(p.level(),c,5);
			c=r.expandGeneralSpace(id,c.owner(),3,5,21);
			var supply=new ArrayList<>(List.of(new ItemStack(Items.OAK_PLANKS,64),new ItemStack(Items.GLASS,64),
				new ItemStack(Items.PRISMARINE,16),new ItemStack(Aquaculture.FEED,4)));
			for(int i=1;i<=4;i++){
				supply.add(new ItemStack(AquacultureState.Stock.values()[i].item,2));
				supply.add(new ItemStack(AquacultureState.Bed.values()[i].item));
			}
			var storage=new CabinStorageState(true,1,supply);
			c=r.updateUpgradeState(id,c.upgrades().withStorage(storage));
			check(!AquacultureRoom.install(p,c),"Book is required");
			r.updateUpgradeState(id,c.upgrades().withStorage(storage.withAutomation(CabinAutomationState.EMPTY.install("AQUACULTURE"))));
			check(AutomationMenu.open(p,id,AutomationMenu.GARDEN,Items.KELP),"Open farm tab");
			check(p.containerMenu.clickMenuButton(p,AutomationMenu.AQUA),"Open pool controls");
			var menu=(AquacultureMenu)p.containerMenu;
			for(int slot:new int[]{22,22})menu.clicked(slot,0,ContainerInput.PICKUP,p);
			c=r.find(id).orElseThrow();
			check(AquacultureRoom.installed(c),"Install hall");
			for(int i=0;i<4;i++){
				for(int slot:new int[]{i,9+i,18+i,10})menu.clicked(slot,0,ContainerInput.PICKUP,p);
				var pool=r.find(id).orElseThrow().upgrades().livestock().aquaculture().pools().get(i);
				check(pool.count()==2 && pool.meal()==20 && pool.bed().ordinal()==i+1,"Stock and feed "+pool);
			}
			p.closeContainer();
			var d=AquacultureRoom.door(c);
			p.teleportTo(p.level(),d.getX()+.5,d.getY(),d.getZ()-.5,Set.of(),0,0,false);
			check(AquacultureRoom.use(p,d).consumesAction(),"Enter hall");
		});
		ctx.waitFor(mc->mc.player.getAttached(Aquaculture.VIEW)!=null);
		ctx.runOnClient(mc->{if(!mc.gui.hud.isHidden())mc.gui.hud.toggle();});
		ctx.waitTicks(35);
		ctx.takeScreenshot(TestScreenshotOptions.of("deck").disableCounterPrefix());
		ctx.getInput().holdKeyFor(o->o.keyUp,42);
		ctx.waitTicks(10);
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			var o=AquacultureRoom.origin(CabinRegistry.get(server).find(id).orElseThrow());
			check(p.blockPosition().getY()==o.getY()-4 && !p.isInWater(),"Descended dry stairs "+p.position()+" origin "+o);
			p.teleportTo(p.level(),o.getX()+11.5,o.getY()-4,o.getZ()+17.75,Set.of(),180,1,false);
		});
		ctx.waitTicks(10);
		ctx.takeScreenshot(TestScreenshotOptions.of("gallery").disableCounterPrefix());
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			var o=AquacultureRoom.origin(CabinRegistry.get(server).find(id).orElseThrow());
			p.teleportTo(p.level(),o.getX()+5.5,o.getY()-4,o.getZ()+10.6,Set.of(),180,-5,false);
		});
		ctx.waitTicks(10);
		ctx.takeScreenshot(TestScreenshotOptions.of("salmon").disableCounterPrefix());
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			var c=CabinRegistry.get(server).find(id).orElseThrow();
			var table=AquacultureRoom.control(c,3);
			p.teleportTo(p.level(),table.getX()+.5,table.getY(),table.getZ()+2.5,Set.of(),180,25,false);
			var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(table),net.minecraft.core.Direction.SOUTH,table,false);
			var use=net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker();
			check(use.interact(p,p.level(),net.minecraft.world.InteractionHand.MAIN_HAND,hit).consumesAction()
				&& p.containerMenu instanceof AquacultureMenu && p.containerMenu.getSlot(9).getItem().is(Items.PUFFERFISH),"Local controls select southeast pool");
			p.closeContainer();
			check(CabinProtection.isProtected(p.level(),AquacultureRoom.pool(c,0)),"Protected water");
			var d=AquacultureRoom.exit(c);
			p.teleportTo(p.level(),d.getX()+.5,d.getY(),d.getZ()-1.5,Set.of(),0,0,false);
			check(AquacultureRoom.use(p,d).consumesAction(),"Return to west corridor");
		});
		ctx.waitFor(mc->mc.player.getAttached(Aquaculture.VIEW)==null);
	}
}
