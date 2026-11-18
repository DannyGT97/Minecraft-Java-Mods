package com.dannygt97.treechopper.network;

import com.dannygt97.treechopper.TreeChopper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record AutoSaplingPayload(boolean enabled) implements CustomPacketPayload {
	public static final Type<AutoSaplingPayload> TYPE = new Type<>(TreeChopper.id("auto_sapling"));
	public static final StreamCodec<FriendlyByteBuf, AutoSaplingPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, AutoSaplingPayload::enabled, AutoSaplingPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
