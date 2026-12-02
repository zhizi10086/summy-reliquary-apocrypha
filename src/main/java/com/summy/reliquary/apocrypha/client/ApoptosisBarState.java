package com.summy.reliquary.apocrypha.client;

import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.world.level.Level;

/**
 * 「凋亡损伤条」在客户端的缓存（**纯数据**：只用到基本类型与 Map，服务端加载也无副作用）。
 *
 * <p>数据由 {@code ApoptosisBarMessage} 写入；之后客户端每 tick 本地衰减，因此服务端不必逐 tick 发包
 * （只在阶段切换与节流间隔上补发一次）。
 */
public final class ApoptosisBarState {
	/** 累积比例和阶段计时均由服务端提供。 */
	public static final class Entry {
		private final float accumulatedProgress;
		private final int injuredTotalTicks;
		private final int resistTotalTicks;
		public int injuredTicks;
		public int resistTicks;

		private Entry(float accumulatedProgress, int injuredTicks, int resistTicks,
				int injuredTotalTicks, int resistTotalTicks) {
			this.accumulatedProgress = accumulatedProgress;
			this.injuredTicks = injuredTicks;
			this.resistTicks = resistTicks;
			this.injuredTotalTicks = injuredTotalTicks;
			this.resistTotalTicks = resistTotalTicks;
		}

		public float progress() {
			if (injuredTicks > 0) {
				return Mth.clamp(injuredTicks / (float) injuredTotalTicks, 0.0F, 1.0F);
			}
			if (resistTicks > 0) {
				return Mth.clamp(resistTicks / (float) resistTotalTicks, 0.0F, 1.0F);
			}
			return accumulatedProgress;
		}
	}

	private static final Map<Integer, Entry> ENTRIES = new HashMap<>();

	private ApoptosisBarState() {
	}

	/** 收到服务端同步：整条覆盖 */
	public static void accept(int entityId, float accumulatedProgress, int injuredTicks, int resistTicks,
			int injuredTotalTicks, int resistTotalTicks) {
		if (accumulatedProgress <= 0.0F && injuredTicks <= 0 && resistTicks <= 0) {
			remove(entityId);
			return;
		}
		ENTRIES.put(entityId, new Entry(Mth.clamp(accumulatedProgress, 0.0F, 1.0F),
				Math.max(0, injuredTicks), Math.max(0, resistTicks),
				Math.max(1, injuredTotalTicks), Math.max(1, resistTotalTicks)));
	}

	/** 当前缓存（没有就返回 null） */
	public static Entry get(int entityId) {
		return ENTRIES.get(entityId);
	}

	/** 客户端每 tick：本地衰减（损伤状态期间条按同一速率回退），全部归零后移除 */
	public static void tick(Level level) {
		if (ENTRIES.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<Integer, Entry>> iterator = ENTRIES.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<Integer, Entry> mapEntry = iterator.next();
			// 目标卸载、死亡或换维度后不再存在于当前客户端世界，立即丢弃旧缓存。
			if (level == null || level.getEntity(mapEntry.getKey()) == null) {
				iterator.remove();
				continue;
			}
			Entry entry = mapEntry.getValue();
			if (entry.injuredTicks > 0) {
				entry.injuredTicks--;
			} else if (entry.resistTicks > 0) {
				entry.resistTicks--;
			}
			if (entry.injuredTicks <= 0 && entry.resistTicks <= 0 && entry.accumulatedProgress <= 0.0F) {
				iterator.remove();
			}
		}
	}

	/** 手动移除（例如目标消失） */
	public static void remove(int entityId) {
		ENTRIES.remove(entityId);
	}

	/** 退出世界 / 断开连接时清空 */
	public static void clear() {
		ENTRIES.clear();
	}
}
