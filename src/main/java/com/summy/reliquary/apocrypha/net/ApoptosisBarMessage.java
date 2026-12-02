package com.summy.reliquary.apocrypha.net;

import com.summy.reliquary.apocrypha.client.ApoptosisBarState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C：向追踪者同步凋亡条的比例和计时，客户端按服务端基准绘制。
 *
 * <p>客户端收到后写进 {@link ApoptosisBarState}（纯数据缓存），之后本地逐 tick 衰减，
 * 服务端只在阶段切换与节流间隔上补发，因此包量很小。
 */
public final class ApoptosisBarMessage {
	private final int entityId;
	private final float accumulatedProgress;
	private final int injuredTicks;
	private final int resistTicks;
	private final int injuredTotalTicks;
	private final int resistTotalTicks;

	public ApoptosisBarMessage(int entityId, float accumulatedProgress, int injuredTicks, int resistTicks,
			int injuredTotalTicks, int resistTotalTicks) {
		this.entityId = entityId;
		this.accumulatedProgress = accumulatedProgress;
		this.injuredTicks = injuredTicks;
		this.resistTicks = resistTicks;
		this.injuredTotalTicks = injuredTotalTicks;
		this.resistTotalTicks = resistTotalTicks;
	}

	public static void encode(ApoptosisBarMessage message, FriendlyByteBuf buffer) {
		buffer.writeVarInt(message.entityId);
		buffer.writeFloat(message.accumulatedProgress);
		buffer.writeVarInt(message.injuredTicks);
		buffer.writeVarInt(message.resistTicks);
		buffer.writeVarInt(message.injuredTotalTicks);
		buffer.writeVarInt(message.resistTotalTicks);
	}

	public static ApoptosisBarMessage decode(FriendlyByteBuf buffer) {
		return new ApoptosisBarMessage(buffer.readVarInt(), buffer.readFloat(), buffer.readVarInt(),
				buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
	}

	public static void handle(ApoptosisBarMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.enqueueWork(() -> ApoptosisBarState.accept(message.entityId, message.accumulatedProgress,
				message.injuredTicks, message.resistTicks, message.injuredTotalTicks, message.resistTotalTicks));
		context.setPacketHandled(true);
	}
}
