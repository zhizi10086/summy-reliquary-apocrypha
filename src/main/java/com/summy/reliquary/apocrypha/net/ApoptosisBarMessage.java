package com.summy.reliquary.apocrypha.net;

import com.summy.reliquary.apocrypha.Apocrypha;
import com.summy.reliquary.apocrypha.client.ApoptosisBarState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C：向追踪者同步凋亡条的比例和计时，客户端按服务端基准绘制。
 */
public final class ApoptosisBarMessage implements CustomPacketPayload {
	public static final Type<ApoptosisBarMessage> TYPE =
			new Type<>(Apocrypha.id("apoptosis_bar"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ApoptosisBarMessage> CODEC =
			StreamCodec.of((buffer, message) -> message.encode(buffer), ApoptosisBarMessage::new);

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

	private ApoptosisBarMessage(RegistryFriendlyByteBuf buffer) {
		this.entityId = buffer.readVarInt();
		this.accumulatedProgress = buffer.readFloat();
		this.injuredTicks = buffer.readVarInt();
		this.resistTicks = buffer.readVarInt();
		this.injuredTotalTicks = buffer.readVarInt();
		this.resistTotalTicks = buffer.readVarInt();
	}

	private void encode(RegistryFriendlyByteBuf buffer) {
		buffer.writeVarInt(entityId);
		buffer.writeFloat(accumulatedProgress);
		buffer.writeVarInt(injuredTicks);
		buffer.writeVarInt(resistTicks);
		buffer.writeVarInt(injuredTotalTicks);
		buffer.writeVarInt(resistTotalTicks);
	}

	public void handle(IPayloadContext context) {
		context.enqueueWork(() -> ApoptosisBarState.accept(entityId, accumulatedProgress, injuredTicks,
				resistTicks, injuredTotalTicks, resistTotalTicks));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
