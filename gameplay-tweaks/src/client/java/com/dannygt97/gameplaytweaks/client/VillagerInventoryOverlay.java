package com.dannygt97.gameplaytweaks.client;

import java.util.ArrayList;
import java.util.List;

import com.dannygt97.gameplaytweaks.client.config.GameplayTweaksConfig;
import com.dannygt97.gameplaytweaks.network.VillagerInventoryPayload;
import com.dannygt97.gameplaytweaks.network.VillagerInventoryRequestPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Requests the server-authoritative contents of the villager currently under the crosshair. */
public final class VillagerInventoryOverlay {
	private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("gameplaytweaks", "villager_inventory");
	private static final int REFRESH_TICKS = 10;
	private static final int SLOT_SIZE = 18;
	private static final int SLOT_STEP = 20;
	private static final int SLOT_COLUMNS = 8;
	private static final int SLOT_ROWS = 1;
	private static final int GRID_WIDTH = SLOT_COLUMNS * SLOT_SIZE + (SLOT_COLUMNS - 1) * (SLOT_STEP - SLOT_SIZE);
	private static final int GRID_HEIGHT = SLOT_ROWS * SLOT_SIZE + (SLOT_ROWS - 1) * (SLOT_STEP - SLOT_SIZE);

	private static int targetEntityId = -1;
	private static int lastRequestTick;
	private static int ticks;
	private static int inventoryEntityId = -1;
	private static List<ItemStack> inventory = List.of();

	private VillagerInventoryOverlay() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(VillagerInventoryOverlay::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
		ClientPlayNetworking.registerGlobalReceiver(VillagerInventoryPayload.TYPE, (payload, context) -> {
			List<ItemStack> received = new ArrayList<>(SLOT_ROWS * SLOT_COLUMNS);
			for (int i = 0; i < SLOT_ROWS * SLOT_COLUMNS; i++) received.add(ItemStack.EMPTY);
			for (VillagerInventoryPayload.ItemCount entry : payload.items()) {
				if (entry.slot() >= received.size() || entry.itemId().isEmpty() || entry.count() <= 0) continue;
				try {
					Identifier itemId = Identifier.parse(entry.itemId());
					BuiltInRegistries.ITEM.getOptional(itemId).ifPresent(item ->
						received.set(entry.slot(), new ItemStack(item, entry.count()))
					);
				} catch (IllegalArgumentException ignored) {
					// Ignore malformed identifiers rather than disrupting HUD packet handling.
				}
			}
			context.client().execute(() -> {
				if (payload.entityId() != targetEntityId) return;
				inventoryEntityId = payload.entityId();
				inventory = List.copyOf(received);
			});
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, HUD_ID, VillagerInventoryOverlay::render);
	}

	private static void tick(final Minecraft minecraft) {
		ticks++;
		if (!GameplayTweaksConfig.isVillagerInventoryEnabled() || minecraft.level == null || minecraft.player == null) {
			clear();
			return;
		}

		int lookedAt = -1;
		if (minecraft.hitResult instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Villager villager) {
			lookedAt = villager.getId();
		}
		if (lookedAt != targetEntityId) {
			targetEntityId = lookedAt;
			inventoryEntityId = -1;
			inventory = List.of();
			lastRequestTick = ticks - REFRESH_TICKS;
		}
		if (targetEntityId >= 0 && ticks - lastRequestTick >= REFRESH_TICKS
			&& ClientPlayNetworking.canSend(VillagerInventoryRequestPayload.TYPE)) {
			ClientPlayNetworking.send(new VillagerInventoryRequestPayload(targetEntityId));
			lastRequestTick = ticks;
		}
	}

	private static void clear() {
		targetEntityId = -1;
		inventoryEntityId = -1;
		inventory = List.of();
	}

	private static void render(final GuiGraphicsExtractor graphics, final net.minecraft.client.DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!GameplayTweaksConfig.isVillagerInventoryEnabled() || minecraft.player == null || minecraft.level == null
			|| targetEntityId < 0 || inventoryEntityId != targetEntityId) return;

		int panelWidth = GRID_WIDTH + 8;
		int panelHeight = GRID_HEIGHT + 8;
		int x = (graphics.guiWidth() - panelWidth) / 2;
		int y = graphics.guiHeight() / 2 + 18;
		if (y + panelHeight > graphics.guiHeight() - 4) y = graphics.guiHeight() - panelHeight - 4;
		int gridX = x + 4;
		int gridY = y + 4;
		graphics.fill(x, y, x + panelWidth, y + panelHeight, 0xD0101018);

		int mouseX = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
		int mouseY = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
		for (int slot = 0; slot < SLOT_ROWS * SLOT_COLUMNS; slot++) {
			int slotX = gridX + (slot % SLOT_COLUMNS) * SLOT_STEP;
			int slotY = gridY + (slot / SLOT_COLUMNS) * SLOT_STEP;
			drawSlot(graphics, slotX, slotY);
			ItemStack stack = slot < inventory.size() ? inventory.get(slot) : ItemStack.EMPTY;
			if (stack.isEmpty()) continue;
			graphics.item(stack, slotX + 1, slotY + 1);
			graphics.itemDecorations(minecraft.font, stack, slotX + 1, slotY + 1);
			if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE && mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
				graphics.setTooltipForNextFrame(minecraft.font, stack, mouseX, mouseY);
			}
		}
	}

	private static void drawSlot(final GuiGraphicsExtractor graphics, final int x, final int y) {
		graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF373737);
		graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, 0xFF8B8B8B);
		graphics.fill(x + 2, y + 2, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2, 0xFF373737);
		graphics.fill(x + 3, y + 3, x + SLOT_SIZE - 3, y + SLOT_SIZE - 3, 0xFF8B8B8B);
	}
}
