package com.dannygt97.gameplaytweaks.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Snapshot of the visible item stacks in one villager's private inventory. */
public record VillagerInventoryPayload(int entityId, List<ItemCount> items) implements CustomPacketPayload {
	private static final int MAX_ITEMS = 64;
	public static final Type<VillagerInventoryPayload> TYPE = new Type<>(
		Identifier.fromNamespaceAndPath("gameplaytweaks", "villager_inventory")
	);
	public static final StreamCodec<FriendlyByteBuf, VillagerInventoryPayload> CODEC = StreamCodec.of(
		(buf, payload) -> {
			buf.writeVarInt(payload.entityId());
			buf.writeVarInt(payload.items().size());
			for (ItemCount item : payload.items()) {
				buf.writeVarInt(item.slot());
				buf.writeUtf(item.itemId(), 256);
				buf.writeVarInt(item.count());
			}
		},
		buf -> {
			int entityId = buf.readVarInt();
			int size = Math.max(0, Math.min(MAX_ITEMS, buf.readVarInt()));
			List<ItemCount> items = new ArrayList<>(size);
			for (int i = 0; i < size; i++) {
				items.add(new ItemCount(buf.readVarInt(), buf.readUtf(256), Math.max(0, buf.readVarInt())));
			}
			return new VillagerInventoryPayload(entityId, items);
		}
	);

	public VillagerInventoryPayload {
		items = List.copyOf(items.subList(0, Math.min(items.size(), MAX_ITEMS)));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public record ItemCount(int slot, String itemId, int count) {
		public ItemCount {
			if (slot < 0 || slot >= MAX_ITEMS) throw new IllegalArgumentException("Invalid villager inventory slot");
			if (itemId.length() > 256) throw new IllegalArgumentException("Item identifier is too long");
			count = Math.max(0, count);
		}
	}
}
