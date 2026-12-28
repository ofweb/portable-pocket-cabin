package dev.portablepocketcabin;

import dev.portablepocketcabin.CabinCrafting;
import dev.portablepocketcabin.CabinExterior;
import dev.portablepocketcabin.CabinGreenhouse;
import dev.portablepocketcabin.CabinItems;
import net.minecraft.world.item.Items;
import dev.portablepocketcabin.CabinMaterialProfiles;
import dev.portablepocketcabin.CabinPalette;
import dev.portablepocketcabin.CabinProtection;
import dev.portablepocketcabin.CabinRecord;
import dev.portablepocketcabin.CabinRegistry;
import dev.portablepocketcabin.CabinStation;
import dev.portablepocketcabin.CabinStationClient;
import dev.portablepocketcabin.CabinStorage;
import dev.portablepocketcabin.CabinStorageMenu;
import dev.portablepocketcabin.CabinStorageScreen;
import dev.portablepocketcabin.CabinStorageState;
import dev.portablepocketcabin.CabinUpgradeCatalog;
import dev.portablepocketcabin.CabinUpgradeDefinitions;
import dev.portablepocketcabin.CabinUpgradeEffect;
import dev.portablepocketcabin.CabinUpgradeMenu;
import dev.portablepocketcabin.CabinUpgradeScreen;
import dev.portablepocketcabin.CabinUpgradeState;
import dev.portablepocketcabin.CabinUpgrades;
import dev.portablepocketcabin.CabinWindowState;
import dev.portablepocketcabin.ExteriorCabin;
import dev.portablepocketcabin.PocketDimension;
import dev.portablepocketcabin.PortablePocketCabin;
import dev.portablepocketcabin.WorldAttunement;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Captures reproducible upgrade states through the real server-synchronized menu. */
public final class PortablePocketCabinClientGameTest
    implements FabricClientGameTest
{

    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(1280, 800);
        if ("1".equals(System.getenv("PPC_TEST_FOOD_BENEFITS"))) {
            try (var world = context.worldBuilder().create()) {
                FoodBenefitClientTest.run(context);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_STABLE"))) {
            try (var world = context.worldBuilder().create()) {
                StableClientTest.run(context, world, createCabin(world, false));
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_AQUACULTURE"))) {
            try (var world = context.worldBuilder().create()) {
                AquacultureClientTest.run(context, world, createCabin(world, false));
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_HOUSE_CAT"))) {
            try (var world = context.worldBuilder().create()) {
                var id = createCabin(world, false);
                HouseCatClientTest.run(context, world, id);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_CAT_MOTION"))) {
            try (var world = context.worldBuilder().create()) {
                createCabin(world, false);
                CatMotionTest.run(context, world);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_CAT_BLINK"))) {
            try (var world = context.worldBuilder().create()) {
                createCabin(world, false);
                CatBlinkTest.run(context, world);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_CAT_GROOMING"))) {
            try (var world = context.worldBuilder().create()) {
                createCabin(world, false);
                CatGroomingTest.run(context, world);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_CAT_STRETCH"))) {
            try (var world = context.worldBuilder().create()) {
                createCabin(world, false);
                CatStretchTest.run(context, world);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_CAT_KNEADING"))) {
            try (var world = context.worldBuilder().create()) {
                createCabin(world, false);
                CatKneadingTest.run(context, world);
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_FURNITURE"))) { FurnitureClientTest.run(context); return; }
        if ("1".equals(System.getenv("PPC_TEST_FIREPLACE"))) {
            try (var world = context.worldBuilder().create()) {
                context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
                world.getServer().runOnServer(server -> {
                    var p = world.getConnection().getServerPlayer();
                    var level = server.overworld();
                    for (int x = -6; x <= 6; x++) {
                        for (int z = -2; z <= 6; z++)
                            level.setBlockAndUpdate(new BlockPos(x, 179, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
                        for (int y = 180; y <= 184; y++)
                            level.setBlockAndUpdate(new BlockPos(x, y, -1), Blocks.OAK_PLANKS.defaultBlockState());
                    }
                    level.setBlockAndUpdate(new BlockPos(0, 180, 0), FireplaceBlock.FIREPLACE.defaultBlockState()
                        .setValue(FireplaceBlock.FACING, net.minecraft.core.Direction.SOUTH));
                    level.setBlockAndUpdate(new BlockPos(0, 181, 0), Blocks.POTTED_POPPY.defaultBlockState());
                    p.teleportTo(level, .5, 180, 3, java.util.Set.of(), 180, 20, false);
                });
                context.waitFor(mc -> mc.level.getBlockState(new BlockPos(0, 180, 0)).is(FireplaceBlock.FIREPLACE));
                context.waitTicks(35);
                context.takeScreenshot(TestScreenshotOptions.of("fireplace").disableCounterPrefix());
                var base = new BlockPos(0, 180, 0);
                world.getServer().runOnServer(server -> {
                    var p = world.getConnection().getServerPlayer();
                    var level = server.overworld();
                    p.teleportTo(level, .5, 180, 4, java.util.Set.of(), 180, 3, false);
                    for (int x = -6; x <= 6; x++) {
                        for (int z = -1; z <= 6; z++)
                            level.setBlockAndUpdate(new BlockPos(x, 184, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
                        if (Math.abs(x) == 2) {
                            for (int y = 180; y <= 183; y++)
                                level.setBlockAndUpdate(new BlockPos(x, y, -1), Blocks.SPRUCE_LOG.defaultBlockState());
                        }
                        if (Math.abs(x) <= 1) {
                            for (int z = 1; z <= 2; z++)
                                level.setBlockAndUpdate(new BlockPos(x, 180, z), Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState());
                        }
                    }
                    level.removeBlock(base.above(), false);
                    level.removeBlock(base, false);
                    var item = new ItemStack(GrandFireplace.HEARTH);
                    var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(base.below()),
                        Direction.UP, base.below(), false);
                    var placement = new net.minecraft.world.item.context.BlockPlaceContext(p,
                        net.minecraft.world.InteractionHand.MAIN_HAND, item, hit);
                    if (!((net.minecraft.world.item.BlockItem)item.getItem()).place(placement).consumesAction())
                        throw new AssertionError("Could not place grand fireplace");
                    var rack = (Firewood) level.getBlockEntity(base);
                    for (int i = 0; i < 7; i++) rack.store(new ItemStack(Blocks.OAK_LOG), p);
                    rack.toggleStoking(p);
                    level.setBlockAndUpdate(base.above(2).east(), Blocks.POTTED_POPPY.defaultBlockState());
                    level.setBlockAndUpdate(base.above(2).west(), Blocks.LANTERN.defaultBlockState());
                });
                context.waitFor(mc -> mc.level.getBlockState(base).is(GrandFireplace.HEARTH));
                for (var finish : GrandFireplace.Finish.values()) {
                    context.waitFor(mc -> mc.level.getBlockState(base).getValue(GrandFireplace.FINISH) == finish);
                    context.waitTicks(16);
                    context.takeScreenshot(TestScreenshotOptions.of("grand-fireplace-" + finish.getSerializedName()).disableCounterPrefix());
                    world.getServer().runOnServer(server -> ((Firewood)server.overworld().getBlockEntity(base)).changeFinish());
                }
            }
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_WINDOW"))) {
            if ("1".equals(System.getenv("PPC_WINDOW_DEDICATED"))) {
                try (var server = context.worldBuilder().createServer(); var connection = server.connect()) {
                    var remote = new WindowPrototypeTest.World(server, connection);
                    WindowPrototypeTest.run(context, remote, createCabin(remote, false));
                }
            } else {
                try (var world = context.worldBuilder().create()) {
                    var local = new WindowPrototypeTest.World(world.getServer(), world.getConnection());
                    WindowPrototypeTest.run(context, local, createCabin(local, false));
                }
            }
            return;
        }
        context.runOnClient(client -> client.options.guiScale().set(3));
        context.getInput().setCursorPos(0, 0);
        if ("1".equals(System.getenv("PPC_TEST_LIQUIDS"))) {
            captureLiquids(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_HERD"))) { captureHerd(context); return; }
        if ("1".equals(System.getenv("PPC_TEST_ALCHEMY"))) { captureAlchemy(context); return; }
        if ("1".equals(System.getenv("PPC_TEST_BREW"))) {
            captureBrewing(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_KITCHEN_AUTOMATION"))) {
            captureKitchenControls(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_GEAR"))) {
            captureGear(context);
            captureAutomation(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_AUTOMATION"))) {
            captureAutomation(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_LOADOUT"))) {
            captureLoadout(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_MAILBOX"))) {
            captureMailbox(context);
            return;
        }
        boolean captureAll = "1".equals(System.getenv("PPC_CAPTURE_ALL"));
        if ("1".equals(System.getenv("PPC_TEST_BOOKSTALL"))) {
            BookVendorScreenshots.capture(context);
            return;
        }
        if (captureAll) {
            captureLiquids(context);
            captureGear(context);
            captureAutomation(context);
            captureLoadout(context);
            captureMailbox(context);
            BookVendorScreenshots.capture(context);
        }
        if ("1".equals(System.getenv("PPC_TEST_SMELTING"))) {
            captureSmelting(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_WOODLAND"))) {
            captureWoodland(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_TEST_ARBORETUM")) || "1".equals(System.getenv("PPC_TEST_CAT_GROVE"))) {
            captureArboretum(context);
            return;
        }
        if ("1".equals(System.getenv("PPC_CAPTURE_PLANTS"))) {
            PlantModelScreenshots.capture(context);
            return;
        }
        if (captureAll || "1".equals(System.getenv("PPC_CAPTURE_CREATIVE"))) {
            VanillaCreativeScreenshots.capture(context);
            if (!captureAll) {
                captureStorage(context);
                return;
            }
        }
        if (captureAll || "1".equals(System.getenv("PPC_CAPTURE_STATIONS"))) {
            VanillaStationScreenshots.capture(context);
            if (!captureAll) return;
        }
        CookingScreenshots.capture(context);
        if (!captureAll && "1".equals(System.getenv("PPC_CAPTURE_COOKING"))) return;
        captureKitchen(context);
        if (!captureAll && "1".equals(System.getenv("PPC_TEST_KITCHEN"))) return;
        captureEnchanting(context);
        if (!captureAll && "1".equals(System.getenv("PPC_TEST_ENCHANTING"))) return;
        captureBooks(context);
        if (!captureAll && "1".equals(System.getenv("PPC_TEST_BOOKS"))) return;
        captureGreenhouse(context);
        if (!captureAll && "1".equals(System.getenv("PPC_TEST_GREENHOUSE"))) return;
        captureArboretum(context);
        captureSmelting(context);
        captureCrafting(context);
        if (!captureAll && "1".equals(System.getenv("PPC_TEST_CRAFTING"))) return;
        captureExterior(context);
        captureStorage(context);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.player != null &&
                    client.level != null &&
                    client.level.dimension().equals(PocketDimension.LEVEL_KEY)
            );
            world.getConnection().waitForChunksRender();

            open(context, world, cabinId);
            context.runOnClient(client -> {
                var menu = (CabinUpgradeMenu) client.player.containerMenu;
                if (
                    menu.requirementCount() != 5 ||
                    menu.isComplete() ||
                    !menu.isAvailable()
                ) {
                    throw new AssertionError(
                        "Expected an available, unfunded expansion"
                    );
                }
            });
            capture(context, "cabin-upgrades-missing-materials");

            fund(world, cabinId, false);
            open(context, world, cabinId);
            context.runOnClient(client -> {
                var menu = (CabinUpgradeMenu) client.player.containerMenu;
                if (menu.fundedCount(0) != 1 || menu.isComplete()) {
                    throw new AssertionError(
                        "Expected a partially funded expansion"
                    );
                }
            });
            capture(context, "cabin-upgrades-partially-funded");

            fund(world, cabinId, true);
            open(context, world, cabinId);
            context.runOnClient(client -> {
                var menu = (CabinUpgradeMenu) client.player.containerMenu;
                if (
                    !menu.isComplete() || !menu.isAvailable() || !menu.isOwner()
                ) {
                    throw new AssertionError(
                        "Expected an expansion ready to install"
                    );
                }
            });
            capture(context, "cabin-upgrades-ready");
            context.runOnClient(client ->
                client.gameMode.handleInventoryButtonClick(
                    client.player.containerMenu.containerId,
                    CabinUpgradeMenu.BUTTON_INSTALL
                )
            );
            world.getConnection().waitForServerboundPackets();
            context.waitTick();
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.player.containerMenu instanceof
                        CabinUpgradeMenu menu && menu.isArmed()
            );
            capture(context, "cabin-upgrades-confirmation");

            selectNext(context, world);
            context.runOnClient(client -> {
                var menu = (CabinUpgradeMenu) client.player.containerMenu;
                if (menu.requirementCount() != 13) {
                    throw new AssertionError(
                        "Expected thirteen window materials"
                    );
                }
            });
            capture(context, "cabin-upgrades-window-materials");
            selectNext(context, world);
            context.runOnClient(client -> {
                if (
                    !(
                        (CabinUpgradeMenu) client.player.containerMenu
                    ).isBlocked()
                ) {
                    throw new AssertionError(
                        "Expected a prerequisite-blocked second window"
                    );
                }
            });
            capture(context, "cabin-upgrades-blocked");
            context.getInput().setCursorPos(340, 380);
            context.waitTick();
            capture(context, "cabin-upgrades-blocked-tooltip");
            context.getInput().setCursorPos(0, 0);

            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                var identity = new CabinWindowState.Identity(
                    CabinWindowState.Wall.LEFT,
                    0
                );
                var windows = cabin.upgrades().windows();
                for (int tier = 0; tier < CabinWindowState.MAX_TIER; tier++) {
                    windows = windows.install(identity, tier, List.of());
                }
                registry.updateUpgradeState(
                    cabinId,
                    cabin.upgrades().withWindows(windows)
                );
            });
            open(context, world, cabinId);
            selectNext(context, world);
            context.runOnClient(client -> {
                if (
                    !(
                        (CabinUpgradeMenu) client.player.containerMenu
                    ).isAtMaximum()
                ) {
                    throw new AssertionError(
                        "Expected an installed window at maximum tier"
                    );
                }
            });
            capture(context, "cabin-upgrades-installed");

            UUID residentCabinId = createCabin(world, true);
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            fund(world, residentCabinId, true);
            open(context, world, residentCabinId);
            context.runOnClient(client -> {
                var menu = (CabinUpgradeMenu) client.player.containerMenu;
                if (
                    menu.isOwner() || !menu.canUseFund() || !menu.isComplete()
                ) {
                    throw new AssertionError(
                        "Expected a resident with a complete fund"
                    );
                }
            });
            capture(context, "cabin-upgrades-resident");
        }
    }

    private static void captureBooks(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(CabinItems.STORAGE_BOOK, 4));
                player.getInventory().setItem(1, new ItemStack(CabinItems.CRAFTING_BOOK, 3));
                player.getInventory().setItem(2, new ItemStack(CabinItems.GREENHOUSE_BOOK));
            });
            open(context, world, cabinId);
            selectBooks(context, world);
            capture(context, "cabin-books-empty");

            // Choose crafting even though storage comes first in inventory order.
            inputBook(context, world, 1);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu) player.containerMenu;
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(menu.bookStack().is(CabinItems.CRAFTING_BOOK) && menu.bookStack().getCount() == 3,
                    "Manual placement must choose the exact book stack");
                check(!cabin.upgrades().crafting().revealed() && player.getInventory().getItem(0).getCount() == 4,
                    "Preview must not consume or select a different book");
            });
            capture(context, "cabin-books-crafting-preview");
            double[] hover = context.computeOnClient(client -> {
                var window = client.getWindow();
                return new double[] {
                    ((window.getGuiScaledWidth() - CabinUpgradeLayout.SCREEN_WIDTH) / 2
                        + CabinUpgradeLayout.BOOK_INPUT_X + 8) * window.getGuiScale(),
                    ((window.getGuiScaledHeight() - CabinUpgradeLayout.SCREEN_HEIGHT) / 2
                        + CabinUpgradeLayout.BOOK_INPUT_Y + 8) * window.getGuiScale()
                };
            });
            context.getInput().setCursorPos(hover[0], hover[1]);
            capture(context, "cabin-books-crafting-tooltip");
            context.getInput().setCursorPos(0, 0);
            installBook(context, world);
            context.waitFor(client -> !((CabinUpgradeMenu) client.player.containerMenu).canInstallBook());
            capture(context, "cabin-books-already-installed");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu) player.containerMenu;
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(cabin.upgrades().crafting().revealed() && cabin.upgrades().crafting().level() == 0
                    && cabin.progression().rooms().isEmpty() && menu.bookStack().getCount() == 2,
                    "One confirmation must reveal only crafting without purchasing a room");
                check(!menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_INSTALL_BOOK)
                    && menu.bookStack().getCount() == 2, "Duplicate installation must consume nothing");
                menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_GROUP_BASE);
                check(!menu.slots.get(CabinUpgradeMenu.BOOK_SLOT).isActive(), "Input slot must be hidden on upgrade tabs");
                menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_BOOKS);
                check(menu.bookStack().getCount() == 2, "Switching tabs must retain the input stack");
                player.closeContainer();
                check(player.getInventory().countItem(CabinItems.CRAFTING_BOOK) == 2,
                    "Closing must return unused copies");
            });

            world.getServer().runOnServer(server -> {
                var inventory = world.getConnection().getServerPlayer().getInventory();
                inventory.setItem(3, new ItemStack(CabinItems.ENCHANTING_BOOK));
                inventory.setItem(4, new ItemStack(CabinItems.KITCHEN_BOOK));
                inventory.setItem(5, new ItemStack(CabinItems.ARBORETUM_BOOK));
                inventory.setItem(6, new ItemStack(CabinItems.SMELTING_BOOK));
                inventory.setItem(7, new ItemStack(CabinItems.LOADOUT_BOOK));
            });
            for (int inventorySlot : new int[] {0, 2, 3, 4, 5, 6, 7}) {
                open(context, world, cabinId);
                selectBooks(context, world);
                inputBook(context, world, inventorySlot);
                if (inventorySlot <= 2) capture(context, inventorySlot == 0 ? "cabin-books-storage-preview" : "cabin-books-greenhouse-preview");
                installBook(context, world);
                world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().closeContainer());
            }
            open(context, world, cabinId);
            selectBooks(context, world);
            capture(context, "cabin-books-all-installed");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu) player.containerMenu;
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                check(menu.booksSelected() && menu.groupCount() == 9 && cabin.upgrades().storage().revealed()
                    && cabin.upgrades().storage().automation().loadoutBookInstalled()
                    && cabin.upgrades().greenhouse().revealed(), "Books tab must remain after all books are installed");
                check(player.getInventory().countItem(CabinItems.STORAGE_BOOK) == 3
                    && player.getInventory().countItem(CabinItems.GREENHOUSE_BOOK) == 0,
                    "Each installation must consume exactly one copy");
                for (var invalid : List.of(net.minecraft.world.item.Items.BOOK,
                    net.minecraft.world.item.Items.ENCHANTED_BOOK, net.minecraft.world.item.Items.DIAMOND)) {
                    menu.setCarried(new ItemStack(invalid));
                    menu.clicked(CabinUpgradeMenu.BOOK_SLOT, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                    check(menu.bookStack().isEmpty() && menu.getCarried().is(invalid), "Input must reject other items");
                }
                menu.setCarried(ItemStack.EMPTY);
                // Recover the input after losing the menu's temporary container.
                menu.setCarried(new ItemStack(CabinItems.GREENHOUSE_BOOK, 2));
                menu.clicked(CabinUpgradeMenu.BOOK_SLOT, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                var session = registry.find(cabinId).orElseThrow().upgrades().storage().sessions().getFirst();
                check(session.escrow().size() == 1 && session.escrow().getFirst().stack().getCount() == 2,
                    "The input stack must be checkpointed for recovery");
                menu.getSlot(CabinUpgradeMenu.BOOK_SLOT).set(ItemStack.EMPTY);
                CabinStorage.recover(player);
                check(player.getInventory().countItem(CabinItems.GREENHOUSE_BOOK) == 2,
                    "Recovery must return the exact unconsumed stack after the menu is lost");
                check(previewBook(menu, player, 2), "A recovered stack can return to the input slot");
                registry.beginPacking(cabinId, player.getUUID());
                check(!menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_INSTALL_BOOK)
                    && menu.bookStack().getCount() == 2, "Lifecycle changes must block installation without consumption");
                registry.abortPacking(cabinId);
                for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(net.minecraft.world.item.Items.DIRT, 64));
                int before = player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    player.getBoundingBox().inflate(3), item -> item.getItem().is(CabinItems.GREENHOUSE_BOOK)).size();
                player.closeContainer();
                var drops = player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    player.getBoundingBox().inflate(3), item -> item.getItem().is(CabinItems.GREENHOUSE_BOOK));
                check(drops.size() == before + 1 && drops.stream().anyMatch(item -> item.getItem().getCount() == 2),
                    "Unused books must drop beside the player when inventory is full");
                check(registry.find(cabinId).orElseThrow().upgrades().storage().sessions().isEmpty(),
                    "Closing must clear the custody record after delivery");
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(CabinItems.STORAGE_BOOK));
                CabinUpgrades.useController(player, registry.find(cabinId).orElseThrow());
                menu = (CabinUpgradeMenu) player.containerMenu;
                check(previewBook(menu, player, 0), "A book can be held until the player dies");
                player.setHealth(0);
                player.closeContainer();
                check(player.getInventory().countItem(CabinItems.STORAGE_BOOK) == 0
                    && player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        player.getBoundingBox().inflate(3), item -> item.getItem().is(CabinItems.STORAGE_BOOK)).size() == 1,
                    "Closing after death must drop the book instead of placing it in a dead inventory");
                player.setHealth(20);
            });
        }
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, true);
            open(context, world, cabinId);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu) player.containerMenu;
                check(!menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_BOOKS), "Residents cannot install books");
                check(!menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_INSTALL_BOOK), "Forged install requests must fail");
                check(!menu.slots.get(CabinUpgradeMenu.BOOK_SLOT).mayPlace(new ItemStack(CabinItems.STORAGE_BOOK)),
                    "Residents cannot deposit into the book slot");
            });
            capture(context, "cabin-books-resident");
        }
    }

    private static void selectBooks(ClientGameTestContext context, TestSingleplayerContext world) {
        context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(
            client.player.containerMenu.containerId, CabinUpgradeMenu.BUTTON_BOOKS));
        world.getConnection().waitForServerboundPackets();
        world.getConnection().waitForClientboundPackets();
        context.waitFor(client -> ((CabinUpgradeMenu) client.player.containerMenu).booksSelected());
    }

    private static void inputBook(ClientGameTestContext context, TestSingleplayerContext world, int inventorySlot) {
        context.runOnClient(client -> {
            var menu = (CabinUpgradeMenu) client.player.containerMenu;
            int slot = menu.slots.stream().filter(value -> value.container == client.player.getInventory()
                && value.getContainerSlot() == inventorySlot).findFirst().orElseThrow().index;
            client.gameMode.handleContainerInput(menu.containerId, slot, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, client.player);
            client.gameMode.handleContainerInput(menu.containerId, CabinUpgradeMenu.BOOK_SLOT, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, client.player);
        });
        world.getConnection().waitForServerboundPackets();
        world.getConnection().waitForClientboundPackets();
        context.waitFor(client -> ((CabinUpgradeMenu) client.player.containerMenu).canInstallBook());
    }

    private static void installBook(ClientGameTestContext context, TestSingleplayerContext world) {
        context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(
            client.player.containerMenu.containerId, CabinUpgradeMenu.BUTTON_INSTALL_BOOK));
        world.getConnection().waitForServerboundPackets();
        world.getConnection().waitForClientboundPackets();
    }

    private static boolean previewBook(CabinUpgradeMenu menu, net.minecraft.server.level.ServerPlayer player, int inventorySlot) {
        if (!menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_BOOKS)) return false;
        int slot = menu.slots.stream().filter(value -> value.container == player.getInventory()
            && value.getContainerSlot() == inventorySlot).findFirst().orElseThrow().index;
        menu.clicked(slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        menu.clicked(CabinUpgradeMenu.BOOK_SLOT, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        return !menu.bookStack().isEmpty();
    }

    /** The arboretum (B-0023): buy it, walk through its door, teach and plant at the board, grow it, and come back. */
    private static void captureArboretum(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withArboretum(CabinArboretumState.EMPTY.reveal()));
                arboretumSize(server, world, cabinId, 1);
                cabin = registry.find(cabinId).orElseThrow();
                var door = CabinArboretum.door(cabin);
                check(player.level().getBlockState(door).is(ArboretumBlocks.ARBORETUM_DOOR), "The corridor has the arboretum door");
                player.teleportTo(player.level(), door.getX() + .5, door.getY(), door.getZ() - 3.5, Set.of(), 0, 10, false);
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(10);
            if ("1".equals(System.getenv("PPC_TEST_CAT_GROVE"))) {
                CatGroveClientTest.run(context, world, cabinId);
                return;
            }
            capture(context, "arboretum-door");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(CabinArboretum.enter(player, CabinArboretum.door(cabin)).consumesAction(), "The door leads into the grove");
                check(CabinArboretum.inGrove(player, cabin) && CabinReconciliation.isOccupant(player, cabin), "The player is in the grove, still in the cabin");
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.OAK_SAPLING, 20));
                check(CabinArboretumMenu.open(player, CabinArboretum.world(cabin, CabinArboretum.BOARD)).consumesAction(), "The board opens");
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.level != null && client.level.dimension().equals(CabinArboretum.LEVEL_KEY)
                && client.gui.screen() instanceof CabinArboretumScreen && CabinStationClient.entries(client.player.containerMenu.containerId) != null);
            context.waitTicks(3);
            capture(context, "arboretum-board-empty");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = player.containerMenu;
                // Shift-clicking the saplings from the hotbar puts them in the teaching slot.
                menu.quickMoveStack(player, CabinArboretumMenu.INVENTORY_START + 27);
                check(menu.getSlot(CabinArboretumMenu.SAPLING_SLOT).getItem().getCount() == 20, "The saplings move into the board's slot");
                menu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(3);
            capture(context, "arboretum-board-teach");
            enchantingButton(context, world, CabinArboretumMenu.TEACH);
            capture(context, "arboretum-board-taught");
            enchantingButton(context, world, CabinArboretumMenu.PLANT_PAGE);
            enchantingButton(context, world, CabinArboretumMenu.CHOICE_BASE);
            capture(context, "arboretum-board-planting");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(cabin.upgrades().arboretum().taught().contains(CabinArboretumPlanting.id(net.minecraft.world.item.Items.OAK_SAPLING))
                    && player.containerMenu.getSlot(CabinArboretumMenu.SAPLING_SLOT).getItem().getCount() == 5, "Teaching takes fifteen saplings once");
                check(cabin.upgrades().arboretum().selected().size() == 1, "The taught type is selected");
                for (var spot : CabinArboretum.spots(cabin))
                    check(player.level().getBlockState(spot).is(net.minecraft.world.level.block.Blocks.OAK_SAPLING), "Selecting plants every spot");
                player.closeContainer();
                check(player.getInventory().countItem(net.minecraft.world.item.Items.OAK_SAPLING) == 5, "Leftover saplings come back when the board closes");
                growTrees(player.level(), cabin);
                var arrival = CabinArboretum.world(cabin, CabinArboretum.ARRIVAL);
                player.teleportTo(player.level(), arrival.getX() + .5, arrival.getY(), arrival.getZ() + .5, Set.of(), 0, 15, false);
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
            });
            groveShot(context, world, "arboretum-grove-7x7");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                var spot = CabinArboretum.world(cabin, new BlockPos(-1, 1, 3));
                player.teleportTo(player.level(), spot.getX() + .5, spot.getY(), spot.getZ() + .5, Set.of(), 214, 15, false);
            });
            groveShot(context, world, "arboretum-board");
            world.getServer().runOnServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set midnight"));
            groveShot(context, world, "arboretum-grove-7x7-night");
            for (int level = 2; level <= 3; level++) {
                final int size = level;
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
                    var registry = CabinRegistry.get(server);
                    arboretumSize(server, world, cabinId, size);
                    var cabin = registry.find(cabinId).orElseThrow();
                    var state = cabin.upgrades().arboretum();
                    var more = size == 2 ? List.of(net.minecraft.world.item.Items.BIRCH_SAPLING)
                        : List.of(net.minecraft.world.item.Items.BIRCH_SAPLING, BuiltInRegistries.ITEM.getValue(PortablePocketCabin.id("apple_sapling")));
                    var selected = new java.util.ArrayList<>(List.of(CabinArboretumPlanting.id(net.minecraft.world.item.Items.OAK_SAPLING)));
                    for (var type : more) { state = state.teach(CabinArboretumPlanting.id(type)); selected.add(CabinArboretumPlanting.id(type)); }
                    cabin = registry.updateUpgradeState(cabinId, cabin.upgrades().withArboretum(state.select(selected)));
                    CabinArboretumPlanting.applySelection(player.level(), cabin);
                    growTrees(player.level(), cabin);
                    // From above the glass roof, looking down over the canopy and the walls.
                    var view = CabinArboretum.world(cabin, new BlockPos(0, CabinArboretum.HEIGHTS[size] + 6 + 4 * size, -4 - 2 * size));
                    player.teleportTo(player.level(), view.getX() + .5, view.getY(), view.getZ() + .5, Set.of(), 0, 45, false);
                    player.getAbilities().mayfly = true;
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                groveShot(context, world, "arboretum-grove-" + CabinArboretum.SIZES[size] + "x" + CabinArboretum.SIZES[size]);
            }
            world.getServer().runOnServer(server -> {
                // With every tree taught, the Plant page shows them all as a grid.
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                var state = cabin.upgrades().arboretum();
                for (var type : CabinArboretumPlanting.types()) state = state.teach(CabinArboretumPlanting.id(type));
                cabin = registry.updateUpgradeState(cabinId, cabin.upgrades().withArboretum(state));
                var board = CabinArboretum.world(cabin, CabinArboretum.BOARD);
                player.getAbilities().flying = false;
                player.teleportTo(player.level(), board.getX() + .5, board.getY(), board.getZ() + 2.5, Set.of(), 180, 0, false);
                check(CabinArboretumMenu.open(player, board).consumesAction(), "The board opens again");
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.gui.screen() instanceof CabinArboretumScreen && CabinStationClient.entries(client.player.containerMenu.containerId) != null
                && !CabinStationClient.entries(client.player.containerMenu.containerId).isEmpty());
            context.waitTicks(3);
            check(context.computeOnClient(client -> !((CabinArboretumMenu) client.player.containerMenu).teaching()), "A grove that knows trees opens on the Plant page");
            capture(context, "arboretum-board-plant-many");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(CabinArboretum.leave(player, CabinArboretum.world(cabin, CabinArboretum.EXIT)).consumesAction(), "The exit door leads back");
                check(player.level().dimension().equals(PocketDimension.LEVEL_KEY)
                    && player.blockPosition().closerThan(CabinArboretum.door(cabin), 3), "Back in the corridor by the arboretum door");
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.level != null && client.level.dimension().equals(PocketDimension.LEVEL_KEY));
        }
    }

    /** The smelting room (B-0040): all three levels, and a furnace filled from storage through its panel. */
    private static void captureSmelting(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            BlockPos furnace = world.getServer().computeOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withSmelting(CabinSmeltingState.EMPTY.reveal()));
                for (int level = 1; level <= 3; level++) {
                    cabin = registry.find(cabinId).orElseThrow();
                    var requirements = CabinUpgradeCatalog.smeltingRequirements(cabin, level);
                    var target = CabinUpgradeState.Target.smelting(level);
                    var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
                    registry.updateUpgradeState(cabinId, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)));
                    var result = CabinUpgradeService.install(registry, cabinId, player.getUUID(), target,
                        registry.find(cabinId).orElseThrow().upgrades().fundRevision(), registry.worldAttunement().orElseThrow(),
                        CabinUpgradeDefinitions.current(), new CabinUpgradeEffect(server, player.level()), () -> CabinRegistry.flush(server));
                    check(result.success(), result.message());
                }
                cabin = registry.find(cabinId).orElseThrow();
                var stations = CabinSmelting.stations(cabin, 3);
                check(stations.size() == 7, "The room has seven stations");
                for (var entry : stations.entrySet()) {
                    check(player.level().getBlockState(entry.getKey()).getBlock() == entry.getValue().getBlock(), "Each station is installed");
                    check(CabinProtection.isProtected(player.level(), entry.getKey()), "Each station is protected");
                }
                registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(new CabinStorageState(true, 1, List.of(
                    new ItemStack(net.minecraft.world.item.Items.RAW_IRON, 40), new ItemStack(net.minecraft.world.item.Items.COAL, 16)))));
                player.getInventory().clearContent();
                var space = CabinSmelting.space(cabin);
                var centre = PocketDimension.cellCenter(cabin.cellIndex());
                var stand = centre.offset(space.entrance()).east(3);
                player.teleportTo(player.level(), stand.getX() + .5, stand.getY(), stand.getZ() + .5, Set.of(), -90, 10, false);
                return stations.keySet().stream().filter(pos -> player.level().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.FURNACE)).findFirst().orElseThrow();
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(10);
            capture(context, "smelting-room");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(CabinSmeltingStation.open(player, cabin, furnace).consumesAction(), "The furnace opens with its panel");
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.player.containerMenu instanceof net.minecraft.world.inventory.FurnaceMenu
                && CabinStationClient.entries(client.player.containerMenu.containerId) != null);
            context.waitTicks(3);
            capture(context, "smelting-furnace-panel");
            int rawIron = context.computeOnClient(client -> {
                var entries = CabinStationClient.entries(client.player.containerMenu.containerId);
                for (int i = 0; i < entries.size(); i++) if (entries.get(i).title().equals("Iron Ingot from Raw Iron")) return i;
                throw new AssertionError("The panel lists raw iron");
            });
            enchantingButton(context, world, 10000 + rawIron);
            capture(context, "smelting-furnace-filled");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                var block = (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) player.level().getBlockEntity(furnace);
                check(block.getItem(0).is(net.minecraft.world.item.Items.RAW_IRON) && block.getItem(0).getCount() == 40, "Storage's raw iron fills the input");
                check(block.getItem(1).is(net.minecraft.world.item.Items.COAL) && block.getItem(1).getCount() >= 4, "Five coal smelt forty; the furnace has lit one");
                check(cabin.upgrades().storage().stacks().stream().filter(stack -> stack.is(net.minecraft.world.item.Items.COAL)).mapToInt(ItemStack::getCount).sum() == 11
                    && cabin.upgrades().kitchen().pendingFor(player.getUUID()).isEmpty(), "Storage gives exactly that, and the receipt is settled");
            });
        }
    }

    /** The woodland around a grove (B-0023 part 2): through the glass, each first-ring forest, the orchards and a pond. */
    private static void captureWoodland(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            BlockPos centre = world.getServer().computeOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withArboretum(CabinArboretumState.EMPTY.reveal()));
                arboretumSize(server, world, cabinId, 1);
                cabin = registry.find(cabinId).orElseThrow();
                check(CabinArboretum.enter(player, CabinArboretum.door(cabin)).consumesAction(), "The door leads into the grove");
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                return CabinArboretum.anchor(cabin.cellIndex()).offset(0, 0, 14);
            });
            woodlandShot(context, world, centre.offset(0, 1, -13), 0, 5, "woodland-through-glass");
            woodlandShot(context, world, centre.offset(0, 60, -90), 0, 35, "woodland-from-above");
            int[][] views = {{0, 90, 0}, {-90, 0, -90}, {90, 0, 90}, {-60, -60, -135}, {60, -60, 135}};
            String[] names = {"south-forest", "west-birch", "east-flower-forest", "northwest-taiga", "northeast-snowy-taiga"};
            for (int i = 0; i < views.length; i++) {
                var view = centre.offset(views[i][0], 0, views[i][1]);
                woodlandShot(context, world, surface(view).above(16), views[i][2] + 180, 28, "woodland-" + names[i]);
            }
            woodlandShot(context, world, surface(centre.offset(-WoodlandLayout.ORCHARD_DISTANCE + 30, 0, 0)).above(24), 90, 38, "woodland-apple-orchard");
            woodlandShot(context, world, surface(centre.offset(WoodlandLayout.ORCHARD_DISTANCE - 30, 0, 0)).above(24), -90, 38, "woodland-citrus-orchard");
            WoodlandLayout.Pond pond = null;
            for (int cx = -6; cx <= 6 && pond == null; cx++) for (int cz = 2; cz <= 6 && pond == null; cz++)
                pond = WoodlandLayout.pond(Math.floorDiv(centre.getX(), WoodlandLayout.POND_GRID) + cx, Math.floorDiv(centre.getZ(), WoodlandLayout.POND_GRID) + cz);
            check(pond != null, "There is a pond south of the grove");
            woodlandShot(context, world, new BlockPos(pond.x(), pond.level() + 12, pond.z() - 12), 0, 42, "woodland-pond");
            // A landmark deep in the woodland, and its door home.
            WoodlandLayout.Landmark landmark = null;
            for (int cx = -6; cx <= 6 && landmark == null; cx++) for (int cz = -6; cz <= 6 && landmark == null; cz++)
                landmark = WoodlandLayout.landmark(Math.floorDiv(centre.getX(), WoodlandLayout.LANDMARK_GRID) + cx, Math.floorDiv(centre.getZ(), WoodlandLayout.LANDMARK_GRID) + cz);
            check(landmark != null, "There is a landmark");
            var lamp = landmark;
            var front = new BlockPos(lamp.x(), 0, lamp.z()).relative(lamp.facing(), 8).relative(lamp.facing().getClockWise(), 3);
            float towardDoor = (float) Math.toDegrees(Math.atan2(-(lamp.x() - front.getX() - .0), lamp.z() - front.getZ()));
            woodlandShot(context, world, surface(front).above(3), towardDoor, 14, "woodland-landmark");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var door = new BlockPos(lamp.x(), surface(new BlockPos(lamp.x(), 0, lamp.z())).getY() + 1, lamp.z());
                check(player.level().getBlockState(door).is(ArboretumBlocks.RETURN_DOOR), "The landmark has its door home");
                check(CabinArboretum.returnHome(player, door).consumesAction(), "The door takes the player home");
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(player.blockPosition().closerThan(CabinArboretum.world(cabin, CabinArboretum.ARRIVAL), 3), "Home is beside the grove's door");
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            });
            // Grow the grove to its last size and open it into the woodland, with four trees planted and grown.
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                for (int size = 2; size <= CabinArboretum.OPEN; size++) arboretumSize(server, world, cabinId, size);
                var cabin = registry.find(cabinId).orElseThrow();
                var state = cabin.upgrades().arboretum();
                var chosen = new java.util.ArrayList<net.minecraft.resources.Identifier>();
                for (var type : List.of(net.minecraft.world.item.Items.OAK_SAPLING, net.minecraft.world.item.Items.BIRCH_SAPLING,
                    BuiltInRegistries.ITEM.getValue(PortablePocketCabin.id("plum_sapling")), BuiltInRegistries.ITEM.getValue(PortablePocketCabin.id("apple_sapling")))) {
                    state = state.teach(CabinArboretumPlanting.id(type));
                    chosen.add(CabinArboretumPlanting.id(type));
                }
                cabin = registry.updateUpgradeState(cabinId, cabin.upgrades().withArboretum(state.select(chosen)));
                var grove = server.getLevel(CabinArboretum.LEVEL_KEY);
                CabinArboretumPlanting.applySelection(grove, cabin);
                growTrees(grove, cabin);
            });
            woodlandShot(context, world, centre.offset(0, 30, -46), 0, 32, "woodland-open-grove");
            woodlandShot(context, world, centre.offset(0, 26, 52), 180, 30, "woodland-open-grove-door-side");
            woodlandShot(context, world, centre.offset(0, 2, 30), 180, 0, "woodland-open-grove-from-the-south");
        }
    }

    private static BlockPos surface(BlockPos pos) {
        var column = WoodlandLayout.column(pos.getX(), pos.getZ());
        return new BlockPos(pos.getX(), Math.max(column.top(), column.water()), pos.getZ());
    }

    private static void woodlandShot(ClientGameTestContext context, TestSingleplayerContext world, BlockPos at, float yaw, float pitch, String name) {
        world.getServer().runOnServer(server -> {
            var player = world.getConnection().getServerPlayer();
            player.teleportTo(server.getLevel(CabinArboretum.LEVEL_KEY), at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), yaw, pitch, false);
        });
        world.getConnection().waitForClientboundPackets();
        context.waitFor(client -> client.level != null && client.level.dimension().equals(CabinArboretum.LEVEL_KEY));
        context.waitTicks(40);
        world.getConnection().waitForChunksRender();
        context.waitTicks(10);
        capture(context, name);
    }

    private static void arboretumSize(net.minecraft.server.MinecraftServer server, TestSingleplayerContext world, UUID cabinId, int level) {
        var registry = CabinRegistry.get(server);
        var player = world.getConnection().getServerPlayer();
        var cabin = registry.find(cabinId).orElseThrow();
        var requirements = CabinUpgradeCatalog.arboretumRequirements(cabin, level);
        var target = CabinUpgradeState.Target.arboretum(level);
        var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
        registry.updateUpgradeState(cabinId, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)));
        var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
        var result = CabinUpgradeService.install(registry, cabinId, player.getUUID(), target,
            registry.find(cabinId).orElseThrow().upgrades().fundRevision(), registry.worldAttunement().orElseThrow(),
            CabinUpgradeDefinitions.current(), new CabinUpgradeEffect(server, pocket), () -> CabinRegistry.flush(server));
        check(result.success(), result.message());
    }

    /** Grows every sapling in the grove into its tree, as time would. */
    private static void growTrees(net.minecraft.server.level.ServerLevel level, CabinRecord cabin) {
        var random = net.minecraft.util.RandomSource.create(cabin.cellIndex());
        for (int attempt = 0; attempt < 40; attempt++)
            for (var spot : CabinArboretum.spots(cabin)) {
                var state = level.getBlockState(spot);
                if (state.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock sapling) sapling.advanceTree(level, spot, state, random);
            }
    }

    private static void groveShot(ClientGameTestContext context, TestSingleplayerContext world, String name) {
        world.getConnection().waitForClientboundPackets();
        context.waitFor(client -> client.level != null && client.level.dimension().equals(CabinArboretum.LEVEL_KEY) && client.gui.screen() == null);
        world.getConnection().waitForChunksRender();
        context.waitTicks(20);
        capture(context, name);
    }

    private static void captureGreenhouse(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                var cabin = registry.find(cabinId).orElseThrow();
                registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.ensureCabinInterior(
                    player.level(),
                    cabin.cellIndex(),
                    cabin.palette(),
                    5
                );
                player
                    .getInventory()
                    .setItem(0, new ItemStack(CabinItems.GREENHOUSE_BOOK, 2));
                CabinUpgrades.useController(player, cabin);
                var menu = (CabinUpgradeMenu) player.containerMenu;
                check(
                    previewBook(menu, player, 0),
                    "Book previews all four purchases"
                );
                check(
                    !registry
                        .find(cabinId)
                        .orElseThrow()
                        .upgrades()
                        .greenhouse()
                        .revealed(),
                    "Preview consumes nothing"
                );
            });
            world.getConnection().waitForClientboundPackets();
            context.waitForScreen(CabinUpgradeScreen.class);
            context.waitFor(client -> ((CabinUpgradeMenu) client.player.containerMenu).booksSelected() && ((CabinUpgradeMenu) client.player.containerMenu).canInstallBook());
            capture(context, "greenhouse-book-confirmation");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu) player.containerMenu;
                check(
                    menu.clickMenuButton(
                        player,
                        CabinUpgradeMenu.BUTTON_INSTALL_BOOK
                    ),
                    "Book confirms"
                );
                var cabin = CabinRegistry.get(server)
                    .find(cabinId)
                    .orElseThrow();
                check(
                    cabin.upgrades().greenhouse().revealed() &&
                        cabin.upgrades().greenhouse().level() == 0 &&
                        menu.bookStack().getCount() == 1,
                    "One book reveals without purchasing"
                );
                menu.clickMenuButton(
                    player,
                    CabinUpgradeMenu.BUTTON_GROUP_BASE + menu.groupCount() - 2
                );
            });
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(3);
            capture(context, "greenhouse-missing-materials");
            for (int level = 1; level <= 4; level++) {
                final int targetLevel = level;
                world.getServer().runOnServer(server -> {
                    var registry = CabinRegistry.get(server);
                    var cabin = registry.find(cabinId).orElseThrow();
                    var target = CabinUpgradeState.Target.greenhouse(
                        targetLevel
                    );
                    var requirements =
                        CabinUpgradeCatalog.greenhouseRequirements(targetLevel);
                    var stacks = requirements
                        .stream()
                        .map(r ->
                            new ItemStack(
                                BuiltInRegistries.ITEM.getOptional(
                                    r.itemId()
                                ).orElseThrow(),
                                r.count()
                            )
                        )
                        .toList();
                    registry.updateUpgradeState(
                        cabinId,
                        cabin
                            .upgrades()
                            .withFund(
                                new CabinUpgradeState.Fund(
                                    target,
                                    requirements,
                                    stacks
                                )
                            )
                    );
                    var menu = (CabinUpgradeMenu) world
                        .getConnection()
                        .getServerPlayer()
                        .containerMenu;
                    menu.broadcastChanges();
                });
                world.getConnection().waitForClientboundPackets();
                context.waitTicks(3);
                if (level == 1 || level == 4) capture(
                    context,
                    "greenhouse-level-" + level + "-ready"
                );
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    var menu = (CabinUpgradeMenu) player.containerMenu;
                    check(
                        menu.clickMenuButton(
                            player,
                            CabinUpgradeMenu.BUTTON_INSTALL
                        ),
                        "Purchase asks for confirmation"
                    );
                    check(
                        menu.clickMenuButton(
                            player,
                            CabinUpgradeMenu.BUTTON_INSTALL
                        ),
                        "Fund purchases the greenhouse"
                    );
                    check(
                        CabinRegistry.get(server)
                            .find(cabinId)
                            .orElseThrow()
                            .upgrades()
                            .greenhouse()
                            .level() == targetLevel,
                        "Manual greenhouse needs no storage or automation"
                    );
                });
                world.getConnection().waitForClientboundPackets();
                context.waitTicks(3);
            }
            capture(context, "greenhouse-fully-upgraded");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                var cabin = CabinRegistry.get(server)
                    .find(cabinId)
                    .orElseThrow();
                var entrance = PocketDimension.cellCenter(
                    cabin.cellIndex()
                ).offset(CabinGreenhouse.space(cabin, 4).entrance());
                player.teleportTo(player.level(), entrance.getX() + .5, entrance.getY(), entrance.getZ() - .5, Set.of(), 0, 0, false);
                player.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, 0, 2));
                check(player.getZ() >= entrance.getZ() + 1.4, "Players walk through the 1x2 entrance onto the garden path");
                player.teleportTo(
                    player.level(),
                    entrance.getX() + .5,
                    entrance.getY(),
                    entrance.getZ() + 1.5,
                    Set.of(),
                    0,
                    12,
                    false
                );
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(5);
            capture(context, "greenhouse-garden");
        }
    }


    private static void captureEnchanting(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                player.getInventory().setItem(0, new ItemStack(CabinItems.ENCHANTING_BOOK, 2));
                CabinUpgrades.useController(player, cabin);
                var menu = (CabinUpgradeMenu) player.containerMenu;
                check(previewBook(menu, player, 0), "Enchanting book previews five purchases");
                check(menu.clickMenuButton(player, CabinUpgradeMenu.BUTTON_INSTALL_BOOK), "Enchanting book installs");
                check(registry.find(cabinId).orElseThrow().upgrades().enchanting().revealed(), "Book reveals enchanting");
                player.closeContainer();
                cabin = registry.find(cabinId).orElseThrow();
                var requirements = CabinUpgradeCatalog.enchantingRequirements(cabin, 1);
                var target = CabinUpgradeState.Target.enchanting(1);
                var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
                registry.updateUpgradeState(cabinId, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)));
                var result = CabinUpgradeService.install(registry, cabinId, player.getUUID(), target,
                    registry.find(cabinId).orElseThrow().upgrades().fundRevision(), registry.worldAttunement().orElseThrow(),
                    CabinUpgradeDefinitions.current(), new CabinUpgradeEffect(server, player.level()), () -> CabinRegistry.flush(server));
                check(result.success(), result.message());
                cabin = registry.find(cabinId).orElseThrow();
                var table = CabinEnchantmentLibrary.table(cabin);
                check(!CabinEnchanting.stations(cabin, 1).isEmpty(), "Installation supplies the three stations");
                player.teleportTo(player.level(), table.getX() + .5, table.getY(), table.getZ() + 1.5, Set.of(), 180, 20, false);
                var enchantments = player.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
                var sword = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
                sword.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Family sword"));
                sword.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 3);
                sword.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 2);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, sword);
                player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.BOOK, 4));
                check(CabinEnchantingMenu.open(player, cabin).consumesAction(), "Installed table opens the library");
            });
            waitEnchanting(context, world);
            capture(context, "enchanting-library-item-selection");
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE);
            int sharpness = enchantmentChoice(context, "Sharpness III");
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE + sharpness);
            capture(context, "enchanting-library-sacrifice-preview");
            hoverEnchantingPreview(context);
            capture(context, "enchanting-library-sacrifice-tooltip");
            enchantingButton(context, world, CabinEnchantingMenu.CONFIRM);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                check(cabin.upgrades().enchanting().known().get(net.minecraft.resources.Identifier.withDefaultNamespace("sharpness")) == 3,
                    "Sacrifice learns above the room cap");
                check(!cabin.upgrades().enchanting().known().containsKey(net.minecraft.resources.Identifier.withDefaultNamespace("unbreaking")), "Other sacrifice enchantments are not learned");
                check(player.getInventory().getItem(0).isEmpty() && player.getInventory().getItem(1).getCount() == 1, "Sacrifice and three books consumed once");
                check(cabin.upgrades().storage().sessions().isEmpty(), "Confirmation clears its durable inventory receipt");
                player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                player.getInventory().setItem(2, new ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD, 16));
                player.getInventory().setItem(3, new ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI, 32));
            });
            enchantingButton(context, world, CabinEnchantingMenu.APPLY);
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE);
            check(context.computeOnClient(client -> CabinStationClient.entries(client.player.containerMenu.containerId).size()) == 1,
                "Tier I lists only the applicable known level");
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE);
            capture(context, "enchanting-library-application-preview");
            hoverEnchantingPreview(context);
            capture(context, "enchanting-library-application-tooltip");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.getInventory().getItem(2).shrink(1);
            });
            enchantingButton(context, world, CabinEnchantingMenu.CONFIRM);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                check(player.getInventory().getItem(0).getEnchantments().isEmpty() && player.getInventory().getItem(2).getCount() == 15,
                    "Stale material previews fail without consumption");
            });
            capture(context, "enchanting-library-stale-selection");
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE);
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE);
            enchantingButton(context, world, CabinEnchantingMenu.CONFIRM);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                check(player.getInventory().getItem(0).getEnchantments().size() == 1 && player.getInventory().getItem(2).getCount() == 14
                    && player.getInventory().getItem(3).getCount() == 30, "Confirmation applies one level for one shard and two lapis");
                check(player.totalExperience == 0, "Library application leaves experience unchanged");
                var remembered = CabinEnchantmentLibrary.preview(CabinRegistry.get(server).find(cabinId).orElseThrow(),
                    CabinEnchantmentLibrary.inventory(player), new CabinEnchantmentLibrary.Source(false, 1, player.getInventory().getItem(1)),
                    net.minecraft.resources.Identifier.withDefaultNamespace("sharpness"), 1, false, player.registryAccess());
                check(remembered.ready(), "Book creation plans before interruption");
                var originalReceipt = CabinStorage.receipt(player, ItemStack.EMPTY);
                var session = new CabinStorageState.Session(player.getUUID(), remembered.afterInventory(), ItemStack.EMPTY,
                    originalReceipt.operation(), originalReceipt.delivery());
                var interrupted = CabinRegistry.get(server).find(cabinId).orElseThrow();
                CabinRegistry.get(server).updateUpgradeState(cabinId, interrupted.upgrades().withStorage(remembered.afterStorage().withSession(session)));
                CabinRegistry.flush(server);
                CabinStorage.recover(player);
                var recoveredInventory = CabinEnchantmentLibrary.inventory(player);
                CabinStorage.recover(player);
                check(ItemStack.listMatches(recoveredInventory, CabinEnchantmentLibrary.inventory(player))
                    && player.getInventory().getItem(1).is(net.minecraft.world.item.Items.ENCHANTED_BOOK), "Interrupted confirmation recovers exactly once");
                player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.BOOK));
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                player.closeContainer();
                for (int tier = 2; tier <= 5; tier++) {
                    cabin = registry.find(cabinId).orElseThrow();
                    var requirements = CabinUpgradeCatalog.enchantingRequirements(cabin, tier);
                    var target = CabinUpgradeState.Target.enchanting(tier);
                    var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
                    registry.updateUpgradeState(cabinId, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)));
                    var result = CabinUpgradeService.install(registry, cabinId, player.getUUID(), target,
                        registry.find(cabinId).orElseThrow().upgrades().fundRevision(), registry.worldAttunement().orElseThrow(),
                        CabinUpgradeDefinitions.current(), new CabinUpgradeEffect(server, player.level()), () -> CabinRegistry.flush(server));
                    check(result.success(), result.message());
                }
                cabin = registry.find(cabinId).orElseThrow();
                var library = cabin.upgrades().enchanting().learn(net.minecraft.resources.Identifier.withDefaultNamespace("binding_curse"), 1);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withEnchanting(library));
                check(player.getInventory().getItem(0).getEnchantments().size() == 1, "Upgrades leave existing enchanted items unchanged");
                check(CabinProtection.isProtected(player.level(), CabinEnchantmentLibrary.table(cabin)), "Dedicated table remains protected");
                check(!CabinProtection.isProtected(player.level(), CabinEnchantmentLibrary.table(cabin).north().west()), "Supplied anvil follows normal break rules");
                var entrance = PocketDimension.cellCenter(cabin.cellIndex()).offset(CabinEnchanting.space(cabin).entrance());
                player.teleportTo(player.level(), entrance.getX() + .5, entrance.getY(), entrance.getZ() + .5, Set.of(), 90, 0, false);
                player.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(-2, 0, 0));
                check(player.getX() <= entrance.getX() - 1.4, "Bookshelves leave the room entrance walkable at tier V");
                var installedTable = CabinEnchantmentLibrary.table(cabin);
                player.teleportTo(player.level(), installedTable.getX() + .5, installedTable.getY(), installedTable.getZ() + 1.5, Set.of(), 180, 20, false);
                CabinEnchantingMenu.open(player, registry.find(cabinId).orElseThrow());
            });
            waitEnchanting(context, world);
            enchantingButton(context, world, CabinEnchantingMenu.APPLY);
            int bookIndex = context.computeOnClient(client -> {
                var entries = CabinStationClient.entries(client.player.containerMenu.containerId);
                for (int i = 0; i < entries.size(); i++) if (entries.get(i).icon().is(net.minecraft.world.item.Items.BOOK)) return i;
                throw new AssertionError("Ordinary book target missing");
            });
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE + bookIndex);
            enchantingButton(context, world, CabinEnchantingMenu.CHOICE_BASE + enchantmentChoice(context, "Curse of Binding"));
            capture(context, "enchanting-library-curse-preview");
            context.getInput().resizeWindow(960, 720);
            capture(context, "enchanting-library-small-window");
            context.getInput().resizeWindow(1280, 800);
            enchantingButton(context, world, CabinEnchantingMenu.CONFIRM);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                check(player.getInventory().getItem(1).is(net.minecraft.world.item.Items.ENCHANTED_BOOK), "A curse is applied only through explicit selection and confirmation");
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                player.teleportTo(player.level(), PocketDimension.cellCenter(cabin.cellIndex()).getX(), PocketDimension.cellCenter(cabin.cellIndex()).getY() + 1,
                    PocketDimension.cellCenter(cabin.cellIndex()).getZ(), Set.of(), 0, 0, false);
                check(!player.containerMenu.stillValid(player), "Leaving the station invalidates the interface");
            });
            context.waitFor(client -> !(client.gui.screen() instanceof CabinEnchantingScreen));
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server); var cabin = registry.find(cabinId).orElseThrow();
                var table = CabinEnchantmentLibrary.table(cabin);
                player.teleportTo(player.level(), table.getX() + .5, table.getY(), table.getZ() + 1.5, Set.of(), 180, 20, false);
                registry.beginPacking(cabinId, cabin.owner());
                check(!CabinEnchantmentLibrary.valid(player, registry.find(cabinId).orElseThrow()), "Packing blocks actions immediately");
                registry.abortPacking(cabinId);
            });
        }
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, true);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer(); var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                cabin = registry.updateUpgradeState(cabinId, cabin.upgrades().withEnchanting(CabinEnchantingState.EMPTY.reveal()));
                var requirements = CabinUpgradeCatalog.enchantingRequirements(cabin, 1);
                var target = CabinUpgradeState.Target.enchanting(1);
                var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
                var operation = new CabinUpgradeState.Installation(UUID.randomUUID(), target, 0, 1);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)).withInstallation(operation));
                CabinEnchanting.install(player.level(), cabin, operation); registry.completeUpgradeInstallation(cabinId, operation.operationId());
                CabinEnchanting.finish(server, registry.find(cabinId).orElseThrow());
                cabin = registry.find(cabinId).orElseThrow(); var table = CabinEnchantmentLibrary.table(cabin);
                player.teleportTo(player.level(), table.getX() + .5, table.getY(), table.getZ() + 1.5, Set.of(), 0, 0, false);
                check(CabinEnchantmentLibrary.valid(player, cabin), "Residents can use the installed library");
                CabinEnchantingMenu.open(player, cabin);
                registry.removeResident(cabinId, cabin.owner(), player.getUUID());
                check(!player.containerMenu.stillValid(player), "Revoking resident access invalidates the library");
                check(!CabinEnchantingMenu.open(player, registry.find(cabinId).orElseThrow()).consumesAction(), "Guests cannot open the library");
            });
        }
    }

    private static void hoverEnchantingPreview(ClientGameTestContext context) {
        double[] position = context.computeOnClient(client -> {
            var window = client.getWindow();
            return new double[] {
                ((window.getGuiScaledWidth() - CabinEnchantingLayout.WIDTH) / 2 + CabinEnchantingLayout.DETAIL_X + 8) * window.getGuiScale(),
                ((window.getGuiScaledHeight() - CabinEnchantingLayout.HEIGHT) / 2 + CabinEnchantingLayout.PREVIEW_Y + 8) * window.getGuiScale()
            };
        });
        context.getInput().setCursorPos(position[0], position[1]);
    }
    private static void waitEnchanting(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getConnection().waitForClientboundPackets();
        context.waitFor(client -> client.gui.screen() instanceof CabinEnchantingScreen && CabinStationClient.entries(client.player.containerMenu.containerId) != null);
        context.waitTicks(3);
    }
    private static void enchantingButton(ClientGameTestContext context, TestSingleplayerContext world, int button) {
        context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, button));
        world.getConnection().waitForServerboundPackets(); world.getConnection().waitForClientboundPackets(); context.waitTicks(3);
    }
    private static int enchantmentChoice(ClientGameTestContext context, String title) {
        return context.computeOnClient(client -> {
            var entries = CabinStationClient.entries(client.player.containerMenu.containerId);
            for (int i = 0; i < entries.size(); i++) if (entries.get(i).title().contains(title)) return i;
            throw new AssertionError("Missing enchantment choice: " + title);
        });
    }
    private static void captureCrafting(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.ensureCabinInterior(
                    player.level(),
                    cabin.cellIndex(),
                    cabin.palette(),
                    5
                );
                player
                    .getInventory()
                    .setItem(0, new ItemStack(CabinItems.CRAFTING_BOOK, 2));
                CabinUpgrades.useController(player, cabin);
                var upgrades = (CabinUpgradeMenu) player.containerMenu;
                check(
                    previewBook(upgrades, player, 0),
                    "Crafting book must ask for confirmation"
                );
                check(
                    !registry
                        .find(cabinId)
                        .orElseThrow()
                        .upgrades()
                        .crafting()
                        .revealed(),
                    "Book preview must not reveal or purchase a room"
                );
                check(
                    upgrades.clickMenuButton(
                        player,
                        CabinUpgradeMenu.BUTTON_INSTALL_BOOK
                    ),
                    "Crafting book confirmation must succeed"
                );
                cabin = registry.find(cabinId).orElseThrow();
                check(
                    cabin.upgrades().crafting().revealed() &&
                        cabin.upgrades().crafting().level() == 0 &&
                        cabin.progression().rooms().isEmpty() &&
                        upgrades.bookStack().getCount() == 1,
                    "One book reveals the three levels without purchasing the room"
                );
                player.closeContainer();
                for (int level = 1; level <= 3; level++) {
                    cabin = registry.find(cabinId).orElseThrow();
                    if (level == 2) {
                        var station = CabinCrafting.stations(cabin, 2)
                            .entrySet()
                            .stream()
                            .filter(e ->
                                e
                                    .getValue()
                                    .is(
                                        net.minecraft.world.level.block.Blocks.STONECUTTER
                                    )
                            )
                            .findFirst()
                            .orElseThrow()
                            .getKey();
                        player
                            .level()
                            .setBlockAndUpdate(
                                station,
                                net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()
                            );
                        (
                            (net.minecraft.world.level.block.entity.ChestBlockEntity) player
                                .level()
                                .getBlockEntity(station)
                        ).setItem(
                            0,
                            new ItemStack(
                                net.minecraft.world.item.Items.DIAMOND,
                                5
                            )
                        );
                        player
                            .level()
                            .setBlockAndUpdate(
                                station.east(),
                                net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState()
                            );
                    }
                    var effect = new CabinUpgradeEffect(server, player.level());
                    var target = CabinUpgradeState.Target.crafting(level);
                    var requirements = CabinUpgradeCatalog.craftingRequirements(
                        cabin,
                        level
                    );
                    var offer = CabinUpgradeCatalog.offer(
                        cabin,
                        target,
                        new WorldAttunement(
                            1,
                            CabinPalette.DEFAULT.walls().profileId()
                        ),
                        CabinUpgradeDefinitions.current()
                    ).orElseThrow();
                    check(
                        effect.validate(cabin, offer).success(),
                        "Room installation must validate"
                    );
                    var stacks = requirements
                        .stream()
                        .map(r ->
                            new ItemStack(
                                BuiltInRegistries.ITEM.getOptional(
                                    r.itemId()
                                ).orElseThrow(),
                                r.count()
                            )
                        )
                        .toList();
                    var installation = new CabinUpgradeState.Installation(
                        UUID.randomUUID(),
                        target,
                        level - 1,
                        level
                    );
                    registry.updateUpgradeState(
                        cabinId,
                        cabin
                            .upgrades()
                            .withFund(
                                new CabinUpgradeState.Fund(
                                    target,
                                    requirements,
                                    stacks
                                )
                            )
                            .withInstallation(installation)
                    );
                    CabinRegistry.flush(server);
                    effect.apply(cabin, installation);
                    effect.apply(cabin, installation);
                    cabin = registry.completeUpgradeInstallation(
                        cabinId,
                        installation.operationId()
                    );
                    CabinRegistry.flush(server);
                    effect.refresh(cabin);
                }
                check(
                    cabin.progression().rooms().size() == 1,
                    "Replay must create only one crafting room"
                );
                var station = CabinCrafting.stations(cabin, 2)
                    .entrySet()
                    .stream()
                    .filter(e ->
                        e
                            .getValue()
                            .is(
                                net.minecraft.world.level.block.Blocks.STONECUTTER
                            )
                    )
                    .findFirst()
                    .orElseThrow()
                    .getKey();
                check(
                    player
                        .level()
                        .getBlockState(station.east())
                        .is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK),
                    "Only the station footprint may be replaced"
                );
                var bounds = new net.minecraft.world.phys.AABB(
                    net.minecraft.world.phys.Vec3.atLowerCornerOf(
                        PocketDimension.cellCenter(cabin.cellIndex()).offset(
                            CabinCrafting.space(cabin).minimum()
                        )
                    ),
                    net.minecraft.world.phys.Vec3.atLowerCornerOf(
                        PocketDimension.cellCenter(cabin.cellIndex()).offset(
                            CabinCrafting.space(cabin).maximum()
                        )
                    )
                ).inflate(1);
                int diamonds = player
                    .level()
                    .getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class,
                        bounds
                    )
                    .stream()
                    .filter(e ->
                        e.getItem().is(net.minecraft.world.item.Items.DIAMOND)
                    )
                    .mapToInt(e -> e.getItem().getCount())
                    .sum();
                check(
                    diamonds == 5,
                    "Interrupted station installation must deliver container contents once"
                );
                player.getInventory().clearContent();
                player
                    .getInventory()
                    .setItem(
                        0,
                        CabinCraftingGameTest.named(
                            net.minecraft.world.item.Items.OAK_PLANKS
                        )
                    );
                player
                    .getInventory()
                    .setItem(
                        1,
                        new ItemStack(
                            net.minecraft.world.item.Items.BIRCH_PLANKS,
                            8
                        )
                    );
                var entrance = PocketDimension.cellCenter(cabin.cellIndex())
                    .offset(CabinCrafting.space(cabin).entrance())
                    .west(2);
                player.teleportTo(
                    player.level(),
                    entrance.getX() + .5,
                    entrance.getY(),
                    entrance.getZ() + .5,
                    Set.of(),
                    0,
                    0,
                    false
                );
                var crafting = CabinCrafting.stations(cabin, 3)
                    .entrySet()
                    .stream()
                    .filter(e ->
                        e
                            .getValue()
                            .is(
                                net.minecraft.world.level.block.Blocks.CRAFTING_TABLE
                            )
                    )
                    .findFirst()
                    .orElseThrow()
                    .getKey();
                check(
                    CabinStation.open(player, cabin, crafting) ==
                        net.minecraft.world.InteractionResult.SUCCESS_SERVER,
                    "Manual crafting must open without storage"
                );
                var recipe = server
                    .getRecipeManager()
                    .getRecipes()
                    .stream()
                    .filter(r ->
                        r
                            .id()
                            .identifier()
                            .equals(
                                net.minecraft.resources.Identifier.withDefaultNamespace(
                                    "stick"
                                )
                            )
                    )
                    .findFirst()
                    .orElseThrow();
                var menu =
                    (net.minecraft.world.inventory.CraftingMenu) player.containerMenu;
                menu.handlePlacement(
                    false,
                    false,
                    recipe,
                    player.level(),
                    player.getInventory()
                );
                check(
                    menu
                        .getInputGridSlots()
                        .stream()
                        .filter(net.minecraft.world.inventory.Slot::hasItem)
                        .allMatch(slot ->
                            slot
                                .getItem()
                                .is(net.minecraft.world.item.Items.BIRCH_PLANKS)
                        ),
                    "Without storage fill uses ordinary inventory ingredients"
                );
                player.closeContainer();
                check(
                    player.getInventory().getItem(1).getCount() == 8,
                    "Closing returns inventory ingredients"
                );
                cabin = registry.find(cabinId).orElseThrow();
                registry.updateUpgradeState(
                    cabinId,
                    cabin
                        .upgrades()
                        .withStorage(
                            CabinStorageState.EMPTY.reveal()
                                .upgrade(1)
                                .deposit(
                                    new ItemStack(
                                        net.minecraft.world.item.Items.OAK_PLANKS,
                                        64
                                    ),
                                    64
                                )
                                .state()
                        )
                );
                cabin = registry.find(cabinId).orElseThrow();
                CabinStation.open(player, cabin, crafting);
                menu =
                    (net.minecraft.world.inventory.CraftingMenu) player.containerMenu;
                menu.handlePlacement(
                    false,
                    false,
                    recipe,
                    player.level(),
                    player.getInventory()
                );
                check(
                    menu
                        .getInputGridSlots()
                        .stream()
                        .filter(net.minecraft.world.inventory.Slot::hasItem)
                        .allMatch(
                            slot ->
                                slot
                                    .getItem()
                                    .is(
                                        net.minecraft.world.item.Items.OAK_PLANKS
                                    ) &&
                                !slot
                                    .getItem()
                                    .has(
                                        net.minecraft.core.component.DataComponents.CUSTOM_NAME
                                    )
                        ),
                    "Storage ingredients take priority over inventory"
                );
                menu.setCarried(
                    new ItemStack(net.minecraft.world.item.Items.STICK, 63)
                );
                menu.clicked(
                    0,
                    0,
                    net.minecraft.world.inventory.ContainerInput.PICKUP,
                    player
                );
                check(
                    menu.getCarried().getCount() == 63 &&
                        menu.getResultSlot().getItem().getCount() == 4,
                    "Insufficient cursor space must craft nothing"
                );
                menu.setCarried(ItemStack.EMPTY);
                menu.clicked(
                    0,
                    0,
                    net.minecraft.world.inventory.ContainerInput.PICKUP,
                    player
                );
                check(
                    menu
                        .getCarried()
                        .is(net.minecraft.world.item.Items.STICK) &&
                        menu.getCarried().getCount() == 4 &&
                        menu.getResultSlot().hasItem(),
                    "Normal result click crafts one batch then refills"
                );
                var savedInventory = new java.util.ArrayList<ItemStack>();
                for (int i = 0; i < 36; i++) {
                    savedInventory.add(player.getInventory().getItem(i).copy());
                    if (player.getInventory().getItem(i).isEmpty()) player
                        .getInventory()
                        .setItem(
                            i,
                            new ItemStack(
                                net.minecraft.world.item.Items.DIRT,
                                64
                            )
                        );
                }
                menu.clicked(
                    0,
                    0,
                    net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,
                    player
                );
                check(
                    menu.getResultSlot().hasItem() &&
                        registry
                            .find(cabinId)
                            .orElseThrow()
                            .upgrades()
                            .storage()
                            .entries()
                            .getFirst()
                            .getCount() == 60,
                    "Full inventory must consume no ingredients"
                );
                for (int i = 0; i < 36; i++) player
                    .getInventory()
                    .setItem(i, savedInventory.get(i));
                menu.clicked(
                    0,
                    0,
                    net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,
                    player
                );
                int sticks = 0;
                for (int i = 0; i < 36; i++) if (
                    player
                        .getInventory()
                        .getItem(i)
                        .is(net.minecraft.world.item.Items.STICK)
                ) sticks += player.getInventory().getItem(i).getCount();
                check(sticks == 64, "Shift-click stops after one output stack");
                check(
                    player
                        .getInventory()
                        .getItem(0)
                        .has(
                            net.minecraft.core.component.DataComponents.CUSTOM_NAME
                        ),
                    "Named ingredients stay protected"
                );
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.gui.screen() instanceof
                        net.minecraft.client.gui.screens.inventory.CraftingScreen
            );
            capture(context, "crafting-room-table-refilled");
            for (var block : List.of(
                net.minecraft.world.level.block.Blocks.LOOM,
                net.minecraft.world.level.block.Blocks.CARTOGRAPHY_TABLE,
                net.minecraft.world.level.block.Blocks.STONECUTTER,
                net.minecraft.world.level.block.Blocks.SMITHING_TABLE
            )) {
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    player.closeContainer();
                    var cabin = CabinRegistry.get(server)
                        .find(cabinId)
                        .orElseThrow();
                    check(
                        cabin.upgrades().storage().sessions().isEmpty(),
                        "Closing must settle ingredient custody"
                    );
                    player
                        .getInventory()
                        .setItem(
                            2,
                            new ItemStack(
                                BuiltInRegistries.ITEM.getOptional(
                                    net.minecraft.resources.Identifier.withDefaultNamespace(
                                        "white_banner"
                                    )
                                ).orElseThrow()
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            3,
                            new ItemStack(
                                BuiltInRegistries.ITEM.getOptional(
                                    net.minecraft.resources.Identifier.withDefaultNamespace(
                                        "red_dye"
                                    )
                                ).orElseThrow(),
                                8
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            4,
                            net.minecraft.world.item.MapItem.create(
                                player.level(),
                                0,
                                0,
                                (byte) 0,
                                true,
                                false
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            5,
                            new ItemStack(
                                net.minecraft.world.item.Items.PAPER,
                                8
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            6,
                            CabinCraftingGameTest.named(
                                net.minecraft.world.item.Items.DIAMOND_PICKAXE
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            7,
                            new ItemStack(
                                net.minecraft.world.item.Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            8,
                            new ItemStack(
                                net.minecraft.world.item.Items.NETHERITE_INGOT
                            )
                        );
                    player
                        .getInventory()
                        .setItem(
                            9,
                            new ItemStack(
                                net.minecraft.world.item.Items.STONE,
                                16
                            )
                        );
                    var position = CabinCrafting.stations(cabin, 3)
                        .entrySet()
                        .stream()
                        .filter(e -> e.getValue().is(block))
                        .findFirst()
                        .orElseThrow()
                        .getKey();
                    CabinStation.open(player, cabin, position);
                });
                world.getConnection().waitForClientboundPackets();
                context.waitTicks(3);
                context.runOnClient(client ->
                    client.gui.toastManager().clear()
                );
                capture(
                    context,
                    "crafting-room-" +
                        BuiltInRegistries.BLOCK.getKey(block).getPath()
                );
                context.runOnClient(client -> {
                    var entries = CabinStationClient.entries(
                        client.player.containerMenu.containerId
                    );
                    int index = -1;
                    for (int i = 0; i < entries.size(); i++) if (
                        entries.get(i).available()
                    ) {
                        index = i;
                        break;
                    }
                    check(
                        index >= 0,
                        "Station panel must offer a fillable operation"
                    );
                    client.gameMode.handleInventoryButtonClick(
                        client.player.containerMenu.containerId,
                        10000 + index
                    );
                });
                world.getConnection().waitForServerboundPackets();
                world.getConnection().waitForClientboundPackets();
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    var menu = player.containerMenu;
                    int result =
                        block == net.minecraft.world.level.block.Blocks.LOOM ||
                        block ==
                            net.minecraft.world.level.block.Blocks.SMITHING_TABLE
                            ? 3
                            : block ==
                                net.minecraft.world.level.block.Blocks.CARTOGRAPHY_TABLE
                              ? 2
                              : 1;
                    check(
                        menu.getSlot(result).hasItem(),
                        "Operation selection must fill inputs and expose a vanilla result"
                    );
                    if (
                        block ==
                        net.minecraft.world.level.block.Blocks.SMITHING_TABLE
                    ) check(
                        menu
                            .getSlot(1)
                            .getItem()
                            .has(
                                net.minecraft.core.component.DataComponents.CUSTOM_NAME
                            ),
                        "Explicit selection must allow a named smithing target"
                    );
                    menu.clicked(
                        result,
                        0,
                        net.minecraft.world.inventory.ContainerInput.PICKUP,
                        player
                    );
                    check(
                        !menu.getCarried().isEmpty(),
                        "Result click must craft the selected operation"
                    );
                    if (
                        block ==
                        net.minecraft.world.level.block.Blocks.SMITHING_TABLE
                    ) check(
                        menu
                            .getCarried()
                            .is(
                                net.minecraft.world.item.Items.NETHERITE_PICKAXE
                            ) &&
                            menu
                                .getCarried()
                                .has(
                                    net.minecraft.core.component.DataComponents.CUSTOM_NAME
                                ),
                        "Smithing must preserve the chosen named target"
                    );
                });
                world.getConnection().waitForClientboundPackets();
                context.runOnClient(client ->
                    client.gui.toastManager().clear()
                );
                capture(
                    context,
                    "crafting-room-" +
                        BuiltInRegistries.BLOCK.getKey(block).getPath() +
                        "-selected"
                );
            }
            context.getInput().resizeWindow(960, 720);
            context.waitTicks(3);
            capture(context, "crafting-room-smithing-narrow");
            context.getInput().resizeWindow(1280, 800);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                registry.beginPacking(cabinId, cabin.owner());
                check(
                    !CabinStation.beforeClick(player.containerMenu, player),
                    "Packing must immediately block station actions"
                );
                player.closeContainer();
                registry.abortPacking(cabinId);
                cabin = registry.find(cabinId).orElseThrow();
                var crafting = CabinCrafting.stations(cabin, 3)
                    .entrySet()
                    .stream()
                    .filter(e ->
                        e
                            .getValue()
                            .is(
                                net.minecraft.world.level.block.Blocks.CRAFTING_TABLE
                            )
                    )
                    .findFirst()
                    .orElseThrow()
                    .getKey();
                CabinStation.open(player, cabin, crafting);
                player.setPos(
                    PocketDimension.cellCenter(cabin.cellIndex()).getX() + .5,
                    PocketDimension.cellCenter(cabin.cellIndex()).getY() + 1,
                    PocketDimension.cellCenter(cabin.cellIndex()).getZ() + .5
                );
                check(
                    !CabinStation.beforeClick(player.containerMenu, player),
                    "Leaving the room must immediately block station actions"
                );
                player.closeContainer();
            });
        }
    }

    private static void captureMailbox(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                var site = cabin.exterior().orElseThrow();
                ExteriorCabin.place(server.overworld(), site, cabin.palette());
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(id, cabin.owner(), 3, 5, 21);
                cabin = registry.updateUpgradeState(id, cabin.upgrades().withStorage(CabinStorageState.EMPTY.reveal().upgrade(1)));
                check(!CabinMailbox.installed(server, cabin), "Storage alone gives no mailbox");
                var target = CabinUpgradeState.Target.lounge();
                var requirements = CabinUpgradeCatalog.groups(cabin, registry.worldAttunement().orElseThrow(), CabinUpgradeDefinitions.current())
                    .stream().flatMap(g -> g.panels().stream()).filter(p -> p.target().equals(target)).findFirst().orElseThrow().requirements();
                var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
                var operation = new CabinUpgradeState.Installation(UUID.randomUUID(), target, 0, 1);
                registry.updateUpgradeState(id, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)).withInstallation(operation));
                CabinLounge.install(player.level(), cabin);
                cabin = registry.completeUpgradeInstallation(id, operation.operationId());
                CabinStorage.placeControl(player.level(), cabin, 5);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
                var post = ExteriorCabin.frontStep(site).above();
                player.teleportTo(server.overworld(), post.getX() + .5, post.getY(), post.getZ() + .5, Set.of(), 0, 0, false);
            });
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(35);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var site = CabinRegistry.get(server).find(id).orElseThrow().exterior().orElseThrow();
                var address = new CabinMailbox.Address(id, server.overworld(), CabinMailbox.exterior(site), CabinMailbox.Access.EXTERIOR);
                check(address.resolve(player, true) == null, "Nobody can read mail outside");
                check(CabinMailbox.open(player, address, false).consumesAction(), "The exterior mailbox opens at " + player.blockPosition() + " with " + server.overworld().getBlockState(address.pos()));
                player.containerMenu.clicked(36, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                check(player.getInventory().getItem(0).getCount() == 3, "The preview does not take the selected stack");
            });
            context.waitFor(client -> client.player.containerMenu instanceof CabinMailbox menu && menu.getSlot(2).hasItem());
            capture(context, "cabin-mailbox-delivery");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.containerMenu.clicked(6, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                check(player.getInventory().getItem(0).isEmpty(), "Sending removes one stack");
                player.closeContainer();
                var cabin = CabinRegistry.get(server).find(id).orElseThrow();
                var control = CabinStorage.control(cabin);
                player.teleportTo(server.getLevel(PocketDimension.LEVEL_KEY), control.getX() + .5, control.getY(),
                    control.getZ() + 1.5, Set.of(), 180, 0, false);
                CabinStorage.open(player, cabin);
            });
            context.waitFor(client -> client.gui.screen() instanceof CabinStorageScreen
                && client.player.containerMenu instanceof CabinStorageMenu menu && menu.inbox());
            context.runOnClient(client -> ((CabinStorageScreen) client.gui.screen()).select(
                (int) net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                    .filter(tab -> tab.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).count() + 2));
            capture(context, "cabin-mailbox-storage");
            context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, 2));
            context.waitFor(client -> client.player.containerMenu instanceof CabinMailbox menu && menu.getSlot(0).hasItem());
            capture(context, "cabin-mailbox-inbox");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.containerMenu.clicked(0, 1, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                var storage = CabinRegistry.get(server).find(id).orElseThrow().upgrades().storage();
                check(storage.mail().contents().getFirst().getCount() == 2 && storage.stacks().isEmpty()
                    && storage.sessions().isEmpty() && player.getInventory().getItem(0).getCount() == 1,
                    "Only the selected amount moves from mail to the owner");

                player.closeContainer();
                var neighbor = CabinRegistry.get(server).create(UUID.randomUUID());
                var data = CabinLoungeData.get(server);
                check(data.invite(id, neighbor.uuid(), 0), "Create lounge invitation");
                int index = data.accept(id, "Robin", neighbor.uuid(), "Ash", 1);
                var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
                CabinLoungeRoom.ensure(pocket, index, data.hall(index));
                var center = CabinLoungeRoom.center(index);
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.teleportTo(pocket, center.getX() - 3.5, center.getY() + 1,
                    center.getZ() + .5, Set.of(), 180, 5, false);
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(25);
            capture(context, "cabin-mailbox-lounge");
        }
    }

    private static void captureHerd(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world,false);
            world.getServer().runOnServer(server -> {
                var registry=CabinRegistry.get(server);
                var player=world.getConnection().getServerPlayer();
                var cabin=registry.find(id).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(),cabin,5);
                cabin=registry.expandGeneralSpace(id,cabin.owner(),3,5,21);
                registry.updateUpgradeState(id,cabin.upgrades().withGreenhouse(CabinGreenhouseState.EMPTY.reveal()));
                for(int tier=1;tier<=2;tier++)
                    install(server,player,id,CabinUpgradeState.Target.greenhouse(tier),CabinUpgradeCatalog.greenhouseRequirements(tier));
                cabin=registry.find(id).orElseThrow();
                var apiary=Apiary.EMPTY.plant(0,1,1).plant(1,2,1).plant(2,3,1).plant(3,4,1)
                    .add(java.util.Collections.nCopies(3,net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant.create(30)),2,1);
                var storage=new CabinStorageState(true,1,List.of(new ItemStack(Items.OAK_PLANKS,64),
                    new ItemStack(Items.IRON_INGOT,64),new ItemStack(Items.SPRUCE_PLANKS,32),
                    new ItemStack(Items.HAY_BLOCK,16),new ItemStack(Items.WHEAT,10)))
                    .withAutomation(CabinAutomationState.EMPTY.install("FARM_COW").install("FARM_FEEDING"));
                registry.updateUpgradeState(id,cabin.upgrades().withStorage(storage).withLivestock(LivestockState.EMPTY.apiary(apiary)));
                player.closeContainer();
                check(AutomationMenu.open(player,id,AutomationMenu.GARDEN,null),"Open Farm");
            });
            context.waitFor(c -> c.gui.screen() instanceof AutomationScreen);
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,AutomationMenu.FARM));
            context.waitFor(c -> c.player.containerMenu instanceof LivestockMenu);
            java.util.function.IntConsumer click = slot -> {
                context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId,slot,0,
                    net.minecraft.world.inventory.ContainerInput.PICKUP,c.player));
                world.getConnection().waitForServerboundPackets();
                world.getConnection().waitForClientboundPackets();
                context.waitTicks(4);
            };
            for(int i=0;i<4;i++) click.accept(10);
            for(int i=0;i<4;i++) click.accept(13);
            click.accept(18);
            world.getServer().runOnServer(server -> {
                var player=world.getConnection().getServerPlayer();
                var cabin=CabinRegistry.get(server).find(id).orElseThrow();
                var p=cabin.upgrades().livestock().pen(LivestockState.Kind.COW);
                check(p.tier()==2 && p.improvements()==2 && p.enabled(LivestockState.Action.FEEDING),"Room controls");
                var cow=net.minecraft.world.entity.EntityTypes.COW.create(server.overworld(),net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                cow.snapTo(0,100,0,45,0);
                server.overworld().addFreshEntity(cow);
                Livestock.receive(player,cabin,List.of(cow));
                check(player.level().getEntity(cow.getUUID())!=null,"Cow transfer");
            });
            click.accept(15);
            capture(context,"cabin-automation-herd-board");
            click.accept(7);
            capture(context,"cabin-automation-herd-apiary");
            world.getServer().runOnServer(server -> {
                var player=world.getConnection().getServerPlayer();
                var cabin=CabinRegistry.get(server).find(id).orElseThrow();
                player.closeContainer();
                var pos=LivestockRoom.door(cabin,LivestockState.Kind.COW);
                check(LivestockRoom.use(player,pos)==net.minecraft.world.InteractionResult.SUCCESS_SERVER,"Enter livestock room");
                player.setXRot(10);
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(24);
            capture(context,"cabin-automation-herd-pasture");
            world.getServer().runOnServer(server -> {
                var player=world.getConnection().getServerPlayer();
                var cabin=CabinRegistry.get(server).find(id).orElseThrow();
                var pos=Apiary.pos(cabin,0,false);
                player.teleportTo(player.level(),pos.getX()+4.4,pos.getY()-2,pos.getZ()+.5,Set.of(),90,-12,false);
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(24);
            capture(context,"cabin-automation-herd-baskets");
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(8);
        }
    }

    private static void captureAlchemy(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world,false);
            world.getServer().runOnServer(server -> {
                var registry=CabinRegistry.get(server);
                var player=world.getConnection().getServerPlayer();
                var cabin=registry.find(id).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(),cabin,5);
                cabin=registry.expandGeneralSpace(id,cabin.owner(),3,5,21);
                registry.updateUpgradeState(id,cabin.upgrades().withGreenhouse(CabinGreenhouseState.EMPTY.reveal()));
                install(server,player,id,CabinUpgradeState.Target.greenhouse(1),CabinUpgradeCatalog.greenhouseRequirements(1));
                var storage=new CabinStorageState(true,1,List.of(new ItemStack(Items.BLACKSTONE,64),
                    new ItemStack(Items.AMETHYST_SHARD,64),new ItemStack(Items.GLOWSTONE_DUST,16),
                    new ItemStack(Items.SHROOMLIGHT,4),new ItemStack(Items.WARPED_FUNGUS,4),
                    new ItemStack(Items.BONE_MEAL,32),new ItemStack(Items.NETHER_WART,32)))
                    .withAutomation(CabinAutomationState.EMPTY.install(AlchemicalGarden.BOOK).install(AlchemicalGarden.AUTO));
                registry.updateUpgradeState(id,registry.find(id).orElseThrow().upgrades().withStorage(storage));
                player.closeContainer();
                check(AutomationMenu.open(player,id,AutomationMenu.GARDEN,null),"Open Farm");
            });
            java.util.function.IntConsumer click = button -> {
                context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,button));
                context.waitTicks(6);
            };
            context.waitFor(c -> c.gui.screen() instanceof AutomationScreen);
            capture(context,"cabin-automation-alchemy-farm");
            click.accept(AutomationMenu.ALCHEMY);
            context.waitFor(c -> c.gui.screen() instanceof AlchemyScreen);
            click.accept(AlchemyMenu.BUY);
            click.accept(AlchemyMenu.BUY);
            capture(context,"cabin-automation-alchemy-setup");
            click.accept(AlchemyMenu.PLANT);
            click.accept(AlchemyMenu.PLANT);
            click.accept(AlchemyMenu.RUN);
            click.accept(AlchemyMenu.TOGGLE);
            capture(context,"cabin-automation-alchemy-growing");
            world.getServer().runOnServer(server -> {
                var registry=CabinRegistry.get(server);
                var player=world.getConnection().getServerPlayer();
                player.closeContainer();
                var cabin=registry.find(id).orElseThrow();
                check(cabin.upgrades().greenhouse().garden().plots().getFirst().auto(),"Started automatic growth");
                var plots=new java.util.ArrayList<AlchemicalGarden.Plot>();
                for(int i=0;i<12;i++){
                    int k=i/2%4;
                    plots.add(new AlchemicalGarden.Plot(1<<k,k,false,0,AlchemicalGarden.Culture.values()[k].min));
                }
                var change=new AlchemicalGarden.Change(new AlchemicalGarden(5,plots,java.util.Map.of()),cabin.upgrades().storage());
                cabin=registry.updateUpgradeState(id,change.apply(cabin.upgrades()));
                AlchemicalGarden.display(player.level(),cabin,server.overworld().getGameTime());
                var pos=AlchemicalGarden.position(cabin,4);
                player.teleportTo(player.level(),pos.getX()+3.6,pos.getY()-1,pos.getZ(),Set.of(),90,2,false);
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(24);
            capture(context,"cabin-automation-alchemy-room");
        }
    }

    private static void captureBrewing(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(cabin.upgrades().storage().reveal())
                    .withBrewing(CabinBrewingState.EMPTY.reveal()));
                install(server, player, cabinId, CabinUpgradeState.Target.brewing(1),
                    CabinUpgradeCatalog.brewingRequirements(registry.find(cabinId).orElseThrow(),1));
                cabin = registry.find(cabinId).orElseThrow();
                var stand = CabinBrewing.stands(cabin,1).getFirst();
                player.teleportTo(player.level(), stand.getX()+2.5,stand.getY()-1,stand.getZ()+.5,Set.of(),90,8,false);
                player.getInventory().add(new ItemStack(Items.GLASS_BOTTLE,3));
                player.getInventory().add(new ItemStack(Items.BLAZE_POWDER));
                player.getInventory().add(new ItemStack(Items.NETHER_WART));
                player.getInventory().add(new ItemStack(Items.GLISTERING_MELON_SLICE));
                player.closeContainer();
                check(BrewingMenu.open(player,cabinId,0,false),"Manual brewing opens before storage");
            });
            java.util.function.IntConsumer click = button -> {
                context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,button));
                context.waitTicks(6);
            };
            context.waitFor(c -> c.gui.screen() instanceof BrewingScreen);
            context.waitFor(c -> ((BrewingMenu)c.player.containerMenu).on(BrewingMenu.Field.VALID));
            capture(context,"cabin-brewing-manual");
            click.accept(BrewingMenu.FILL);
            click.accept(BrewingMenu.VANILLA);
            context.waitFor(c -> c.player.containerMenu instanceof net.minecraft.world.inventory.BrewingStandMenu);
            capture(context,"cabin-brewing-stand");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                var registry = CabinRegistry.get(server);
                install(server, player, cabinId, CabinUpgradeState.Target.storage(1), CabinUpgradeCatalog.storageRequirements(1));
                var cabin = registry.find(cabinId).orElseThrow();
                install(server, player, cabinId, CabinUpgradeState.Target.brewing(2), CabinUpgradeCatalog.brewingRequirements(cabin,2));
                cabin = registry.find(cabinId).orElseThrow();
                var potion=BrewingRecipes.of(player.level()).routes.get(PortablePocketCabin.id("brew/potion/healing")).output();
                var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.AMETHYST_SHARD,32),
                    new ItemStack(Items.GLASS_BOTTLE,6),new ItemStack(Items.BLAZE_POWDER),new ItemStack(Items.NETHER_WART,2),
                    new ItemStack(Items.GLISTERING_MELON_SLICE,2),potion,potion,potion))
                    .withAutomation(CabinAutomationState.EMPTY.install(BrewingPlans.BOOK));
                registry.updateUpgradeState(cabinId,cabin.upgrades().withStorage(storage));
                check(AutomationMenu.open(player,cabinId,AutomationMenu.CRAFT,null),"Central panel opens");
            });
            context.waitFor(c -> c.gui.screen() instanceof AutomationScreen);
            capture(context,"cabin-brewing-access");
            click.accept(AutomationMenu.BREW);
            context.waitFor(c -> c.gui.screen() instanceof BrewingScreen);
            click.accept(BrewingMenu.BUY);
            click.accept(BrewingMenu.BUY);
            click.accept(BrewingMenu.DEPOSIT);
            capture(context,"cabin-brewing-pledge");
            click.accept(BrewingMenu.DEPOSIT);
            click.accept(BrewingMenu.MODE);
            context.waitFor(c -> ((BrewingMenu)c.player.containerMenu).on(BrewingMenu.Field.JOB));
            context.waitTicks(45);
            capture(context,"cabin-brewing-stock");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                var registry = CabinRegistry.get(server);
                for (int tier=3;tier<=5;tier++) install(server,player,cabinId,CabinUpgradeState.Target.brewing(tier),
                    CabinUpgradeCatalog.brewingRequirements(registry.find(cabinId).orElseThrow(),tier));
                var cabin = registry.find(cabinId).orElseThrow();
                var level = player.level();
                var shelf = (net.minecraft.world.level.block.entity.ShelfBlockEntity)level.getBlockEntity(CabinBrewing.display(cabin));
                var recipes = BrewingRecipes.of(level);
                int i=0;
                for (var name : List.of("healing","swiftness","poison"))
                    shelf.setItem(i++,recipes.routes.get(PortablePocketCabin.id("brew/potion/"+name)).output().copy());
                shelf.setChanged();
                var entrance = PocketDimension.cellCenter(cabin.cellIndex()).offset(CabinBrewing.space(cabin).entrance());
                player.teleportTo(level,entrance.getX()+.5,entrance.getY(),entrance.getZ()+.3,Set.of(),180,5,false);
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(24);
            capture(context,"cabin-brewing-room");
        }
    }

    private static void captureKitchenControls(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(cabin.upgrades().storage().reveal())
                    .withKitchen(CabinKitchenState.EMPTY.reveal()));
                install(server, player, cabinId, CabinUpgradeState.Target.storage(1), CabinUpgradeCatalog.storageRequirements(1));
                install(server, player, cabinId, CabinUpgradeState.Target.kitchen(),
                    CabinUpgradeCatalog.kitchenRequirements(registry.find(cabinId).orElseThrow()));
                cabin = registry.find(cabinId).orElseThrow();
                check(cabin.upgrades().kitchen().level() == 1, "The kitchen installs through Cabin Upgrades");
                var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.AMETHYST_SHARD,32),
                    new ItemStack(Items.IRON_INGOT,32),KitchenProductionGameTest.stack("vegetable_soup",10)))
                    .withAutomation(CabinAutomationState.EMPTY.install(KitchenPlans.KITCHEN).install(KitchenPlans.BUTCHERY));
                registry.updateUpgradeState(cabinId,cabin.upgrades().withStorage(storage));
                player.closeContainer();
                check(AutomationMenu.open(player,cabinId,AutomationMenu.CRAFT,null),"Open automation");
            });
            java.util.function.IntConsumer click = button -> {
                context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,button));
                context.waitTicks(6);
            };
            context.waitFor(c -> c.gui.screen() instanceof AutomationScreen);
            capture(context,"cabin-automation-kitchen-access");
            click.accept(AutomationMenu.KITCHEN);
            context.waitFor(c -> c.gui.screen() instanceof KitchenScreen);
            click.accept(KitchenMenu.BUY);
            capture(context,"cabin-automation-kitchen-upgrades");
            click.accept(KitchenMenu.BUY);
            click.accept(KitchenMenu.BUY);
            click.accept(KitchenMenu.BUY);
            for (int i=0;i<8;i++) click.accept(KitchenMenu.BUY_MEAT);
            click.accept(KitchenMenu.FOOD);
            context.waitFor(c -> ((KitchenMenu)c.player.containerMenu).on(KitchenMenu.Field.VALID));
            click.accept(KitchenMenu.DEPOSIT);
            capture(context,"cabin-automation-kitchen-deposit");
            click.accept(KitchenMenu.DEPOSIT);
            capture(context,"cabin-automation-kitchen-season-off");
            click.accept(KitchenMenu.SEASON);
            context.waitFor(c -> ((KitchenMenu)c.player.containerMenu).on(KitchenMenu.Field.SEASONED));
            capture(context,"cabin-automation-kitchen-season-on");
            click.accept(KitchenMenu.MODE);
            context.waitFor(c -> ((KitchenMenu)c.player.containerMenu).on(KitchenMenu.Field.JOB));
            capture(context,"cabin-automation-kitchen-stock");
            click.accept(KitchenMenu.RETURN);
            click.accept(KitchenMenu.RETURN);
            click.accept(KitchenMenu.MEAT);
            click.accept(KitchenMenu.TOGGLE);
            click.accept(KitchenMenu.MIN_UP);
            click.accept(KitchenMenu.BLOOD);
            capture(context,"cabin-automation-kitchen-butchery");
            world.getServer().runOnServer(server -> {
                var storage=CabinRegistry.get(server).find(cabinId).orElseThrow().upgrades().storage();
                var plans=storage.automation().policy().kitchen();
                check(plans.tier()==2 && plans.butcher()==4 && plans.slots().isEmpty() && storage.automation().jobs().isEmpty()
                    && storage.count(KitchenProductionGameTest.stack("vegetable_soup",1))==10,"Kitchen upgrades and refund");
                check(plans.animals().values().stream().anyMatch(a -> a.enabled() && a.keep()==1 && a.blood()),"Butchery controls");
                world.getConnection().getServerPlayer().closeContainer();
            });
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> CookbookScreen.open());
            context.waitForScreen(CookbookScreen.class);
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> ((CookbookScreen)client.gui.screen()).select(KitchenProductionGameTest.SOUP));
            context.getInput().setCursorPos(700,95);
            capture(context,"cabin-automation-kitchen-cookbook-tooltip");
            context.getInput().setCursorPos(0,0);
            context.runOnClient(client -> client.gui.setScreen(null));
        }
    }

    private static void captureGear(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world,false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(),cabin,5);
                cabin=registry.expandGeneralSpace(id,cabin.owner(),3,5,21);
                cabin=registry.updateUpgradeState(id,cabin.upgrades().withEnchanting(CabinEnchantingState.EMPTY.reveal()));
                for (int tier=1;tier<=5;tier++) {
                    var requirements=CabinUpgradeCatalog.enchantingRequirements(cabin,tier);
                    var target=CabinUpgradeState.Target.enchanting(tier);
                    var stacks=requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(),r.count())).toList();
                    var operation=new CabinUpgradeState.Installation(UUID.randomUUID(),target,tier-1,tier);
                    registry.updateUpgradeState(id,cabin.upgrades().withFund(new CabinUpgradeState.Fund(target,requirements,stacks)).withInstallation(operation));
                    CabinEnchanting.install(player.level(),cabin,operation);
                    cabin=registry.completeUpgradeInstallation(id,operation.operationId());
                    CabinEnchanting.finish(server,cabin);
                }
                var library = new CabinEnchantingState(true,5,java.util.Map.of(
                    net.minecraft.resources.Identifier.parse("minecraft:efficiency"),5,
                    net.minecraft.resources.Identifier.parse("minecraft:unbreaking"),3));
                var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.AMETHYST_SHARD,32),
                    new ItemStack(Items.IRON_INGOT,16),new ItemStack(Items.LAPIS_LAZULI,64),new ItemStack(Items.DIAMOND_PICKAXE)))
                    .withAutomation(CabinAutomationState.EMPTY.installLoadoutBook().install(GearPlans.ROOM).install(GearPlans.REPAIR));
                var upgrades = cabin.upgrades().withStorage(storage).withEnchanting(library);
                cabin = registry.updateUpgradeState(id,upgrades);
                var table=CabinEnchantmentLibrary.table(cabin);
                player.teleportTo(player.level(),table.getX()+2.85,table.getY(),table.getZ()+.5,Set.of(),90,12,false);
                player.getInventory().clearContent();
                player.getInventory().setItem(0,new ItemStack(Items.DIAMOND_PICKAXE));
                player.getInventory().setItem(39,new ItemStack(Items.IRON_HELMET));
                check(AutomationMenu.open(player,id,AutomationMenu.CRAFT,null),"Open automation");
            });
            java.util.function.IntConsumer click = button -> {
                context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,button));
                context.waitTicks(6);
            };
            context.waitFor(c -> c.gui.screen() instanceof AutomationScreen);
            click.accept(AutomationMenu.GEAR);
            context.waitFor(c -> c.gui.screen() instanceof GearScreen);
            click.accept(GearMenu.BUY);
            capture(context,"cabin-automation-gear-upgrades");
            click.accept(GearMenu.BUY);
            click.accept(GearMenu.ANVIL);
            click.accept(GearMenu.ANVIL);
            click.accept(GearMenu.TEMPLATES);
            click.accept(GearMenu.EDIT);
            click.accept(GearMenu.ADD);
            click.accept(GearMenu.CHOICE_BACK);
            click.accept(GearMenu.ADD);
            context.waitFor(c -> ((GearMenu)c.player.containerMenu).get(GearMenu.Field.LEVELS)==2);
            capture(context,"cabin-automation-gear-editor");
            click.accept(GearMenu.SAVE);
            click.accept(GearMenu.ORDER);
            context.waitFor(c -> ((GearMenu)c.player.containerMenu).get(GearMenu.Field.PROGRESS)>0);
            capture(context,"cabin-automation-gear-order");
            world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().closeContainer());
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(22);
            capture(context,"cabin-automation-gear-table");
            world.getServer().runOnServer(server -> {
                var player=world.getConnection().getServerPlayer();
                var cabin=CabinRegistry.get(server).find(id).orElseThrow();
                var table=CabinEnchantmentLibrary.table(cabin);
                check(!player.level().getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class,
                    new net.minecraft.world.phys.AABB(table.above())).isEmpty(),"Active table shows equipment");
                check(GearMenu.open(player,id,false),"Inspect running template");
            });
            context.waitFor(c -> c.gui.screen() instanceof GearScreen);
            click.accept(GearMenu.CANCEL);
            click.accept(GearMenu.MODE);
            capture(context,"cabin-automation-gear-stock");
            click.accept(GearMenu.UPGRADES);
            click.accept(GearMenu.REPAIRS);
            context.waitFor(c -> c.gui.screen() instanceof LoadoutScreen);
            context.runOnClient(c -> {
                for (int slot : new int[]{41,80}) c.gameMode.handleContainerInput(c.player.containerMenu.containerId,slot,0,
                    net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,c.player);
            });
            click.accept(LoadoutMenu.REPAIR);
            context.runOnClient(c -> {
                for (int slot : new int[]{0,39,39}) c.gameMode.handleContainerInput(c.player.containerMenu.containerId,slot,0,
                    net.minecraft.world.inventory.ContainerInput.PICKUP,c.player);
            });
            context.waitFor(c -> ((LoadoutMenu)c.player.containerMenu).threshold(39)==50);
            capture(context,"cabin-automation-gear-repairs");
            click.accept(LoadoutMenu.SAVE);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var s=CabinRegistry.get(server).find(id).orElseThrow().upgrades().storage().automation();
                check(s.profile(player.getUUID()).repairs().equals(java.util.Map.of(0,25,39,50)),"Player-specific repair settings");
                check(s.policy().gear().at(0).mode()==ProductionPolicy.STOCK,"Stock template persists");
                check(CabinAutomation.execute(player,"unlock enchant")==0,"No command unlock for gear");
            });
        }
    }

    private static void captureAutomation(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world,false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.COAL,32),new ItemStack(Items.TORCH,44)))
                    .withAutomation(CabinAutomationState.EMPTY.install("craft"));
                var upgrades = cabin.upgrades().withStorage(storage).withCrafting(new CabinCraftingState(true,1));
                registry.updateUpgradeState(id,upgrades);
                var table = CabinCrafting.stations(cabin,1).keySet().iterator().next();
                player.level().setBlockAndUpdate(table,net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState());
                CabinStorage.placeControl(player.level(),cabin,3);
                player.awardStat(net.minecraft.stats.Stats.ITEM_CRAFTED.get(Items.TORCH),4);
                CabinStorage.open(player,registry.find(id).orElseThrow());
            });
            context.waitFor(c -> c.gui.screen() instanceof CabinStorageScreen);
            context.runOnClient(c -> ((CabinStorageScreen)c.gui.screen()).select((int)net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                .filter(t -> t.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).count()+2));
            context.waitTicks(5);
            capture(context,"cabin-automation-access");
            java.util.function.IntConsumer click = button -> {
                context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,button));
                context.waitTicks(6);
            };
            click.accept(4);
            context.waitFor(c -> c.gui.screen() instanceof AutomationScreen);
            context.waitFor(c -> ((AutomationMenu)c.player.containerMenu).get(AutomationMenu.Field.COST)==20);
            click.accept(AutomationMenu.LEARN);
            capture(context,"cabin-automation-learn");
            click.accept(AutomationMenu.LEARN);
            click.accept(AutomationMenu.MODE);
            click.accept(AutomationMenu.SELECT);
            context.waitFor(c -> ((AutomationMenu)c.player.containerMenu).on(AutomationMenu.Field.JOB));
            context.waitTicks(10);
            capture(context,"cabin-automation-stock");
            click.accept(AutomationMenu.STORAGE);
            click.accept(AutomationMenu.LOCK);
            click.accept(AutomationMenu.LOCK);
            click.accept(AutomationMenu.MIN_UP+AutomationMenu.LARGE);
            capture(context,"cabin-automation-protection");
            click.accept(AutomationMenu.SMELT);
            capture(context,"cabin-automation-locked");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(id).orElseThrow();
                var storage = cabin.upgrades().storage();
                check(ProductionQueue.count(storage,new ItemStack(Items.TORCH))==24,"Learn consumes exactly 20 torches");
                check(storage.automation().policy().locks().get(ProductionPolicy.id(new ItemStack(Items.COAL)))==2,
                    "Storage protection persists");
                player.closeContainer();
                var recipe = ProductionRecipe.lookup(server,net.minecraft.resources.Identifier.parse("minecraft:iron_ingot_from_smelting_raw_iron"));
                var policy = storage.automation().policy().recipe(recipe.key(),new ProductionPolicy.Rule(ProductionPolicy.id(recipe.result())))
                    .checked(server.overworld().getGameTime());
                var state = storage.automation().install("smelt").policy(policy).jobs(List.of(recipe.job(8).progress(8,80)));
                var stocked = storage.deposit(new ItemStack(Items.RAW_IRON,8),8).state()
                    .deposit(new ItemStack(Items.CHARCOAL),1).state().withAutomation(state);
                var upgraded = cabin.upgrades().withStorage(stocked).withSmelting(new CabinSmeltingState(true,1));
                CabinRegistry.get(server).updateUpgradeState(id,upgraded);
                var furnace = CabinSmelting.stations(cabin,1).keySet().iterator().next();
                player.level().setBlockAndUpdate(furnace,net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState());
                check(AutomationMenu.open(player,id,AutomationMenu.SMELT,null),"Open the smelting controls");
            });
            context.waitFor(c -> c.player.containerMenu instanceof AutomationMenu m && m.on(AutomationMenu.Field.STEP));
            context.waitTicks(4);
            capture(context,"cabin-automation-smelting");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                CabinStorage.open(player,CabinRegistry.get(server).find(id).orElseThrow());
            });
            context.waitFor(c -> c.gui.screen() instanceof CabinStorageScreen);
            context.runOnClient(c -> ((CabinStorageScreen)c.gui.screen()).select((int)net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                .filter(t -> t.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).count()+4));
            context.waitTicks(5);
            capture(context,"cabin-automation-protected-filter");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
            });
        }
    }

    private static void captureLiquids(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.BUCKET,4),
                    new ItemStack(Items.IRON_PICKAXE),new ItemStack(Items.IRON_PICKAXE)));
                registry.updateUpgradeState(id,cabin.upgrades().withStorage(storage));
                CabinStorage.placeControl(player.level(),cabin,3);
                player.getInventory().clearContent();
                player.getInventory().setItem(7,new ItemStack(CabinItems.LIQUID_STORAGE_BOOK,2));
            });
            open(context,world,id);
            selectBooks(context,world);
            inputBook(context,world,7);
            capture(context,"cabin-books-liquid-storage");
            installBook(context,world);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu)player.containerMenu;
                check(!menu.clickMenuButton(player,CabinUpgradeMenu.BUTTON_INSTALL_BOOK) && menu.bookStack().getCount()==1,
                    "Duplicate installation does not spend the spare book");
                player.closeContainer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                var storage = cabin.upgrades().storage();
                check(storage.hasLiquids(),"Installed liquid storage");
                storage = LiquidStorage.change(storage,LiquidStorage.find(new ItemStack(Items.WATER_BUCKET)),24,false);
                storage = LiquidStorage.change(storage,LiquidStorage.find(new ItemStack(Items.LAVA_BUCKET)),7,false);
                registry.updateUpgradeState(id,cabin.upgrades().withStorage(storage));
                CabinStorage.open(player,registry.find(id).orElseThrow());
            });
            context.waitFor(c -> c.gui.screen() instanceof CabinStorageScreen && ((CabinStorageMenu)c.player.containerMenu).liquidUsed()==93);
            capture(context,"cabin-storage-identical");
            context.runOnClient(c -> ((CabinStorageScreen)c.gui.screen()).showLiquids());
            context.waitTicks(5);
            context.runOnClient(c -> {
                c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,CabinStorageMenu.LIQUID_BASE);
                c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,CabinStorageMenu.LIQUID_BASE+5);
            });
            context.waitFor(c -> ((CabinStorageMenu)c.player.containerMenu).tank(0).reserve()==3
                && ((CabinStorageMenu)c.player.containerMenu).liquidUsed()==90 && c.player.getInventory().countItem(Items.WATER_BUCKET)==1);
            capture(context,"cabin-storage-liquids");
        }
    }

    private static void captureLoadout(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID id = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.BOOK), new ItemStack(Items.AMETHYST_SHARD,8)));
                registry.updateUpgradeState(id,cabin.upgrades().withStorage(storage));
                CabinStorage.placeControl(player.level(),cabin,3);
                var inv = player.getInventory();
                inv.clearContent();
                inv.setItem(0,new ItemStack(Items.IRON_PICKAXE));
                inv.setItem(1,new ItemStack(Items.TORCH,32));
                inv.setItem(8,new ItemStack(Items.BREAD,12));
                inv.setItem(9,new ItemStack(Items.OAK_PLANKS,24));
                inv.setItem(39,new ItemStack(Items.IRON_HELMET));
                inv.setItem(40,new ItemStack(Items.SHIELD));
                check(!LoadoutMenu.open(player,id) && CabinAutomation.execute(player,"loadout")==0
                    && CabinAutomation.execute(player,"unlock loadout")==0,"Storage and ordinary books cannot unlock loadouts");
                inv.setItem(7,new ItemStack(CabinItems.LOADOUT_BOOK,2));
            });
            open(context,world,id);
            selectBooks(context,world);
            inputBook(context,world,7);
            capture(context,"cabin-books-loadout-preview");
            installBook(context,world);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var menu = (CabinUpgradeMenu)player.containerMenu;
                check(!menu.clickMenuButton(player,CabinUpgradeMenu.BUTTON_INSTALL_BOOK) && menu.bookStack().getCount()==1,
                    "Duplicate installation does not spend the spare book");
                player.closeContainer();
                var cabin = CabinRegistry.get(server).find(id).orElseThrow();
                check(cabin.upgrades().storage().automation().loadoutBookInstalled()
                    && player.getInventory().countItem(CabinItems.LOADOUT_BOOK)==1,"One book unlocks the household");
                for (int i=0; i<36; i++) if (player.getInventory().getItem(i).is(CabinItems.LOADOUT_BOOK))
                    player.getInventory().setItem(i,ItemStack.EMPTY);
                CabinStorage.open(player,cabin);
            });
            context.waitFor(c -> c.gui.screen() instanceof CabinStorageScreen);
            context.runOnClient(c -> ((CabinStorageScreen)c.gui.screen()).select((int)net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                .filter(t -> t.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).count()+2));
            context.waitTicks(5);
            capture(context,"cabin-storage-loadout-access");
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,3));
            context.waitFor(c -> c.gui.screen() instanceof LoadoutScreen);
            context.waitTicks(4);
            capture(context,"cabin-storage-loadout-empty");
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,LoadoutMenu.IGNORE));
            context.waitFor(c -> ((LoadoutMenu)c.player.containerMenu).marking());
            context.runOnClient(c -> {
                for (int slot : new int[]{0,8,9,40}) c.gameMode.handleContainerInput(c.player.containerMenu.containerId,slot,0,
                    net.minecraft.world.inventory.ContainerInput.PICKUP,c.player);
            });
            context.waitFor(c -> ((LoadoutMenu)c.player.containerMenu).ignored(40));
            capture(context,"cabin-storage-loadout-ignore");
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,LoadoutMenu.IGNORE));
            context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId,42,0,
                net.minecraft.world.inventory.ContainerInput.PICKUP,c.player));
            context.waitFor(c -> ((LoadoutMenu)c.player.containerMenu).selection()==1);
            capture(context,"cabin-storage-loadout-selected");
            context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId,1,1,
                net.minecraft.world.inventory.ContainerInput.PICKUP,c.player));
            context.waitFor(c -> c.player.containerMenu.getSlot(1).getItem().getCount()==1
                && c.player.containerMenu.getSlot(42).getItem().getCount()==31);
            context.runOnClient(c -> {
                c.gameMode.handleContainerInput(c.player.containerMenu.containerId,1,0,net.minecraft.world.inventory.ContainerInput.PICKUP,c.player);
                c.gameMode.handleContainerInput(c.player.containerMenu.containerId,80,0,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,c.player);
            });
            context.waitFor(c -> c.player.containerMenu.getSlot(39).hasItem() && !c.player.containerMenu.getSlot(42).hasItem());
            capture(context,"cabin-storage-loadout");
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,LoadoutMenu.SAVE));
            world.getConnection().waitForServerboundPackets();
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(id).orElseThrow();
                var inv = player.getInventory();
                check(inv.getItem(39).isEmpty() && inv.getItem(1).isEmpty(),"Deposits leave player inventory");
                var paid = cabin.upgrades().storage().automation().profile(player.getUUID());
                check(paid.slots().get(1).getCount()==32 && paid.slots().get(39).is(Items.IRON_HELMET),"Real items held");
                var storage = cabin.upgrades().storage().withStacks(List.of(new ItemStack(Items.IRON_HELMET),new ItemStack(Items.TORCH,20)));
                registry.updateUpgradeState(id,cabin.upgrades().withStorage(storage));
                inv.setItem(39,ItemStack.EMPTY);
                inv.setItem(1,new ItemStack(Items.TORCH,12));
                inv.setItem(19,new ItemStack(Items.EMERALD,7));
                inv.setItem(20,new ItemStack(Items.RAW_IRON,28));
                CabinLoadouts.enter(player,cabin);
                check(inv.getItem(39).is(Items.IRON_HELMET) && inv.getItem(1).getCount()==32
                    && inv.getItem(19).isEmpty() && inv.getItem(20).isEmpty() && inv.getItem(40).is(Items.SHIELD)
                    && inv.getItem(0).is(Items.IRON_PICKAXE) && inv.getItem(9).getCount()==24,"Equip and preserve ignored items");
                CabinStorage.open(player,registry.find(id).orElseThrow());
            });
            context.waitFor(c -> c.gui.screen() instanceof CabinStorageScreen);
            context.runOnClient(c -> ((CabinStorageScreen)c.gui.screen()).select((int)net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                .filter(t -> t.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).count()+3));
            context.waitFor(c -> ((CabinStorageScreen)c.gui.screen()).visibleEntries().size()==2);
            capture(context,"cabin-storage-just-removed");
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,3));
            context.waitFor(c -> c.gui.screen() instanceof LoadoutScreen && ((LoadoutMenu)c.player.containerMenu).enabled());
            context.getInput().resizeWindow(960,720);
            context.waitTicks(5);
            capture(context,"cabin-storage-loadout-small");
            context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId,1,0,
                net.minecraft.world.inventory.ContainerInput.PICKUP,c.player));
            context.waitFor(c -> !c.player.containerMenu.getSlot(1).hasItem());
            context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId,LoadoutMenu.OFF));
            world.getConnection().waitForServerboundPackets();
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var cabin = CabinRegistry.get(server).find(id).orElseThrow();
                var profile = cabin.upgrades().storage().automation().profile(player.getUUID());
                check(!profile.enabled() && profile.slots().get(39).is(Items.IRON_HELMET),"Pause retains paid gear");
                check(profile.slots().get(1).isEmpty() && player.getInventory().countItem(Items.TORCH)==64,"Take back exactly 32 torches");
            });
            context.getInput().resizeWindow(1280,800);
        }
    }

    private static void captureStorage(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                player
                    .getInventory()
                    .setItem(0, new ItemStack(CabinItems.STORAGE_BOOK, 2));
                CabinUpgrades.useController(player, cabin);
                var upgrades = (CabinUpgradeMenu) player.containerMenu;
                check(
                    previewBook(upgrades, player, 0),
                    "Book installation must show a preview"
                );
                check(
                    !registry
                        .find(cabinId)
                        .orElseThrow()
                        .upgrades()
                        .storage()
                        .revealed() &&
                        upgrades.bookStack().getCount() == 2,
                    "Preview must not consume the book or reveal upgrades"
                );
                check(
                    upgrades.clickMenuButton(
                        player,
                        CabinUpgradeMenu.BUTTON_INSTALL_BOOK
                    ),
                    "Owner confirmation must install the book"
                );
                check(
                    registry
                        .find(cabinId)
                        .orElseThrow()
                        .upgrades()
                        .storage()
                        .revealed() &&
                        upgrades.bookStack().getCount() == 1,
                    "Installation must consume exactly one book"
                );
                check(
                    !upgrades.clickMenuButton(
                        player,
                        CabinUpgradeMenu.BUTTON_INSTALL_BOOK
                    ) &&
                        upgrades.bookStack().getCount() == 1,
                    "Repeated book installation must make no change"
                );
                upgrades.clickMenuButton(
                    player,
                    CabinUpgradeMenu.BUTTON_GROUP_BASE + 1
                );
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.player.containerMenu instanceof
                        CabinUpgradeMenu menu &&
                    menu.selectedGroupIndex() == 1
            );
            capture(context, "cabin-storage-upgrade-installation");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                var storage = CabinStorageState.EMPTY.reveal()
                    .upgrade(1)
                    .upgrade(2);
                for (var item : BuiltInRegistries.ITEM) {
                    if (item == net.minecraft.world.item.Items.AIR) continue;
                    storage = storage
                        .deposit(
                            new ItemStack(
                                item,
                                Math.min(64, item.getDefaultMaxStackSize())
                            ),
                            64
                        )
                        .state();
                    if (storage.used() >= 70) break;
                }
                storage = storage
                    .deposit(
                        new ItemStack(
                            net.minecraft.world.item.Items.DIAMOND,
                            64
                        ),
                        64
                    )
                    .state();
                storage = storage
                    .deposit(
                        new ItemStack(
                            net.minecraft.world.item.Items.DIAMOND,
                            64
                        ),
                        64
                    )
                    .state();
                for (var item : List.of(net.minecraft.world.item.Items.HEAVY_WEIGHTED_PRESSURE_PLATE, net.minecraft.world.item.Items.REDSTONE_BLOCK))
                    storage = storage.deposit(new ItemStack(item), 1).state();
                for (var item : List.of(CabinItems.DIMENSIONAL_LOGIC_CORE, CabinItems.STORAGE_BOOK))
                    storage = storage.deposit(new ItemStack(item), 1).state();
                ItemStack named = new ItemStack(
                    net.minecraft.world.item.Items.DIAMOND,
                    3
                );
                named.set(
                    net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    net.minecraft.network.chat.Component.literal("Family gems")
                );
                storage = storage.deposit(named, 3).state();
                registry.updateUpgradeState(
                    cabinId,
                    cabin.upgrades().withStorage(storage)
                );
                cabin = registry.find(cabinId).orElseThrow();
                CabinStorage.placeControl(
                    player.level(),
                    cabin,
                    cabin.progression().generalSize()
                );
                var control = CabinStorage.control(cabin);
                player.teleportTo(
                    player.level(),
                    control.getX() + .5,
                    control.getY(),
                    control.getZ() + 1.5,
                    Set.of(),
                    180,
                    0,
                    false
                );
                CabinStorage.open(player, cabin);
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.gui.screen() instanceof CabinStorageScreen &&
                    client.player.containerMenu instanceof
                        CabinStorageMenu menu &&
                    menu.capacity() == 108 &&
                    menu.entryCount() > 45
            );
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                var variant = new ItemStack(CabinItems.DIMENSIONAL_LOGIC_CORE);
                variant.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Late core variant"));
                registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(cabin.upgrades().storage().deposit(variant, 1).state()));
                world.getConnection().getServerPlayer().containerMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> ((CabinStorageScreen) client.gui.screen()).visibleEntries().stream()
                .anyMatch(stack -> stack.getHoverName().getString().equals("Late core variant")));
            capture(context, "cabin-storage-search");
            context.runOnClient(client ->
                ((CabinStorageScreen) client.gui.screen()).mouseScrolled(
                    0,
                    0,
                    0,
                    -3
                )
            );
            capture(context, "cabin-storage-scrolled");
            context.runOnClient(client ->
                ((CabinStorageScreen) client.gui.screen()).select(1)
            );
            capture(context, "cabin-storage-category");
            context.runOnClient(client -> {
                var screen = (CabinStorageScreen) client.gui.screen();
                var tabs = net.minecraft.world.item.CreativeModeTabs.tabs().stream().filter(tab -> tab.getType()
                    == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).toList();
                for (int category = 0; category < tabs.size(); category++) {
                    screen.select(category + 1);
                    var expected = tabs.get(category).getDisplayItems().stream().map(ItemStack::getItem).distinct().toList();
                    int previous = -1;
                    for (var stack : screen.visibleEntries()) {
                        int position = expected.indexOf(stack.getItem());
                        check(position >= previous && position >= 0, "Each category must follow its own Creative item order");
                        previous = position;
                    }
                }
                int used = ((CabinStorageMenu) client.player.containerMenu).used();
                screen.select(tabs.size() + 1);
                var seen = new java.util.HashSet<net.minecraft.world.item.Item>();
                net.minecraft.world.item.Item previousItem = null;
                for (var stack : screen.visibleEntries()) {
                    if (stack.getItem() != previousItem) {
                        check(seen.add(stack.getItem()), "Miscellaneous variants of the same item must stay together after later deposits");
                        previousItem = stack.getItem();
                    }
                }
                check(screen.visibleEntries().stream().filter(stack -> stack.is(CabinItems.DIMENSIONAL_LOGIC_CORE)).count() == 2,
                    "Items without a Creative category must appear with their variants in Miscellaneous");
                screen.searchFor("Family gems");
                check(((CabinStorageMenu) client.player.containerMenu).used() == used,
                    "Category and search filters must not change capacity usage");
                check(screen.visibleEntries().size() == 1 && screen.visibleEntries().getFirst().getHoverName().getString().equals("Family gems"),
                    "Search must match named variants through their tooltip");
            });
            context.runOnClient(client -> ((CabinStorageScreen) client.gui.screen()).select(
                net.minecraft.world.item.CreativeModeTabs.tabs().stream().filter(tab -> tab.getType()
                    == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY).toList().size() + 1));
            capture(context, "cabin-storage-miscellaneous");
            context.runOnClient(client ->
                ((CabinStorageScreen) client.gui.screen()).select(
                    net.minecraft.world.item.CreativeModeTabs.tabs()
                        .stream()
                        .filter(
                            tab ->
                                tab.getType() ==
                                net.minecraft.world.item.CreativeModeTab.Type.CATEGORY
                        )
                        .toList()
                        .size() + 2
                )
            );
            world.getConnection().waitForServerboundPackets();
            capture(context, "cabin-storage-inventory");
            context.runOnClient(client ->
                ((CabinStorageScreen) client.gui.screen()).searchFor("diamond")
            );
            world.getConnection().waitForServerboundPackets();
            capture(context, "cabin-storage-search-variants");
            context.getInput().setCursorPos(450, 279);
            capture(context, "cabin-storage-variant-tooltip");
            context.getInput().setCursorPos(435, 240);
            capture(context, "cabin-storage-capacity-tooltip");
            context.getInput().setCursorPos(0, 0);
            context.runOnClient(client -> {
                var menu = (CabinStorageMenu) client.player.containerMenu;
                int entry = -1;
                for (int i = 0; i < menu.entryCount(); i++) if (
                    menu.slots
                        .get(i)
                        .getItem()
                        .is(net.minecraft.world.item.Items.DIAMOND) &&
                    menu.quantity(i) == 128
                ) entry = i;
                check(
                    entry >= 0,
                    "The browser must synchronize aggregate quantities beyond a normal stack"
                );
                client.gameMode.handleContainerInput(
                    menu.containerId,
                    entry,
                    1,
                    net.minecraft.world.inventory.ContainerInput.PICKUP,
                    client.player
                );
            });
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.player.containerMenu.getCarried().getCount() == 1
            );
            world.getServer().runOnServer(server -> {
                var menu = world
                    .getConnection()
                    .getServerPlayer()
                    .containerMenu;
                check(
                    menu
                        .getCarried()
                        .is(net.minecraft.world.item.Items.DIAMOND),
                    "Client clicks must withdraw the selected server stack"
                );
            });
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                var storage = cabin.upgrades().storage();
                while (storage.level() < 6)
                    storage = storage.upgrade(storage.level() + 1);
                registry.updateUpgradeState(
                    cabinId,
                    cabin.upgrades().withStorage(storage)
                );
                var controller = PocketDimension.interiorController(
                    cabin.cellIndex(),
                    cabin.progression().generalSize()
                );
                player.teleportTo(
                    player.level(),
                    controller.getX() + .5,
                    controller.getY(),
                    controller.getZ() - 1.5,
                    Set.of(),
                    0,
                    0,
                    false
                );
                CabinUpgrades.useController(
                    player,
                    registry.find(cabinId).orElseThrow()
                );
                ((CabinUpgradeMenu) player.containerMenu).clickMenuButton(
                    player,
                    CabinUpgradeMenu.BUTTON_GROUP_BASE + 1
                );
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(
                client ->
                    client.player.containerMenu instanceof
                        CabinUpgradeMenu menu &&
                    menu.selectedGroupIndex() == 1 &&
                    menu.isAtMaximum()
            );
            capture(context, "cabin-storage-fully-upgraded");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.closeContainer();
                storageMenuMovesPartialStacksAndRecoversCursor(server, player);
                storageControlMovesThroughExpansionWithoutTakingChestItems(
                    server
                );
            });
        }
    }

    private static void storageMenuMovesPartialStacksAndRecoversCursor(
        net.minecraft.server.MinecraftServer server,
        net.minecraft.server.level.ServerPlayer player
    ) {
        var registry = CabinRegistry.get(server);
        UUID owner = UUID.randomUUID();
        var cabin = deployRegistryCabin(registry, owner, 7000);
        registry.addResident(cabin.uuid(), owner, player.getUUID());
        cabin = registry.find(cabin.uuid()).orElseThrow();
        var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
        PocketDimension.ensureCabinInterior(
            pocket,
            cabin.cellIndex(),
            cabin.palette(),
            cabin.progression().generalSize()
        );
        registry.updateUpgradeState(
            cabin.uuid(),
            cabin
                .upgrades()
                .withStorage(CabinStorageState.EMPTY.reveal().upgrade(1))
        );
        cabin = registry.find(cabin.uuid()).orElseThrow();
        CabinStorage.placeControl(
            pocket,
            cabin,
            cabin.progression().generalSize()
        );
        var control = CabinStorage.control(cabin);
        player.teleportTo(
            pocket,
            control.getX() + .5,
            control.getY(),
            control.getZ() + 1.5,
            Set.of(),
            180,
            0,
            false
        );
        for (
            int i = 0;
            i < player.getInventory().getContainerSize();
            i++
        ) player.getInventory().setItem(i, ItemStack.EMPTY);
        var menu = new CabinStorageMenu(9, player.getInventory(), cabin.uuid());
        player
            .getInventory()
            .setItem(
                0,
                new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 40)
            );
        menu.quickMoveStack(player, CabinStorageMenu.ENTRY_SLOTS + 27);
        check(
            player.getInventory().getItem(0).isEmpty(),
            "Shift-click must deposit the source stack"
        );
        menu.setCarried(
            new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 30)
        );
        menu.clicked(
            0,
            0,
            net.minecraft.world.inventory.ContainerInput.PICKUP,
            player
        );
        check(
            menu.getCarried().isEmpty() &&
                registry
                    .find(cabin.uuid())
                    .orElseThrow()
                    .upgrades()
                    .storage()
                    .used() == 2,
            "Cursor deposits must merge stacks at normal limits"
        );
        menu.clicked(
            0,
            1,
            net.minecraft.world.inventory.ContainerInput.PICKUP,
            player
        );
        check(
            menu.getCarried().getCount() == 1,
            "Right-click must withdraw one item"
        );
        menu.clicked(
            0,
            1,
            net.minecraft.world.inventory.ContainerInput.PICKUP,
            player
        );
        menu.clicked(
            0,
            0,
            net.minecraft.world.inventory.ContainerInput.PICKUP,
            player
        );
        check(
            menu.getCarried().getCount() == 64,
            "Left-click must withdraw at most one normal stack"
        );
        var ops = server
            .registryAccess()
            .createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var restored = CabinRegistry.CODEC.parse(
            ops,
            CabinRegistry.CODEC.encodeStart(ops, registry).getOrThrow()
        ).getOrThrow();
        var session = restored
            .find(cabin.uuid())
            .orElseThrow()
            .upgrades()
            .storage()
            .sessions()
            .getFirst();
        check(
            session.cursor().getCount() == 64,
            "A restart must retain custody of the cursor"
        );
        var beforeRemoteChange = registry
            .find(cabin.uuid())
            .orElseThrow()
            .upgrades()
            .storage();
        var remotelyChanged = beforeRemoteChange
            .withdraw(
                new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT),
                6
            )
            .state()
            .deposit(
                new ItemStack(net.minecraft.world.item.Items.EMERALD, 3),
                3
            )
            .state();
        var upgrades = registry.find(cabin.uuid()).orElseThrow().upgrades();
        registry.updateUpgradeState(
            cabin.uuid(),
            upgrades.withStorage(remotelyChanged)
        );
        menu.broadcastChanges();
        menu.clicked(
            0,
            0,
            net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,
            player
        );
        check(
            player.getInventory().getItem(0).isEmpty(),
            "A stale entry click must not withdraw a different item"
        );
        upgrades = registry.find(cabin.uuid()).orElseThrow().upgrades();
        registry.updateUpgradeState(
            cabin.uuid(),
            upgrades.withStorage(beforeRemoteChange)
        );
        menu.broadcastChanges();
        registry.removeResident(cabin.uuid(), owner, player.getUUID());
        menu.clicked(
            0,
            1,
            net.minecraft.world.inventory.ContainerInput.PICKUP,
            player
        );
        check(
            menu.getCarried().getCount() == 64 && !menu.stillValid(player),
            "Access removal must stop transfers"
        );
        menu.removed(player);
        check(
            player.getInventory().getItem(0).getCount() == 64,
            "Closing must return the recoverable cursor to player inventory"
        );
        CabinStorage.recover(player);
        check(
            player.getInventory().getItem(0).getCount() == 64 &&
                registry
                    .find(cabin.uuid())
                    .orElseThrow()
                    .upgrades()
                    .storage()
                    .sessions()
                    .isEmpty(),
            "Recovery must deliver cursor items once"
        );
        check(
            registry
                .find(cabin.uuid())
                .orElseThrow()
                .upgrades()
                .storage()
                .entries()
                .getFirst()
                .getCount() == 6,
            "Withdrawing must retain the exact storage remainder"
        );
        for (int i = 0; i < 36; i++) player
            .getInventory()
            .setItem(
                i,
                new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 64)
            );
        var receipt = CabinStorage.receipt(
            player,
            new ItemStack(net.minecraft.world.item.Items.DIAMOND, 64)
        );
        var retained = registry.find(cabin.uuid()).orElseThrow().upgrades();
        registry.updateUpgradeState(
            cabin.uuid(),
            retained.withStorage(retained.storage().withSession(receipt))
        );
        boolean creative = player.getAbilities().instabuild;
        player.getAbilities().instabuild = true;
        CabinStorage.recover(player);
        var delivery = pocket.getEntity(receipt.operation());
        check(
            delivery instanceof
                net.minecraft.world.entity.item.ItemEntity item &&
                item.getItem().getCount() == 64,
            "A full inventory must recover cursor overflow without discarding it in Creative mode"
        );
        retained = registry.find(cabin.uuid()).orElseThrow().upgrades();
        registry.updateUpgradeState(
            cabin.uuid(),
            retained.withStorage(retained.storage().withSession(receipt))
        );
        var pendingDrop = (net.minecraft.world.entity.item.ItemEntity) delivery;
        pendingDrop.addTag(PortablePocketCabin.MOD_ID + ".storage_delivery");
        pendingDrop.setNoPickUpDelay();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.invoker().onLoad(
            pendingDrop,
            pocket
        );
        pendingDrop.playerTouch(player);
        check(
            pendingDrop.isAlive() && pendingDrop.hasPickUpDelay(),
            "An uncommitted delivery must remain uncollectable after reload"
        );
        pendingDrop.setPos(
            pendingDrop.getX() + 5,
            pendingDrop.getY(),
            pendingDrop.getZ()
        );
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(
            server
        );
        check(
            pendingDrop.getX() == receipt.delivery().position().getX() + .5,
            "An uncommitted delivery must stay at its saved position"
        );
        CabinStorage.recover(player);
        check(
            pocket.getEntity(receipt.operation()) == delivery,
            "Interrupted overflow delivery must reuse its existing item entity"
        );
        player.getAbilities().instabuild = creative;
    }

    private static void storageControlMovesThroughExpansionWithoutTakingChestItems(
        net.minecraft.server.MinecraftServer server
    ) {
        var registry = CabinRegistry.get(server);
        var cabin = deployRegistryCabin(registry, UUID.randomUUID(), 8000);
        var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
        PocketDimension.ensureCabinInterior(
            pocket,
            cabin.cellIndex(),
            cabin.palette(),
            cabin.progression().generalSize()
        );
        var storage = CabinStorageState.EMPTY.reveal()
            .upgrade(1)
            .deposit(
                new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3),
                3
            )
            .state();
        registry.updateUpgradeState(
            cabin.uuid(),
            cabin.upgrades().withStorage(storage)
        );
        cabin = registry.find(cabin.uuid()).orElseThrow();
        CabinStorage.placeControl(
            pocket,
            cabin,
            cabin.progression().generalSize()
        );
        var oldControl = CabinStorage.control(cabin);
        var chestPosition = PocketDimension.cellCenter(
            cabin.cellIndex()
        ).above();
        pocket.setBlockAndUpdate(
            chestPosition,
            net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()
        );
        var chest =
            (net.minecraft.world.level.block.entity.ChestBlockEntity) pocket.getBlockEntity(
                chestPosition
            );
        chest.setItem(
            0,
            new ItemStack(net.minecraft.world.item.Items.EMERALD, 7)
        );
        var effect = new CabinUpgradeEffect(server, pocket);
        effect.apply(
            cabin,
            CabinUpgradeState.Installation.generalSpace(
                UUID.randomUUID(),
                CabinUpgradeState.Target.generalSpace(5),
                3
            )
        );
        registry.expandGeneralSpace(cabin.uuid(), cabin.owner(), 3, 5, 21);
        cabin = registry.find(cabin.uuid()).orElseThrow();
        check(
            pocket.getBlockState(oldControl).isAir() &&
                pocket
                    .getBlockState(CabinStorage.control(cabin))
                    .is(
                        net.minecraft.world.level.block.Blocks.CHISELED_BOOKSHELF
                    ) &&
                CabinProtection.isProtected(
                    pocket,
                    CabinStorage.control(cabin)
                ),
            "Expansion must move the protected storage control"
        );
        check(
            chest.getItem(0).getCount() == 7 &&
                cabin.upgrades().storage().entries().getFirst().getCount() == 3,
            "Storage must never inspect or move placed inventories"
        );
        var ops = server
            .registryAccess()
            .createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        registry.beginPacking(cabin.uuid(), cabin.owner());
        registry.finishPacking(cabin.uuid());
        var restored = CabinRegistry.CODEC.parse(
            ops,
            CabinRegistry.CODEC.encodeStart(ops, registry).getOrThrow()
        ).getOrThrow();
        check(
            restored
                .find(cabin.uuid())
                .orElseThrow()
                .upgrades()
                .storage()
                .entries()
                .getFirst()
                .getCount() == 3,
            "Packing and restart must preserve storage"
        );
    }

    /** Installs storage and the kitchen, furnishes it, and fills a pot from storage with a real player. */
    private static void captureKitchen(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            UUID cabinId = createCabin(world, false);
            BlockPos[] floor = new BlockPos[1];
            world.getServer().runOnServer(server -> {
                var registry = CabinRegistry.get(server);
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var cabin = registry.find(cabinId).orElseThrow();
                PocketDimension.applyGeneralSpaceExpansion(player.level(), cabin, 5);
                cabin = registry.expandGeneralSpace(cabinId, cabin.owner(), 3, 5, 21);
                registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(cabin.upgrades().storage().reveal())
                    .withKitchen(CabinKitchenState.EMPTY.reveal()));
                install(server, player, cabinId, CabinUpgradeState.Target.storage(1), CabinUpgradeCatalog.storageRequirements(1));
                install(server, player, cabinId, CabinUpgradeState.Target.kitchen(),
                    CabinUpgradeCatalog.kitchenRequirements(registry.find(cabinId).orElseThrow()));
                cabin = registry.find(cabinId).orElseThrow();
                check(cabin.upgrades().kitchen().level() == 1, "The kitchen installs through Cabin Upgrades");
                var space = CabinKitchen.space(cabin);
                floor[0] = PocketDimension.cellCenter(cabin.cellIndex()).offset(space.minimum()).offset(1, 1, 1);
                BlockPos entrance = PocketDimension.cellCenter(cabin.cellIndex()).offset(space.entrance());
                player.teleportTo(player.level(), entrance.getX() + .5, entrance.getY(), entrance.getZ() + 1.5, Set.of(), 0, 25, false);
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(5);
            capture(context, "cabin-kitchen-empty");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var level = player.level();
                BlockPos origin = floor[0];
                var facing = CookingBlocks.STOVE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH);
                level.setBlockAndUpdate(origin.offset(1, 0, 4), facing);
                level.setBlockAndUpdate(origin.offset(1, 1, 4), CookingBlocks.COOKING_POT.defaultBlockState());
                level.setBlockAndUpdate(origin.offset(2, 0, 4), facing);
                level.setBlockAndUpdate(origin.offset(2, 1, 4), CookingBlocks.SKILLET.defaultBlockState());
                level.setBlockAndUpdate(origin.offset(3, 0, 4), CookingBlocks.OVEN.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(origin.offset(0, 0, 4), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(origin.offset(0, 1, 4), CookingBlocks.CUTTING_BOARD.defaultBlockState());
                level.setBlockAndUpdate(origin.offset(4, 0, 4), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                ((CookingPotBlockEntity) level.getBlockEntity(origin.offset(1, 1, 4))).fillWater();
                ((CuttingBoardBlockEntity) level.getBlockEntity(origin.offset(0, 1, 4))).place(level, new ItemStack(net.minecraft.world.item.Items.CARROT, 4));
                var registry = CabinRegistry.get(server);
                var cabin = registry.find(cabinId).orElseThrow();
                registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(cabin.upgrades().storage().withStacks(List.of(
                    new ItemStack(CookingItems.CHOPPED_CARROT, 4), new ItemStack(CookingItems.DICED_POTATO, 4),
                    new ItemStack(CookingItems.CHOPPED_BEETROOT, 4), new ItemStack(net.minecraft.world.item.Items.BOWL, 12),
                    new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 16), new ItemStack(net.minecraft.world.item.Items.WHEAT, 9)))));
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(CookingItems.KITCHEN_KNIFE));
                player.getInventory().setItem(1, new ItemStack(CookingItems.COOKBOOK));
            });
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(5);
            capture(context, "cabin-kitchen-furnished");
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                CookingStationBlock.openMenu(player.level(), floor[0].offset(1, 1, 4), player, CookingMenu.Kind.POT);
            });
            world.getConnection().waitForClientboundPackets();
            context.waitForScreen(CookingScreen.class);
            context.runOnClient(client -> ((CookingScreen) client.gui.screen()).togglePanel());
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            check(context.computeOnClient(client -> CookingScreen.fillable.contains(PortablePocketCabin.id("cooking/pot/vegetable_soup"))),
                "The recipe panel counts the kitchen's stored ingredients");
            capture(context, "cabin-kitchen-recipe-panel");
            context.runOnClient(client -> ((CookingScreen) client.gui.screen()).fill(PortablePocketCabin.id("cooking/pot/vegetable_soup")));
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(3);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                var level = player.level();
                var pot = (CookingPotBlockEntity) level.getBlockEntity(floor[0].offset(1, 1, 4));
                var stove = (StoveBlockEntity) level.getBlockEntity(floor[0].offset(1, 0, 4));
                check(pot.getItem(0).is(CookingItems.CHOPPED_CARROT) && pot.getItem(CookingPotBlockEntity.CONTAINER_SLOT).getCount() == 3,
                    "The pot fills from storage");
                // The stove may already have lit the plank it was given.
                check(stove.getItem(StoveBlockEntity.FUEL_SLOT).is(net.minecraft.world.item.Items.OAK_PLANKS)
                    || stove.heat().equals(java.util.Optional.of(CookingHeat.LOW)), "The stove below gets low-heat fuel");
                var cabin = CabinRegistry.get(server).find(cabinId).orElseThrow();
                check(cabin.upgrades().kitchen().pending().isEmpty(), "A confirmed save clears the transfer receipt");
                check(cabin.upgrades().storage().stacks().stream().filter(stack -> stack.is(net.minecraft.world.item.Items.BOWL))
                    .mapToInt(ItemStack::getCount).sum() == 9, "Storage gives exactly three bowls");
                check(player.getInventory().countItem(CookingItems.CHOPPED_CARROT) == 0, "The inventory supplies nothing it did not need to");
            });
            capture(context, "cabin-kitchen-filled");
        }
    }

    private static void install(net.minecraft.server.MinecraftServer server, net.minecraft.server.level.ServerPlayer player, UUID cabinId,
        CabinUpgradeState.Target target, List<CabinUpgradeState.Requirement> requirements) {
        var registry = CabinRegistry.get(server);
        var cabin = registry.find(cabinId).orElseThrow();
        var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
        registry.updateUpgradeState(cabinId, cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)));
        var result = CabinUpgradeService.install(registry, cabinId, player.getUUID(), target,
            registry.find(cabinId).orElseThrow().upgrades().fundRevision(), registry.worldAttunement().orElseThrow(),
            CabinUpgradeDefinitions.current(), new CabinUpgradeEffect(server, player.level()), () -> CabinRegistry.flush(server));
        check(result.success(), result.message());
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static CabinRecord deployRegistryCabin(
        CabinRegistry registry,
        UUID owner,
        int x
    ) {
        var cabin = registry.create(owner);
        registry.beginDeployment(
            cabin.uuid(),
            owner,
            new CabinExterior(
                Level.OVERWORLD,
                new BlockPos(x, 100, 0),
                Direction.NORTH
            )
        );
        registry.markInteriorGenerated(cabin.uuid());
        return registry.finishDeployment(cabin.uuid());
    }

    private static void captureExterior(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            BlockPos anchor = world.getServer().computeOnServer(server -> {
                var level = server.overworld();
                var ground = new BlockPos(
                    0,
                    level.getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        0,
                        0
                    ),
                    0
                );
                var exterior = new CabinExterior(
                    Level.OVERWORLD,
                    ground,
                    Direction.NORTH
                );
                if (!ExteriorCabin.validate(level, exterior).valid()) {
                    throw new AssertionError(
                        "The exterior capture fixture needs clear, level ground"
                    );
                }
                var palette = new CabinPalette(
                    CabinPalette.DEFAULT.floor(),
                    CabinPalette.DEFAULT.walls(),
                    CabinMaterialProfiles.matchPlanks(
                        new ItemStack(
                            net.minecraft.world.item.Items.SPRUCE_PLANKS
                        )
                    ).orElseThrow(),
                    CabinPalette.DEFAULT.door()
                );
                ExteriorCabin.place(level, exterior, palette);
                server
                    .getCommands()
                    .performPrefixedCommand(
                        server.createCommandSourceStack(),
                        "time set noon"
                    );
                server
                    .getCommands()
                    .performPrefixedCommand(
                        server.createCommandSourceStack(),
                        "weather clear"
                    );
                world
                    .getConnection()
                    .getServerPlayer()
                    .setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                return ground;
            });
            context.runOnClient(client -> {
                client.options.fov().set(70);
                client.options.bobView().set(false);
                if (!client.gui.hud.isHidden()) {
                    client.gui.hud.toggle();
                }
            });
            captureExteriorSide(context, world, anchor, "front", 0.5, -6.5, 0);
            captureExteriorSide(context, world, anchor, "rear", 0.5, 11.5, 180);
            captureExteriorSide(context, world, anchor, "left", -8.5, 2.5, -90);
            captureExteriorSide(context, world, anchor, "right", 9.5, 2.5, 90);
            captureExteriorSide(
                context,
                world,
                anchor,
                "front-left",
                -6.5,
                -4.5,
                -45
            );
        } finally {
            context.runOnClient(client -> {
                if (client.gui.hud.isHidden()) {
                    client.gui.hud.toggle();
                }
            });
        }
    }

    private static void captureExteriorSide(
        ClientGameTestContext context,
        TestSingleplayerContext world,
        BlockPos anchor,
        String side,
        double x,
        double z,
        float yaw
    ) {
        world.getServer().runOnServer(server -> {
            var player = world.getConnection().getServerPlayer();
            if (
                !player.teleportTo(
                    server.overworld(),
                    anchor.getX() + x,
                    anchor.getY() + 4,
                    anchor.getZ() + z,
                    Set.of(),
                    yaw,
                    15,
                    false
                )
            ) {
                throw new AssertionError(
                    "Could not position the exterior " + side + " camera"
                );
            }
        });
        world.getConnection().waitForClientboundPackets();
        world.getConnection().waitForChunksRender();
        capture(context, "cabin-exterior-" + side);
    }

    private static UUID createCabin(
        TestSingleplayerContext world,
        boolean resident
    ) {
        return createCabin(new WindowPrototypeTest.World(world.getServer(), world.getConnection()), resident);
    }

    private static UUID createCabin(WindowPrototypeTest.World world, boolean resident) {
        return world.getServer().computeOnServer(server -> {
            var player = world.getConnection().getServerPlayer();
            var registry = CabinRegistry.get(server);
            registry.resolveWorldAttunement(
                new WorldAttunement(99, PortablePocketCabin.id("missing/wood"))
            );
            UUID owner = resident
                ? UUID.fromString("00000000-0000-0000-0000-000000000001")
                : player.getUUID();
            var palette = resident
                ? CabinPalette.DEFAULT
                : new CabinPalette(
                      CabinMaterialProfiles.woodProfile(
                          PortablePocketCabin.id("vanilla/wood/spruce")
                      )
                          .orElseThrow()
                          .selection(),
                      CabinMaterialProfiles.woodProfile(
                          PortablePocketCabin.id("vanilla/wood/birch")
                      )
                          .orElseThrow()
                          .selection(),
                      CabinPalette.DEFAULT.roof(),
                      CabinPalette.DEFAULT.door()
                  );
            var cabin = registry.create(owner, palette);
            if (resident) {
                registry.addResident(cabin.uuid(), owner, player.getUUID());
            }
            registry.beginDeployment(
                cabin.uuid(),
                owner,
                new CabinExterior(
                    Level.OVERWORLD,
                    new BlockPos(0, 100, 0),
                    Direction.NORTH
                )
            );
            var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
            if (pocket == null) {
                throw new AssertionError("Pocket dimension did not load");
            }
            PocketDimension.ensureCabinInterior(
                pocket,
                cabin.cellIndex(),
                palette,
                cabin.progression().generalSize()
            );
            // Cat tests reload the Overworld chunk when transferring the physical animal.
            // Reconciliation must find the real exterior after that chunk reloads.
            if ("1".equals(System.getenv("PPC_TEST_STABLE")) || "1".equals(System.getenv("PPC_TEST_AQUACULTURE")) || "1".equals(System.getenv("PPC_TEST_HOUSE_CAT")) || "1".equals(System.getenv("PPC_TEST_CAT_GROVE"))) {
                var exterior = registry.find(cabin.uuid()).orElseThrow().exterior().orElseThrow();
                ExteriorCabin.place(server.overworld(), exterior, palette);
            }
            registry.markInteriorGenerated(cabin.uuid());
            registry.finishDeployment(cabin.uuid());
            BlockPos entrance = PocketDimension.interiorEntrance(
                cabin.cellIndex()
            );
            if (
                !player.teleportTo(
                    pocket,
                    entrance.getX() + 0.5,
                    entrance.getY(),
                    entrance.getZ() + 0.5,
                    Set.of(),
                    180,
                    0,
                    false
                )
            ) {
                throw new AssertionError("Could not enter the test cabin");
            }
            return cabin.uuid();
        });
    }

    private static void selectNext(
        ClientGameTestContext context,
        TestSingleplayerContext world
    ) {
        int previous = context.computeOnClient(client ->
            (
                (CabinUpgradeMenu) client.player.containerMenu
            ).selectedPanelIndex()
        );
        context.runOnClient(client ->
            client.gameMode.handleInventoryButtonClick(
                client.player.containerMenu.containerId,
                CabinUpgradeMenu.BUTTON_NEXT_PANEL
            )
        );
        world.getConnection().waitForServerboundPackets();
        context.waitFor(
            client ->
                (
                    (CabinUpgradeMenu) client.player.containerMenu
                ).selectedPanelIndex() != previous
        );
        world.getConnection().waitForClientboundPackets();
        context.waitTick();
    }

    private static void open(
        ClientGameTestContext context,
        TestSingleplayerContext world,
        UUID cabinId
    ) {
        world.getServer().runOnServer(server -> {
            var player = world.getConnection().getServerPlayer();
            player.closeContainer();
            CabinUpgrades.useController(
                player,
                CabinRegistry.get(server).find(cabinId).orElseThrow()
            );
        });
        world.getConnection().waitForClientboundPackets();
        context.waitForScreen(CabinUpgradeScreen.class);
        context.waitTick();
        world.getConnection().waitForClientboundPackets();
    }

    private static void fund(
        TestSingleplayerContext world,
        UUID cabinId,
        boolean complete
    ) {
        world.getServer().runOnServer(server -> {
            var registry = CabinRegistry.get(server);
            var cabin = registry.find(cabinId).orElseThrow();
            var offer = CabinUpgradeCatalog.next(
                cabin,
                registry.worldAttunement().orElseThrow(),
                CabinUpgradeDefinitions.current()
            ).orElseThrow();
            List<ItemStack> stacks = complete
                ? offer
                      .requirements()
                      .stream()
                      .map(requirement ->
                          new ItemStack(
                              BuiltInRegistries.ITEM.getOptional(
                                  requirement.itemId()
                              ).orElseThrow(),
                              requirement.count()
                          )
                      )
                      .toList()
                : List.of(
                      new ItemStack(
                          BuiltInRegistries.ITEM.getOptional(
                              offer.requirements().getFirst().itemId()
                          ).orElseThrow(),
                          1
                      )
                  );
            registry.updateUpgradeState(
                cabinId,
                cabin
                    .upgrades()
                    .withFund(
                        new CabinUpgradeState.Fund(
                            offer.target(),
                            offer.requirements(),
                            stacks
                        )
                    )
            );
        });
    }

    private static void capture(ClientGameTestContext context, String name) {
        if (!name.endsWith("-tooltip")) {
            context.getInput().setCursorPos(0, 0);
        }
        context.waitTick();
        context.waitTick();
        context.runOnClient(client -> client.gui.toastManager().clear());
        context.takeScreenshot(
            TestScreenshotOptions.of(name).disableCounterPrefix()
        );
    }
}
