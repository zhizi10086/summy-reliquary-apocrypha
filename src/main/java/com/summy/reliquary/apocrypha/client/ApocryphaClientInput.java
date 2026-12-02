package com.summy.reliquary.apocrypha.client;

import com.summy.reliquary.apocrypha.Apocrypha;
import com.summy.reliquary.apocrypha.effect.HoverFlight;
import com.summy.reliquary.apocrypha.net.AirJumpMessage;
import com.summy.reliquary.apocrypha.net.AirJumpSettingsMessage;
import com.summy.reliquary.apocrypha.net.ApocryphaNetworking;
import com.summy.reliquary.util.CurioHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端输入：「逆羽·滞空」的额外跳跃（输入状态机参考 Artifacts 的「云朵瓶」）。
 *
 * <p>原版的跳跃键状态存在 {@code LivingEntity#jumping} 这个 protected 字段里，服务端没有公开读取方式，
 * 所以这里在客户端判定、再上报服务端做权威结算。
 *
 * <p>两个状态位是手感的关键：
 * <ul>
 *     <li>{@code airJumpsUsed}：按配置的 0~8 次计数，落地或攀爬时清零；</li>
 *     <li>{@code hasReleasedJumpKey}：落地 / 攀爬时置假，**空中松开过跳跃键**才置真 ——
 *     用来排除「地面起跳的那一次按键」，否则那一次就会把这段离地的额外跳跃提前吃掉。</li>
 * </ul>
 *
 * <p>触发时先本地施加一次（{@link HoverFlight#jump} 客户端预测，立刻起效、无延迟），
 * 同时发包让服务端做同样的权威施加；服务端收到后仍会完整校验一次。
 *
 * <p>用 FORGE 总线订阅（客户端 tick 属于游戏事件总线），value = Dist.CLIENT 保证专用服务端不加载本类。
 */
@Mod.EventBusSubscriber(modid = Apocrypha.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ApocryphaClientInput {
	/** 本段离地已经用掉多少次额外跳跃 */
	private static int airJumpsUsed;
	/** 离开地面之后是否松开过跳跃键（用来排除地面起跳的那次按键） */
	private static boolean hasReleasedJumpKey;
	private static AirJumpSettingsMessage settings;

	private ApocryphaClientInput() {
	}

	@SubscribeEvent
	public static void onClientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.level == null) {
			airJumpsUsed = 0;
			hasReleasedJumpKey = false;
			return;
		}
		if (settings == null || !settings.enabled()) {
			airJumpsUsed = 0;
			hasReleasedJumpKey = false;
			return;
		}
		// 落地或攀爬：视为一段新的离地
		if (player.onGround() || player.onClimbable()) {
			airJumpsUsed = 0;
			hasReleasedJumpKey = false;
			return;
		}
		// 空中松开跳跃键 → 之后的那次按下才算一次"额外的跳跃"
		if (!player.input.jumping) {
			hasReleasedJumpKey = true;
			return;
		}
		if (!hasReleasedJumpKey || player.getAbilities().flying || player.isPassenger()) {
			return;
		}
		// 客户端先自查一次（服务端还会再校验），避免对没戴饰品/不可用的玩家发无用的包
		if (!CurioHelper.wears(player, Apocrypha.INVERSE_FEATHER_HOVER.get())) {
			return;
		}
		if (!consumeAirJump(settings)) {
			return;
		}
		// 每一次额外跳跃都必须重新松开再按下，长按不能连续消耗多次预算。
		hasReleasedJumpKey = false;
		ApocryphaNetworking.CHANNEL.sendToServer(new AirJumpMessage());
		// 本地预测：立刻起效，不用等服务端回包
		HoverFlight.jump(player, settings.velocity());
	}

	public static void acceptSettings(AirJumpSettingsMessage serverSettings) {
		settings = serverSettings;
	}

	/** 当前连接允许的空中跳跃次数，未收到同步或模组禁用时为 0。 */
	public static int airJumpLimit() {
		return settings == null || !settings.enabled() ? 0 : settings.jumps();
	}

	@SubscribeEvent
	public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
		settings = null;
		airJumpsUsed = 0;
		hasReleasedJumpKey = false;
	}

	private static boolean consumeAirJump(AirJumpSettingsMessage serverSettings) {
		if (serverSettings == null || !serverSettings.enabled() || airJumpsUsed >= serverSettings.jumps()) {
			return false;
		}
		airJumpsUsed++;
		return true;
	}

	/** 自检用：复位并测试与实战共用的空中跳跃预算状态机。 */
	public static void resetAirJumpForTest() {
		if (Boolean.getBoolean("summy_apocrypha.devcheck")) {
			airJumpsUsed = 0;
			hasReleasedJumpKey = false;
		}
	}

	/** 自检用：模拟一次空中按键消费。 */
	public static boolean consumeAirJumpForTest(AirJumpSettingsMessage serverSettings) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") && consumeAirJump(serverSettings);
	}

	/** 自检用：核验客户端实际收到了服务端登录快照。 */
	public static AirJumpSettingsMessage receivedSettingsForTest() {
		return Boolean.getBoolean("summy_apocrypha.devcheck") ? settings : null;
	}
}
