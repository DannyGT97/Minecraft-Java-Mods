package com.dannygt97.gameplaytweaks.network;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

public final class VillagerInventoryNetworking {
	private static final double MAX_VIEW_DISTANCE_SQUARED = 64.0;

	private VillagerInventoryNetworking() {}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(VillagerInventoryRequestPayload.TYPE, VillagerInventoryRequestPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VillagerInventoryPayload.TYPE, VillagerInventoryPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(VillagerInventoryRequestPayload.TYPE, (payload, context) ->
			context.server().execute(() -> sendInventory(context.player(), payload.entityId()))
		);
	}

	private static void sendInventory(final ServerPlayer player, final int entityId) {
		if (entityId < 0 || !ServerPlayNetworking.canSend(player, VillagerInventoryPayload.TYPE)) return;
		Entity entity = player.level().getEntity(entityId);
		if (!(entity instanceof Villager villager)
			|| player.distanceToSqr(villager) > MAX_VIEW_DISTANCE_SQUARED
			|| !player.hasLineOfSight(villager)) return;

		List<VillagerInventoryPayload.ItemCount> items = new ArrayList<>();
		for (int slot = 0; slot < villager.getInventory().getContainerSize(); slot++) {
			ItemStack stack = villager.getInventory().getItem(slot);
			items.add(stack.isEmpty()
				? new VillagerInventoryPayload.ItemCount(slot, "", 0)
				: new VillagerInventoryPayload.ItemCount(slot, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount()));
		}
		ServerPlayNetworking.send(player, new VillagerInventoryPayload(entityId, items));
	}
}
