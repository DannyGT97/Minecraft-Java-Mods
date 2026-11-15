package com.dannygt97.gameplaytweaks.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record VillagerInventoryRequestPayload(int entityId) implements CustomPacketPayload {
	public static final Type<VillagerInventoryRequestPayload> TYPE = new Type<>(
		Identifier.fromNamespaceAndPath("gameplaytweaks", "villager_inventory_request")
	);
	public static final StreamCodec<FriendlyByteBuf, VillagerInventoryRequestPayload> CODEC = StreamCodec.of(
		(buf, payload) -> buf.writeVarInt(payload.entityId()),
		buf -> new VillagerInventoryRequestPayload(buf.readVarInt())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
