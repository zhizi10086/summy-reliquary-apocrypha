package com.summy.reliquary.apocrypha.effect;

import com.summy.reliquary.apocrypha.Apocrypha;
import com.summy.reliquary.apocrypha.config.ApocryphaConfig;
import com.summy.reliquary.apocrypha.net.ApocryphaNetworking;
import com.summy.reliquary.apocrypha.net.ApoptosisBarMessage;
import com.summy.reliquary.effect.ShadowDash;
import com.summy.reliquary.effect.TrueDamageLimits;
import com.summy.reliquary.util.CurioHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 恶魔线「凋亡」套系的核心机制（服务端）：凋亡损伤条、爆条、损伤状态、损伤抵抗、元素伤害。
 *
 * <p>**循环**：只有佩戴「堕天」的玩家可用**近战直击**推进损伤；每次增加固定点数，达到 `bar_max`
 * → **爆条**（元素伤害）→ 条置满并随**损伤状态**（默认 5 秒）
 * 线性回退到 0 —— 期间目标每次受伤额外附加元素伤害、治疗被削减；条归 0 后进入**损伤抵抗**（默认 5 秒）。
 * **损伤状态与损伤抵抗期间都不再累积损伤值**，所以一次爆条后 10 秒内同一目标不会再爆条。
 *
 * <p>**扩充件口径**（全部由「引爆者」的佩戴决定，并落到目标状态上）：同戴「堕天」与「坠羽」时爆伤改为
 * 「本轮推条那几刀伤害之和 × 比例」、附加比例换成坠羽那一档，且爆条瞬间在引爆者背后展开翅膀
 * （见 {@link FallenPlumeWings}）；只戴「堕天」时是固定的 {@code burst_damage} 与基础附加比例；
 * 戴「笞心」时最终爆伤与附加比例再各 ×1.5，并给本段损伤状态开启**斩杀**（见 {@link #tryExecute}）。
 *
 * <p>**时间口径**：损伤状态 / 抵抗都存"到期时刻"（关卡 gameTime），所以读档、长时间离线、
 * 甚至状态中途退出游戏都不会留下卡死的残留（旧键不再读取 = 旧存档等价于已结束）。
 * 累积阶段若连续 {@code idle_clear_seconds}（默认 30）秒没被推过条，进度与累计伤害一起清零。
 *
 * <p>**元素伤害**：独立伤害类型，自带四个 {@code bypasses_*} 标签（无视护甲 / 保护附魔 / 抗性 / 效果），
 * 并且金额**钉住** —— 在 {@link LivingHurtEvent}（LOWEST）把金额改回我们发出的固定值，并登记在
 * SR 固定真伤黑名单与 SE 死神祝福排除标签中；固定值绝对优先，事件链上的其它增伤与减伤也会被还原。
 * 与 SE 的配合：该类型挂在
 * {@code #summy_enchantment:no_dodge} 标签里，因此不会被「灵动步伐」闪避。
 *
 * <p>数据存目标实体的持久数据（SRA 根键），随存档保存；计时只遍历 {@link #ACTIVE} 登记表，
 * 不做全实体扫描。目标是玩家时，额外用原版 Boss 条在屏幕顶部显示（见 {@link #updateBossBar}）。
 */
public final class Apoptosis {
	private static final String ROOT = "summy_reliquary_apocrypha";
	private static final String VALUE = "apoptosis_value";
	/**
	 * 损伤状态的**到期时刻**（取目标所在关卡的时间）。
	 *
	 * <p>为什么存"到期时刻"而不是"剩余 tick"：倒计时只有被 {@link #ACTIVE} 遍历到才会递减，
	 * 而这张表只在爆条那一刻入表 —— 一旦在状态中途退出游戏，读档后那个目标会**永远**停在
	 * 「损伤状态」里（一直吃附加伤害、而且再也爆不了条）。换成绝对时间后，读档 / 长时间离线
	 * 都会自然过期，等价于自愈；旧键（`apoptosis_injured_ticks` / `apoptosis_resist_ticks`）不再读取。
	 */
	private static final String INJURED_UNTIL = "apoptosis_injured_until";
	/** 损伤抵抗的到期时刻（同一套时间口径） */
	private static final String RESIST_UNTIL = "apoptosis_resist_until";
	/** 本轮累计里「推条那几刀」的伤害之和：2 号件（坠羽）的爆伤口径要用它 */
	private static final String PUSH_DAMAGE = "apoptosis_push_damage";
	/** 本段损伤状态的附加伤害比例（%）：爆条那一刻由引爆者的佩戴决定并写下来 */
	private static final String EXTRA_PERCENT = "apoptosis_extra_percent";
	/** 最近一次被推条的时刻：用于「连续 N 秒没有被推过条就清空进度」 */
	private static final String LAST_PUSH = "apoptosis_last_push";
	/** 本段损伤状态是否已经斩杀过（每段状态只落地一次） */
	private static final String EXECUTE_USED = "apoptosis_execute_used";
	/** 本段损伤状态的斩杀归属：爆条时同戴堕天与笞心的引爆者 UUID */
	private static final String EXECUTE_OWNER = "apoptosis_execute_owner";
	/** 本次损伤爆发的实际结算值：5 号件（终歌）的每秒灼伤与日志要用它 */
	private static final String BURST_DAMAGE = "apoptosis_burst_damage";
	/** 本段状态是否由终歌引爆者开启每秒灼伤 */
	private static final String SONG_ENABLED = "apoptosis_song_enabled";
	/** 本段损伤状态的减疗比例（%）：爆条那一刻由引爆者的佩戴决定 */
	private static final String HEAL_REDUCTION = "apoptosis_heal_reduction";
	/** 本段损伤状态目标的受伤加成（%）：爆条那一刻由引爆者的佩戴决定 */
	private static final String DAMAGE_TAKEN_BONUS = "apoptosis_damage_taken_bonus";
	/** 本段损伤状态里「终歌灼伤」已经结算过几笔（每秒一笔，最多 `injured_seconds` 笔） */
	private static final String SONG_TICKS_PAID = "apoptosis_song_ticks_paid";

	/** 本模组元素伤害类型的 id：钉住与「防递归」判定都用它 */
	private static final String ELEMENT_ID = "summy-reliquary-apocrypha.apoptosis_element";
	/** SE 的可选软兼容附魔 id；SE 未安装时注册表返回 null。 */
	private static final ResourceLocation SE_SURPRISE = ResourceLocation.fromNamespaceAndPath(
			"summy_enchantment", "surprise");
	private static final ResourceLocation SE_ELECTRIC_BLADE = ResourceLocation.fromNamespaceAndPath(
			"summy_enchantment", "electric_blade");
	/** SE 电刀配置上限为每段 20 tick、最高 4 段；额外留出结算缓冲。 */
	private static final long ELECTRIC_CREDIT_WINDOW_TICKS = 100L;
	/** 同步节流：客户端会本地衰减，所以每 N tick 补发一次即可 */
	private static final int SYNC_INTERVAL_TICKS = 5;

	/** 元素伤害的钉住值：发伤前写入，LivingHurtEvent（LOWEST）里改回去 */
	private static float pendingElementDamage;
	/** 最近一次元素伤害实际落地金额（只服务调试日志） */
	private static float lastElementAmount;

	/** 活跃目标 → 所在关卡（只在这里推计时与同步） */
	private static final Map<UUID, ServerLevel> ACTIVE = new HashMap<>();
	/** 玩家受害者 → 屏幕顶部的 Boss 条 */
	private static final Map<UUID, ServerBossEvent> BOSS_BARS = new HashMap<>();
	/** 本次原始命中进入时目标已受损伤，留待最终扣血阶段判定。 */
	private static final Set<ExecuteHit> EXECUTE_HITS = new HashSet<>();

	private record ExecuteHit(LivingEntity target, DamageSource source) {
	}
	/** 玩家 → 本 tick 发生过普通左键攻击的标记；横扫沿用同一 tick 窗口 */
	private static final Map<UUID, Long> MELEE_ATTACK_TICKS = new HashMap<>();
	/** 普通攻击主目标，仅用于日志区分左键与横扫。 */
	private static final Map<UUID, Integer> MELEE_MAIN_TARGETS = new HashMap<>();
	/** 本 tick 已经计入的可信近战命中：同一攻击者对同一目标最多推一次 */
	private static final Set<MeleeHit> MELEE_HITS = new HashSet<>();
	/** 普通攻击跨越后续数 tick 的 SE 出其不意/电刀信用。 */
	private static final Map<UUID, MeleeContext> MELEE_CONTEXTS = new HashMap<>();

	/** 一次可信近战命中的去重键（攻击者 + 目标实体 id + 服务端 tick） */
	private record MeleeHit(UUID attacker, int targetId, long tick) {
	}

	/** 一次计入推条的来源说明。 */
	private record MeleeCredit(ServerPlayer attacker, String source) {
	}

	/** 普通攻击及其可选 SE 追加伤害的信用窗口。 */
	private static final class MeleeContext {
		private final long attackTick;
		private final long electricExpiresTick;
		private final int surpriseLevel;
		private final int electricLevel;
		private final Set<Integer> initialTargets = new HashSet<>();
		private final Set<Integer> surpriseTargets = new HashSet<>();
		private final Set<Integer> electricTargets = new HashSet<>();

		private MeleeContext(long attackTick, long electricExpiresTick, int surpriseLevel, int electricLevel) {
			this.attackTick = attackTick;
			this.electricExpiresTick = electricExpiresTick;
			this.surpriseLevel = surpriseLevel;
			this.electricLevel = electricLevel;
		}
	}

	private Apoptosis() {
	}

	// ==================== 数据读写 ====================

	private static CompoundTag data(LivingEntity target) {
		CompoundTag persistent = target.getPersistentData();
		if (!persistent.contains(ROOT, CompoundTag.TAG_COMPOUND)) {
			persistent.put(ROOT, new CompoundTag());
		}
		return persistent.getCompound(ROOT);
	}

	/** 世界时间（目标所在关卡的 gameTime：随存档持久，各维度同 tick 推进） */
	private static long now(LivingEntity target) {
		return target.level().getGameTime();
	}

	/** 损伤状态的总时长（tick） */
	private static int injuredTotalTicks() {
		return Math.max(1, ApocryphaConfig.apoptosisInjuredSeconds() * 20);
	}

	/**
	 * 当前凋亡损伤值（0 ~ bar_max）。
	 *
	 * <p>损伤状态期间按**剩余时间派生**（条从满线性回退到 0），其余时候读累计值。
	 */
	public static double value(LivingEntity target) {
		CompoundTag data = data(target);
		long now = now(target);
		long injuredUntil = data.getLong(INJURED_UNTIL);
		if (injuredUntil <= now) {
			return Math.max(0.0D, data.getDouble(VALUE));
		}
		double barMax = Math.max(1.0D, ApocryphaConfig.apoptosisBarMax());
		double fraction = (injuredUntil - now) / (double) injuredTotalTicks();
		return barMax * Math.max(0.0D, Math.min(1.0D, fraction));
	}

	/** 损伤状态剩余 tick（&gt; 0 表示处于损伤状态） */
	public static int injuredTicks(LivingEntity target) {
		return (int) Math.max(0L, data(target).getLong(INJURED_UNTIL) - now(target));
	}

	/** 损伤抵抗剩余 tick（&gt; 0 表示处于抵抗状态） */
	public static int resistTicks(LivingEntity target) {
		return (int) Math.max(0L, data(target).getLong(RESIST_UNTIL) - now(target));
	}

	/** 是否处于损伤状态 */
	public static boolean isInjured(LivingEntity target) {
		return data(target).getLong(INJURED_UNTIL) > now(target);
	}

	/** 自检用：直接构造损伤/抵抗状态，避免依赖随机攻击时序 */
	public static void setStateForTest(LivingEntity target, int injuredTicks, int resistTicks) {
		setStateForTest(target, injuredTicks, resistTicks, null);
	}

	/** 自检用：构造带斩杀归属的损伤状态 */
	public static void setStateForTest(LivingEntity target, int injuredTicks, int resistTicks, UUID executeOwner) {
		if (!Boolean.getBoolean("summy_apocrypha.devcheck")) {
			return;
		}
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		CompoundTag data = data(target);
		long now = now(target);
		data.putLong(INJURED_UNTIL, now + Math.max(0, injuredTicks));
		data.putLong(RESIST_UNTIL, now + Math.max(0, resistTicks));
		data.putDouble(VALUE, injuredTicks > 0 ? Math.max(1.0D, ApocryphaConfig.apoptosisBarMax()) : 0.0D);
		data.putDouble(PUSH_DAMAGE, 0.0D);
		data.putBoolean(EXECUTE_USED, false);
		data.putDouble(BURST_DAMAGE, 0.0D);
		data.putBoolean(SONG_ENABLED, false);
		data.putDouble(HEAL_REDUCTION, 0.0D);
		data.putDouble(DAMAGE_TAKEN_BONUS, 0.0D);
		data.putInt(SONG_TICKS_PAID, 0);
		if (executeOwner == null) {
			data.remove(EXECUTE_OWNER);
		} else {
			data.putUUID(EXECUTE_OWNER, executeOwner);
		}
		data.putLong(LAST_PUSH, now);
		markActive(level, target);
	}

	/** 自检用：安排首笔或末笔终歌，仍交给正常的服务端 tick 结算。 */
	public static void armFinalSongForTest(LivingEntity target, boolean lastPulse, double burstDamage) {
		if (!Boolean.getBoolean("summy_apocrypha.devcheck")) {
			return;
		}
		int total = injuredTotalTicks();
		setStateForTest(target, lastPulse ? 1 : Math.max(1, total - 20), 0);
		CompoundTag tag = data(target);
		tag.putBoolean(SONG_ENABLED, true);
		tag.putDouble(BURST_DAMAGE, burstDamage);
		tag.putInt(SONG_TICKS_PAID, lastPulse ? total / 20 - 1 : 0);
	}

	/** 自检用：清掉某个目标的凋亡状态与活跃登记 */
	public static void clearForTest(LivingEntity target) {
		if (!Boolean.getBoolean("summy_apocrypha.devcheck")) {
			return;
		}
		ACTIVE.remove(target.getUUID());
		removeBar(target.getUUID());
		CompoundTag data = data(target);
		data.remove(INJURED_UNTIL);
		data.remove(RESIST_UNTIL);
		data.remove(VALUE);
		data.remove(PUSH_DAMAGE);
		data.remove(EXTRA_PERCENT);
		data.remove(LAST_PUSH);
		data.remove(EXECUTE_USED);
		clearBurstSnapshot(data);
	}

	/** 自检用：走与正式元素伤害一致的钉住、落地和日志路径。 */
	public static boolean dealElementDamageForTest(ServerPlayer attacker, LivingEntity target, float amount) {
		if (!Boolean.getBoolean("summy_apocrypha.devcheck") || !(target.level() instanceof ServerLevel level)) {
			return false;
		}
		return dealElementDamage(level, attacker, target, amount, "自检");
	}

	/** 自检用：读取本段损伤状态是否已经落地过斩杀。 */
	public static boolean executeUsedForTest(LivingEntity target) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") && data(target).getBoolean(EXECUTE_USED);
	}

	/** 自检用：读取本段损伤状态的斩杀归属。 */
	public static UUID executeOwnerForTest(LivingEntity target) {
		if (!Boolean.getBoolean("summy_apocrypha.devcheck")) {
			return null;
		}
		CompoundTag data = data(target);
		return data.contains(EXECUTE_OWNER) ? data.getUUID(EXECUTE_OWNER) : null;
	}

	/** 自检用：读取本段爆伤快照。 */
	public static double burstDamageForTest(LivingEntity target) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") ? data(target).getDouble(BURST_DAMAGE) : 0.0D;
	}

	/** 自检用：本段状态是否开启终歌灼伤。 */
	public static boolean songEnabledForTest(LivingEntity target) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") && data(target).getBoolean(SONG_ENABLED);
	}

	/** 自检用：读取本段附加伤害比例。 */
	public static double extraPercentForTest(LivingEntity target) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") ? extraPercent(target) : 0.0D;
	}

	/** 自检用：读取本段减疗比例。 */
	public static double healReductionForTest(LivingEntity target) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") ? healReductionPercent(target) : 0.0D;
	}

	/** 自检用：读取本段受伤加成。 */
	public static double damageTakenBonusForTest(LivingEntity target) {
		return Boolean.getBoolean("summy_apocrypha.devcheck") ? damageTakenBonusPercent(target) : 0.0D;
	}

	// ==================== 事件 ====================

	/**
	 * 记录真正的普通左键攻击。
	 *
	 * <p>{@code player_attack} 这个伤害 id 本身并不可信：投掷短矛、电刀、遁入暗影等
	 * 都会复用同名伤害源。这里只把 Forge 实际派发的攻击事件当作普通近战窗口，
	 * 同一 tick 内主目标与横扫目标都能通过；其它时机的 {@code player_attack} 不会推条。
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onAttackEntity(AttackEntityEvent event) {
		if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer attacker)
				|| !(attacker.level() instanceof ServerLevel level)) {
			return;
		}
		long tick = level.getServer().getTickCount();
		ItemStack weapon = attacker.getMainHandItem();
		int surpriseLevel = seEnchantmentLevel(weapon, SE_SURPRISE);
		int electricLevel = seEnchantmentLevel(weapon, SE_ELECTRIC_BLADE);
		MELEE_ATTACK_TICKS.put(attacker.getUUID(), tick);
		MELEE_MAIN_TARGETS.put(attacker.getUUID(), event.getTarget().getId());
		MELEE_CONTEXTS.put(attacker.getUUID(), new MeleeContext(tick,
				tick + (electricLevel > 0 ? ELECTRIC_CREDIT_WINDOW_TICKS : 1L),
				surpriseLevel, electricLevel));
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onLivingHurt(LivingHurtEvent event) {
		if (!(event.getEntity().level() instanceof ServerLevel level)) {
			return;
		}
		LivingEntity target = event.getEntity();
		DamageSource source = event.getSource();

		// ① 本模组的元素伤害：把金额钉回固定值（不吃 SR / SE 正面增伤）
		if (ELEMENT_ID.equals(source.getMsgId())) {
			if (!event.isCanceled()) {
				event.setAmount(pendingElementDamage);
			}
			lastElementAmount = event.isCanceled() ? 0.0F : event.getAmount();
			return;
		}

		if (event.isCanceled() || !ApocryphaConfig.enable()) {
			return;
		}
		ExecuteHit executeHit = new ExecuteHit(target, source);
		EXECUTE_HITS.remove(executeHit);
		// 取「触发那一刻」的损伤状态快照：这一刀若正好推满触发爆条，它本身不该再吃附加伤害
		// （损伤状态是爆条之后才开始的，口径与天使线「在下落状态的那一刻判定」一致）
		boolean wasInjured = isInjured(target);
		// 终歌（5 号件）：本段损伤状态的目标受到的最终伤害 +N%（元素伤害在 ① 里已经钉住，不受影响）
		double takenBonus = wasInjured ? damageTakenBonusPercent(target) : 0.0D;
		if (takenBonus > 0.0D) {
			event.setAmount((float) (event.getAmount() * (1.0D + takenBonus / 100.0D)));
		}
		// 读档 / 长时间离线后残留的状态或进度：只要目标被碰过，就重新纳入计时表（自愈 + 让头顶条重新同步）
		resumeIfCarrying(level, target);

	// ② 只有可信近战才推条 / 削减抵抗：普通左键、横扫、遁入暗影实际斩击，
	// 以及 SE「出其不意」和「电刀」的可核验追加命中。投掷物、弓箭与其它法术特效不会进入这里。
		MeleeCredit meleeCredit = trustedMeleeCredit(level, source, target);
		if (meleeCredit != null) {
			ServerPlayer meleeAttacker = meleeCredit.attacker();
			if (wearsFallenHeaven(meleeAttacker)) {
				push(level, meleeAttacker, target, event.getAmount(), meleeCredit.source());
			}
			if (CurioHelper.wears(meleeAttacker, Apocrypha.WITHERED_BRUSH.get())) {
				cutResistance(meleeAttacker, target);
			}
		}

		// ③ 损伤状态：这一次受伤额外附加元素伤害（比例由引爆那一刻定死在目标数据里）
		if (wasInjured) {
			float extra = event.getAmount() * (float) (extraPercent(target) / 100.0D);
			Entity causing = source.getEntity();
			dealElementDamage(level, causing instanceof ServerPlayer player ? player : null, target, extra, "附加");
			if (causing instanceof ServerPlayer player && target.isAlive()
					&& CurioHelper.wears(player, Apocrypha.SCOURGED_HEART.get())) {
				EXECUTE_HITS.add(executeHit);
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onFinalDamage(LivingDamageEvent event) {
		LivingEntity target = event.getEntity();
		DamageSource source = event.getSource();
		if (!(target.level() instanceof ServerLevel level)
				|| !EXECUTE_HITS.remove(new ExecuteHit(target, source)) || !target.isAlive()
				|| !ApocryphaConfig.enable() || !isInjured(target) || !(event.getAmount() > 0.0F)) {
			return;
		}
		// Forge 在应用最终生命伤害前发出事件，护甲、抗性和吸收已计入该金额。
		tryExecute(level, target, source, target.getHealth() - event.getAmount());
	}

	/**
	 * 判断这次伤害是否来自真正会推条近战动作。
	 *
	 * <p>普通左键由 {@link #onAttackEntity} 建立本 tick 窗口；遁入暗影的基础斩击和强力斩
	 * 由 {@link ShadowDash#isResolving(ServerPlayer)} 识别。最后用攻击者、目标、tick 去重，
	 * 所以同一次挥刀随后产生的出其不意、斩杀追加或其它 {@code player_attack} 不会重复计数。
	 */
	private static MeleeCredit trustedMeleeCredit(ServerLevel level, DamageSource source, LivingEntity target) {
		if (!(source.getDirectEntity() instanceof ServerPlayer attacker)
				|| source.getEntity() != attacker
				|| attacker == target
				// getMsgId() 返回伤害类型的 message_id（原版近战是 "player"），
				// 不能拿注册表 id "minecraft:player_attack" 比较。
				|| !source.is(DamageTypes.PLAYER_ATTACK)) {
			return null;
		}
		UUID attackerId = attacker.getUUID();
		long tick = level.getServer().getTickCount();
		MeleeHit hit = new MeleeHit(attackerId, target.getId(), tick);
		boolean normalAttack = MELEE_ATTACK_TICKS.getOrDefault(attackerId, Long.MIN_VALUE) == tick;
		MeleeContext context = MELEE_CONTEXTS.get(attackerId);
		if (normalAttack) {
			if (MELEE_HITS.add(hit)) {
				if (context != null) {
					context.initialTargets.add(target.getId());
				}
				String kind = MELEE_MAIN_TARGETS.getOrDefault(attackerId, Integer.MIN_VALUE) == target.getId()
						? "普通左键"
						: "横扫";
				return new MeleeCredit(attacker, kind);
			}
			// SE 的出其不意会在同一 Player.attack 内、同一目标同一 tick 再打一次。
			// 只有主命中实际落地、且主手确实带 SE surprise 时才发一次额外信用。
			if (context != null && context.surpriseLevel > 0
					&& context.initialTargets.contains(target.getId())
					&& context.surpriseTargets.add(target.getId())) {
				return new MeleeCredit(attacker, "出其不意");
			}
			return null;
		}
		if (ShadowDash.isResolving(attacker)) {
			return MELEE_HITS.add(hit) ? new MeleeCredit(attacker, "遁入暗影") : null;
		}
		// SE 电刀在同 tick（0 延迟）或后续 tick 用 player_attack 结算。按攻击时记录的电刀等级、
		// 最大配置窗口，要求主命中实际落地，排除本次主命中/横扫目标，
		// 并限制最多 electricLevel 个新增目标。
		if (context != null && context.electricLevel > 0
				&& !context.initialTargets.isEmpty()
				// SE 允许 0 tick 延迟；此时电刀会在同一服务端 tick 的 END 阶段结算。
				&& tick >= context.attackTick && tick <= context.electricExpiresTick
				&& !context.initialTargets.contains(target.getId())
				&& !context.electricTargets.contains(target.getId())
				&& context.electricTargets.size() < context.electricLevel) {
			context.electricTargets.add(target.getId());
			return new MeleeCredit(attacker, "电刀");
		}
		return null;
	}

	/** 通过注册表 id 读取可选 SE 附魔等级；未安装 SE 或无该附魔时返回 0。 */
	private static int seEnchantmentLevel(ItemStack stack, ResourceLocation id) {
		var enchantment = ForgeRegistries.ENCHANTMENTS.getValue(id);
		return enchantment == null || stack.isEmpty()
				? 0
				: EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack);
	}

	/** 自检用：清掉同 tick 的近战窗口，避免测试攻击污染后续伤害用例。 */
	public static void clearMeleeWindowsForTest() {
		if (Boolean.getBoolean("summy_apocrypha.devcheck")) {
			MELEE_ATTACK_TICKS.clear();
			MELEE_MAIN_TARGETS.clear();
			MELEE_HITS.clear();
			MELEE_CONTEXTS.clear();
		}
	}

	/** 自检用：构造指定 SE 追加命中等级的近战信用窗口。 */
	public static void prepareSeMeleeContextForTest(ServerPlayer player, LivingEntity mainTarget,
			long attackTick, int surpriseLevel, int electricLevel) {
		if (!Boolean.getBoolean("summy_apocrypha.devcheck")) {
			return;
		}
		clearMeleeWindowsForTest();
		MELEE_ATTACK_TICKS.put(player.getUUID(), attackTick);
		MELEE_MAIN_TARGETS.put(player.getUUID(), mainTarget.getId());
		MeleeContext context = new MeleeContext(attackTick,
				attackTick + (electricLevel > 0 ? ELECTRIC_CREDIT_WINDOW_TICKS : 1L),
				surpriseLevel, electricLevel);
		context.initialTargets.add(mainTarget.getId());
		MELEE_CONTEXTS.put(player.getUUID(), context);
	}

	/** 目标身上还留着未过期的状态或未清空的进度时，把它重新纳入计时表（读档自愈） */
	private static void resumeIfCarrying(ServerLevel level, LivingEntity target) {
		CompoundTag data = data(target);
		if (data.getLong(INJURED_UNTIL) > 0L || data.getLong(RESIST_UNTIL) > 0L
				|| data.getDouble(VALUE) > 0.0D) {
			markActive(level, target);
		}
	}

	/**
	 * 抵抗削减（4 号件「枯笔」）：近战直击「损伤抵抗中」的目标，把它的抵抗到期时刻往前挪若干秒。
	 *
	 * <p>每刀最多减一次；减到 ≤ 现在即抵抗立刻结束（目标马上又能被推条）；不在抵抗期就什么也不做。
	 */
	private static void cutResistance(ServerPlayer cutter, LivingEntity target) {
		int seconds = Math.max(0, ApocryphaConfig.apoptosisResistanceCutSecondsWithFourth());
		if (seconds <= 0) {
			return;
		}
		CompoundTag data = data(target);
		long now = now(target);
		long before = data.getLong(RESIST_UNTIL);
		if (before <= now) {
			return; // 不在抵抗期
		}
		long after = Math.max(now, before - seconds * 20L);
		data.putLong(RESIST_UNTIL, after);
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info(String.format("[凋亡] 抵抗削减：%s ← %s（抵抗 %.1f 秒 → %.1f 秒）",
					target.getName().getString(), cutter.getName().getString(),
					(before - now) / 20.0D, (after - now) / 20.0D));
		}
	}

	/**
	 * 斩杀（3 号件「笞心」）：**目标受伤后**若生命值 ≤ 最大生命 × 阈值%，补上一击「最大生命 × 比例%」的元素伤害。
	 *
	 * <p>激活条件：本次爆条的引爆者同时佩戴「堕天」与「笞心」，且之后每次造成伤害时仍是该玩家并
	 * 继续同时佩戴两件。没有这个归属就完全不判断。每段损伤状态只落地一次；这一刀本身就打死目标时不补
	 * （避免抢走原本的死亡信息）。
	 */
	private static void tryExecute(ServerLevel level, LivingEntity target, DamageSource source, float remaining) {
		CompoundTag data = data(target);
		Entity causing = source.getEntity();
		if (!(causing instanceof ServerPlayer player)
				|| !CurioHelper.wears(player, Apocrypha.SCOURGED_HEART.get())) {
			return; // 没有被佩戴笞心的人激活 —— 连判断都不做（也不记日志）
		}
		UUID owner = data.contains(EXECUTE_OWNER) ? data.getUUID(EXECUTE_OWNER) : null;
		String gateReason = !wearsFallenHeaven(player) ? "未同戴堕天"
				: owner == null ? "本段未登记斩杀"
				: !player.getUUID().equals(owner) ? "非本段引爆者" : "";
		float maxHealth = target.getMaxHealth();
		double threshold = maxHealth * (ApocryphaConfig.apoptosisExecuteThresholdPercent() / 100.0D);
		boolean used = data.getBoolean(EXECUTE_USED);
		String reason = !gateReason.isEmpty() ? gateReason
				: used ? "本段已斩"
				: remaining <= 0.0F ? "这一刀已致死"
				: remaining > threshold ? "血量未达阈值" : "";
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info(String.format(
					"[凋亡] 斩杀判定：%s ← %s 本击结算血量 %.1f/%.1f（阈值 %.0f%%，本段已斩=%s）→ %s",
					target.getName().getString(), player.getName().getString(), Math.max(0.0F, remaining), maxHealth,
					ApocryphaConfig.apoptosisExecuteThresholdPercent(), used ? "是" : "否",
					reason.isEmpty() ? "触发" : "未触发（" + reason + "）"));
		}
		if (!reason.isEmpty()) {
			return;
		}
		float executeDamage = (float) (maxHealth
				* (ApocryphaConfig.apoptosisExecuteDamagePercentOfMax() / 100.0D));
		if (executeDamage <= 0.0F) {
			return;
		}
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info(String.format("[凋亡] 斩杀：%s ← %s（最大生命 %.2f × %.0f%% = %.2f 点元素伤害）",
					target.getName().getString(), player.getName().getString(), maxHealth,
					ApocryphaConfig.apoptosisExecuteDamagePercentOfMax(), executeDamage));
		}
		if (dealElementDamage(level, player, target, executeDamage, "斩杀")) {
			data.putBoolean(EXECUTE_USED, true);
		}
	}

	/** 是否佩戴凋亡唯一基础入口「堕天」。 */
	private static boolean wearsFallenHeaven(ServerPlayer player) {
		return CurioHelper.wears(player, Apocrypha.FALLEN_HEAVEN.get());
	}

	/** 本段损伤状态的附加伤害比例（%）：爆条时写死，读不到就退回配置默认值 */
	private static double extraPercent(LivingEntity target) {
		CompoundTag data = data(target);
		return data.contains(EXTRA_PERCENT) ? data.getDouble(EXTRA_PERCENT)
				: ApocryphaConfig.apoptosisExtraDamagePercent();
	}

	/** 本段损伤状态的减疗比例（%）：爆条时写死，读不到就退回配置默认值 */
	private static double healReductionPercent(LivingEntity target) {
		CompoundTag data = data(target);
		return data.contains(HEAL_REDUCTION) ? data.getDouble(HEAL_REDUCTION)
				: ApocryphaConfig.apoptosisHealReductionPercent();
	}

	/** 本段损伤状态目标的受伤加成（%）：爆条时写死，没写过就是 0 */
	private static double damageTakenBonusPercent(LivingEntity target) {
		return data(target).getDouble(DAMAGE_TAKEN_BONUS);
	}

	@SubscribeEvent
	public static void onLivingHeal(LivingHealEvent event) {
		if (!(event.getEntity().level() instanceof ServerLevel) || !ApocryphaConfig.enable()) {
			return;
		}
		if (!isInjured(event.getEntity())) {
			return;
		}
		// 减疗比例取「本段损伤状态写下的值」：只戴堕天 50%，戴终歌 95%
		double factor = 1.0D - healReductionPercent(event.getEntity()) / 100.0D;
		float clamped = (float) Math.max(0.0D, Math.min(1.0D, factor));
		event.setAmount(event.getAmount() * clamped);
	}

	/**
	 * 近战窗口的 tick 生命周期。
	 *
	 * <p>普通左键伤害在本 tick 的实体更新阶段已经全部落地；到 END 阶段先关闭窗口，
	 * 可以挡住电刀等允许在 {@code 0 tick} 后于 tick 末尾再次调用 {@code playerAttack} 的链式伤害。
	 * 遁入暗影走独立状态，不依赖这里的窗口。
	 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onMeleeWindowTick(TickEvent.ServerTickEvent event) {
		if (event.phase == TickEvent.Phase.START) {
			// 普通近战窗口只在当前 tick 有效，避免跨 tick 吞掉投掷或后续技能伤害。
			MELEE_ATTACK_TICKS.clear();
			MELEE_HITS.clear();
			return;
		}
		if (event.phase == TickEvent.Phase.END) {
			MELEE_ATTACK_TICKS.clear();
			MELEE_MAIN_TARGETS.clear();
			MELEE_CONTEXTS.entrySet().removeIf(entry ->
					event.getServer().getTickCount() > entry.getValue().electricExpiresTick);
		}
	}

	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		EXECUTE_HITS.clear();
		tickServer(event.getServer());
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		clear();
	}

	/** 区块载入 / 服务器重启 / 换维度后，按目标持久 NBT 恢复活跃登记 */
	@SubscribeEvent
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel level)
				|| !(event.getEntity() instanceof LivingEntity target)) {
			return;
		}
		resumeIfCarrying(level, target);
	}

	@SubscribeEvent
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level) {
			resumeIfCarrying(level, player);
		}
	}

	@SubscribeEvent
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity target) {
			sendSnapshot(viewer, target);
		}
	}

	@SubscribeEvent
	public static void onStopTracking(PlayerEvent.StopTracking event) {
		if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity target) {
			ApocryphaNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
					new ApoptosisBarMessage(target.getId(), 0.0F, 0, 0, 0, 0));
		}
	}

	@SubscribeEvent
	public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			removeBar(player.getUUID());
			MELEE_ATTACK_TICKS.remove(player.getUUID());
			MELEE_MAIN_TARGETS.remove(player.getUUID());
			MELEE_CONTEXTS.remove(player.getUUID());
		}
	}

	@SubscribeEvent
	public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			// 换维度时先收掉旧 Boss 条，再把持久状态登记到新维度。
			removeBar(player.getUUID());
			if (player.level() instanceof ServerLevel level) {
				resumeIfCarrying(level, player);
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onLivingDeath(LivingDeathEvent event) {
		if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		// 玩家死亡后新实体不会继承临时战斗状态；在 Clone 复制根数据前先清净。
		ACTIVE.remove(player.getUUID());
		removeBar(player.getUUID());
		CompoundTag data = data(player);
		data.remove(VALUE);
		data.remove(INJURED_UNTIL);
		data.remove(RESIST_UNTIL);
		data.remove(PUSH_DAMAGE);
		data.remove(EXTRA_PERCENT);
		data.remove(LAST_PUSH);
		data.remove(EXECUTE_USED);
		clearBurstSnapshot(data);
		sync(player);
	}

	// ==================== 推条 / 爆条 ====================

	private static boolean push(ServerLevel level, ServerPlayer attacker, LivingEntity target, float hitDamage,
			String sourceName) {
		if (!wearsFallenHeaven(attacker)) {
			return false;
		}
		CompoundTag data = data(target);
		long now = now(target);
		// 损伤状态与损伤抵抗一样：期间既不累计、也不能再次爆条（一次爆条后 10 秒内同一目标不会再爆）
		if (data.getLong(INJURED_UNTIL) > now || data.getLong(RESIST_UNTIL) > now) {
			return false;
		}
		double barMax = Math.max(1.0D, ApocryphaConfig.apoptosisBarMax());
		double gain = pushPerHit(attacker);
		double next = data.getDouble(VALUE) + gain;
		// 先把这一刀的金额记进本轮累计：2 号件（坠羽）的爆伤就是这几刀之和 × 比例
		double pushDamage = data.getDouble(PUSH_DAMAGE) + Math.max(0.0F, hitDamage);
		data.putDouble(PUSH_DAMAGE, pushDamage);
		// 空闲清空的计时起点：每次成功推条都刷新
		data.putLong(LAST_PUSH, now);
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info(String.format(
					"[凋亡] 推条：%s ← %s（来源：%s，%.2f → %.2f / %.2f）",
					target.getName().getString(), attacker.getName().getString(), sourceName,
					next - gain, next, barMax));
		}
		if (next >= barMax - 1.0E-6D) {
			burst(level, attacker, target, pushDamage);
			return true;
		}
		data.putDouble(VALUE, next);
		markActive(level, target);
		sync(target);
		return true;
	}

	/** 每次可信近战推进的固定点数：只有同戴堕天与坠羽时才使用坠羽档。 */
	private static double pushPerHit(ServerPlayer attacker) {
		boolean plume = wearsFallenHeaven(attacker)
				&& CurioHelper.wears(attacker, Apocrypha.FALLEN_PLUME.get());
		return Math.max(0.01D, plume
				? ApocryphaConfig.apoptosisPushPerHitWithSecond()
				: ApocryphaConfig.apoptosisPushPerHitBase());
	}

	/** 自检用：直接走与可信近战相同的定值推条入口。 */
	public static boolean pushForTest(ServerPlayer attacker, LivingEntity target, float hitDamage) {
		return Boolean.getBoolean("summy_apocrypha.devcheck")
				&& attacker.level() instanceof ServerLevel level
				&& push(level, attacker, target, hitDamage, "自检");
	}

	/**
	 * 爆条：口径（刀数 / 爆伤 / 附加比例）全部由**引爆者**的佩戴决定，并把附加比例落到目标状态上。
	 *
	 * <p>同戴「堕天」与「坠羽」→ 爆伤 = 本轮推条伤害之和 × 比例（取代固定的 burst_damage）、附加比例取坠羽那一档；
	 * 只戴「堕天」→ 固定 burst_damage 与基础附加比例；戴「笞心」→ 最终爆伤与附加比例再各 ×1.5。
	 */
	private static void burst(ServerLevel level, ServerPlayer attacker, LivingEntity target, double pushDamage) {
		CompoundTag data = data(target);
		long now = now(target);
		boolean base = wearsFallenHeaven(attacker);
		boolean plume = base && CurioHelper.wears(attacker, Apocrypha.FALLEN_PLUME.get());
		boolean third = base && CurioHelper.wears(attacker, Apocrypha.SCOURGED_HEART.get());
		boolean fourth = base && CurioHelper.wears(attacker, Apocrypha.WITHERED_BRUSH.get());
		boolean fifth = base && CurioHelper.wears(attacker, Apocrypha.FINAL_SONG.get());
		double burstDamage = plume
				? pushDamage * (ApocryphaConfig.apoptosisBurstRatioWithSecondPercent() / 100.0D)
				: ApocryphaConfig.apoptosisBurstDamage();
		double extraPercent = plume
				? ApocryphaConfig.apoptosisExtraDamagePercentWithSecond()
				: ApocryphaConfig.apoptosisExtraDamagePercent();
		if (third) {
			// 3 号件「笞心」：最终爆伤与附加比例各 ×1.5（固定 30 → 45；坠羽 60% → 90%）
			burstDamage *= ApocryphaConfig.apoptosisBurstMultiplierWithThird();
			extraPercent *= ApocryphaConfig.apoptosisExtraMultiplierWithThird();
		}
		// 条置满，并在损伤状态期间线性回退到 0
		// 进入损伤状态：条值改为按剩余时间派生，所以累计值清零
		data.putDouble(VALUE, 0.0D);
		data.putLong(INJURED_UNTIL, now + injuredTotalTicks());
		data.putLong(RESIST_UNTIL, 0L);
		// 本段损伤状态的附加比例定下来；本轮推条累计清零（下一轮重新攒）；斩杀每段只算一次
		data.putDouble(EXTRA_PERCENT, extraPercent);
		data.putDouble(PUSH_DAMAGE, 0.0D);
		data.putLong(LAST_PUSH, now);
		data.putBoolean(EXECUTE_USED, false);
		if (third) {
			data.putUUID(EXECUTE_OWNER, attacker.getUUID());
		} else {
			data.remove(EXECUTE_OWNER);
		}
		// 本次爆伤始终留档；只有引爆者同戴终歌时才开启每秒灼伤
		data.putDouble(BURST_DAMAGE, burstDamage);
		data.putBoolean(SONG_ENABLED, fifth);
		data.putDouble(HEAL_REDUCTION, fifth
				? ApocryphaConfig.apoptosisHealReductionPercentWithFifth()
				: ApocryphaConfig.apoptosisHealReductionPercent());
		data.putDouble(DAMAGE_TAKEN_BONUS, fifth
				? ApocryphaConfig.apoptosisDamageTakenBonusPercentWithFifth()
				: 0.0D);
		data.putInt(SONG_TICKS_PAID, 0);
		markActive(level, target);
		sync(target);
		// 2 号件：爆条瞬间在引爆者背后展开翅膀（再次爆条刷新计时）
		if (plume) {
			FallenPlumeWings.flash(attacker);
		}
		// 4 号件：爆条瞬间让目标陷入恐惧（无法移动与攻击；玩家档默认关闭）
		if (fourth) {
			WitheredBrush.applyFear(level, attacker, target);
		}
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info(String.format("[凋亡] 爆条：%s ← %s（元素伤害 %.2f 点%s%s%s）",
					target.getName().getString(), attacker.getName().getString(),
					burstDamage,
					plume ? String.format("，口径：坠羽推条之和 %.2f × %.0f%%、附加 %.0f%%",
							pushDamage,
							ApocryphaConfig.apoptosisBurstRatioWithSecondPercent(), extraPercent) : "",
					third ? String.format("，笞心 ×%.1f", ApocryphaConfig.apoptosisBurstMultiplierWithThird()) : "",
					fifth ? String.format("，终歌：每秒 %.0f%%、减疗 %.0f%%、受伤 +%.0f%%",
							ApocryphaConfig.apoptosisBurstPercentPerSecondWithFifth(),
							ApocryphaConfig.apoptosisHealReductionPercentWithFifth(),
							ApocryphaConfig.apoptosisDamageTakenBonusPercentWithFifth()) : ""));
		}
		dealElementDamage(level, attacker, target, (float) burstDamage, "爆条");
	}

	// ==================== 元素伤害 ====================

	/**
	 * 打出一笔元素伤害：清无敌帧 → 结算 → 不留帧 → 还原速度（无击退）。
	 *
	 * <p>金额会在 {@link #onLivingHurt} 的 LOWEST 里被钉回 {@code amount}，所以外边套的增伤乘区一律无效。
	 *
	 * @return 这一笔是否真的落地（斩杀要靠它决定「本段状态是否已经斩过」）
	 */
	private static boolean dealElementDamage(ServerLevel level, ServerPlayer attacker, LivingEntity target, float amount,
			String kind) {
		if (amount <= 0.0F || !target.isAlive()) {
			return false;
		}
		pendingElementDamage = amount;
		Vec3 velocityBefore = target.getDeltaMovement();
		// 无视无敌帧：先清零
		target.invulnerableTime = 0;
		boolean landed = TrueDamageLimits.hurt(
				target, elementSource(level, attacker), amount);
		if (landed) {
			target.setDeltaMovement(velocityBefore);
			target.hurtMarked = true;
			target.invulnerableTime = 0;
		}
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info(String.format("[凋亡] 元素伤害（%s）：%s 结算 %.2f 点（发出 %.2f，钉住后 %.2f）",
					kind, target.getName().getString(), landed ? lastElementAmount : 0.0F, amount,
					landed ? lastElementAmount : 0.0F));
		}
		return landed;
	}

	/**
	 * 元素伤害源：**直接来源留空**（这样 SR 不会把它当成"玩家近战命中"去做圣光等掷点），
	 * 造成者仍是玩家；数据包缺失时退回原版魔法伤害，避免抛异常打断世界 tick。
	 */
	private static DamageSource elementSource(ServerLevel level, ServerPlayer attacker) {
		var registry = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
		Holder<DamageType> holder = registry
				.getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, Apocrypha.id("apoptosis_element")))
				.orElse(null);
		if (holder == null) {
			return level.damageSources().magic();
		}
		return new DamageSource(holder, null, attacker);
	}

	// ==================== 计时与同步 ====================

	private static void tickServer(MinecraftServer server) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		boolean enabled = ApocryphaConfig.enable();
		long serverTick = server.getTickCount();
		// 灼伤同步触发死亡等事件，回调可能增删活跃目标；本轮只遍历起始时已有的键。
		for (UUID id : List.copyOf(ACTIVE.keySet())) {
			ServerLevel level = ACTIVE.get(id);
			if (level == null) {
				continue;
			}
			Entity entity = level.getEntity(id);
			if (!(entity instanceof LivingEntity target) || !target.isAlive()) {
				ACTIVE.remove(id, level);
				removeBar(id);
				continue;
			}
			CompoundTag data = data(target);
			long now = now(target);
			boolean phaseChanged = false;
			long injuredUntil = data.getLong(INJURED_UNTIL);
			long resistUntil = data.getLong(RESIST_UNTIL);
			if (injuredUntil > now) {
				// 5 号件「终歌」：损伤状态期间每秒一笔「本次爆伤 × 比例」
				if (enabled) {
					payFinalSong(level, target, data, injuredUntil, now);
				} else {
					advanceFinalSongClock(data, injuredUntil, now);
				}
			} else if (injuredUntil > 0L) {
				// 损伤状态刚好结束的这一刻：补上最后一笔
				//（传 injuredUntil = now 使「已过时长」等于总时长，从而把第 `injured_seconds` 笔补齐）
				if (enabled) {
					payFinalSong(level, target, data, now, now);
				}
			}
			if (ACTIVE.get(id) != level) {
				continue;
			}
			if (!target.isAlive()) {
				ACTIVE.remove(id, level);
				removeBar(id);
				sync(target);
				continue;
			}
			if (injuredUntil <= now && resistUntil <= now) {
				// 两种状态都不在了：把过期的状态收尾（损伤状态刚结束 → 进入损伤抵抗）
				if (injuredUntil > 0L) {
					data.putLong(INJURED_UNTIL, 0L);
					data.putDouble(VALUE, 0.0D);
					data.putDouble(PUSH_DAMAGE, 0.0D);
					data.putBoolean(EXECUTE_USED, false);
					clearBurstSnapshot(data);
					long resistanceUntil = injuredUntil
							+ Math.max(0, ApocryphaConfig.apoptosisResistanceSeconds()) * 20L;
					data.putLong(RESIST_UNTIL, resistanceUntil > now ? resistanceUntil : 0L);
					phaseChanged = true;
				} else if (resistUntil > 0L) {
					data.putLong(RESIST_UNTIL, 0L);
					phaseChanged = true;
				} else {
					// 累积阶段：连续 N 秒没有被推过条 → 进度与已累计的推条伤害一起清零
					int idleSeconds = Math.max(0, ApocryphaConfig.apoptosisIdleClearSeconds());
					if (data.getDouble(VALUE) > 0.0D && idleSeconds > 0
							&& now - data.getLong(LAST_PUSH) >= idleSeconds * 20L) {
						data.putDouble(VALUE, 0.0D);
						data.putDouble(PUSH_DAMAGE, 0.0D);
						data.putLong(LAST_PUSH, 0L);
						clearBurstSnapshot(data);
						phaseChanged = true;
						if (ApocryphaConfig.logTrigger()) {
							// 注意：idleSeconds 是 int，这里只能用 %d（用 %.0f 会抛 IllegalFormatConversionException 并崩服）
							Apocrypha.LOGGER.info(String.format("[凋亡] 进度清空（空闲 %d 秒）：%s",
									idleSeconds, target.getName().getString()));
						}
					}
				}
			}
			if (data.getLong(INJURED_UNTIL) <= now && data.getLong(RESIST_UNTIL) <= now
					&& data.getDouble(VALUE) <= 0.0D) {
				// 彻底结束：移出登记表并让客户端把条清掉
				ACTIVE.remove(id, level);
				removeBar(id);
				sync(target);
				continue;
			}
			if (enabled) {
				updateBossBar(target);
			} else {
				removeBar(id);
			}
			if (phaseChanged || serverTick % SYNC_INTERVAL_TICKS == 0) {
				sync(target);
			}
		}
	}

	private static void markActive(ServerLevel level, LivingEntity target) {
		ACTIVE.put(target.getUUID(), level);
	}

	/**
	 * 终歌灼伤：损伤状态期间**每满 1 秒**结算一笔「本次爆伤 × `burst_percent_per_second_with_fifth`%」的元素伤害。
	 *
	 * <p>用「已过秒数 − 已付笔数」补结算：卡顿、读档、跨维度都不会漏发或多发（正常情况下每 tick 最多 1 笔）。
	 * 这笔伤害没有攻击者（引爆者不一定在线），因此算作无主的元素伤害。
	 */
	private static void payFinalSong(ServerLevel level, LivingEntity target, CompoundTag data, long injuredUntil,
			long now) {
		if (!data.getBoolean(SONG_ENABLED)) {
			return;
		}
		double perSecond = data.getDouble(BURST_DAMAGE)
				* (ApocryphaConfig.apoptosisBurstPercentPerSecondWithFifth() / 100.0D);
		if (perSecond <= 0.0D) {
			return;
		}
		int due = finalSongDue(data, injuredUntil, now);
		int paid = data.getInt(SONG_TICKS_PAID);
		if (due <= paid) {
			return;
		}
		data.putInt(SONG_TICKS_PAID, due);
		for (int index = paid; index < due && target.isAlive(); index++) {
			dealElementDamage(level, null, target, (float) perSecond, "终歌灼伤");
		}
	}

	/** 总开关关闭时只推进终歌计时，不补发关闭期间本应结算的伤害。 */
	private static void advanceFinalSongClock(CompoundTag data, long injuredUntil, long now) {
		int due = finalSongDue(data, injuredUntil, now);
		if (due > data.getInt(SONG_TICKS_PAID)) {
			data.putInt(SONG_TICKS_PAID, due);
		}
	}

	private static int finalSongDue(CompoundTag data, long injuredUntil, long now) {
		if (data.getDouble(BURST_DAMAGE) <= 0.0D) {
			return data.getInt(SONG_TICKS_PAID);
		}
		int total = injuredTotalTicks();
		int elapsed = (int) Math.max(0L, Math.min(total, total - (injuredUntil - now)));
		return elapsed / 20;
	}

	/** 本段损伤状态的快照（爆伤 / 减疗 / 受伤加成 / 灼伤笔数 / 斩杀归属）：状态结束时清掉 */
	private static void clearBurstSnapshot(CompoundTag data) {
		data.putDouble(BURST_DAMAGE, 0.0D);
		data.putDouble(HEAL_REDUCTION, 0.0D);
		data.putDouble(DAMAGE_TAKEN_BONUS, 0.0D);
		data.putInt(SONG_TICKS_PAID, 0);
		data.putBoolean(SONG_ENABLED, false);
		data.remove(EXECUTE_OWNER);
	}

	private static void sync(LivingEntity target) {
		ApocryphaNetworking.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> target), barSnapshot(target));
	}

	private static void sendSnapshot(ServerPlayer viewer, LivingEntity target) {
		ApocryphaNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), barSnapshot(target));
	}

	private static ApoptosisBarMessage barSnapshot(LivingEntity target) {
		if (!ApocryphaConfig.enable()) {
			return new ApoptosisBarMessage(target.getId(), 0.0F, 0, 0, 0, 0);
		}
		int injured = injuredTicks(target);
		int resist = resistTicks(target);
		double barMax = Math.max(1.0D, ApocryphaConfig.apoptosisBarMax());
		float accumulatedProgress = injured > 0 || resist > 0 ? 0.0F : clamp01(value(target) / barMax);
		return new ApoptosisBarMessage(target.getId(), accumulatedProgress, injured, resist,
				injuredTotalTicks(), resistanceTotalTicks());
	}

	private static int resistanceTotalTicks() {
		return Math.max(1, ApocryphaConfig.apoptosisResistanceSeconds() * 20);
	}

	// ==================== 玩家侧 Boss 条 ====================

	/** 目标是玩家时，用原版 Boss 条在其屏幕顶部显示同一份状态（零自定义渲染） */
	private static void updateBossBar(LivingEntity target) {
		if (!(target instanceof ServerPlayer victim)) {
			return;
		}
		if (!ApocryphaConfig.enable()) {
			removeBar(victim.getUUID());
			return;
		}
		int injured = injuredTicks(target);
		int resist = resistTicks(target);
		double value = value(target);
		if (injured <= 0 && resist <= 0 && value <= 0.0D) {
			removeBar(victim.getUUID());
			return;
		}
		ServerBossEvent bar = BOSS_BARS.computeIfAbsent(victim.getUUID(), id -> {
			ServerBossEvent created = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE,
					BossEvent.BossBarOverlay.NOTCHED_6);
			created.addPlayer(victim);
			return created;
		});
		double barMax = Math.max(1.0D, ApocryphaConfig.apoptosisBarMax());
		if (injured > 0) {
			bar.setColor(BossEvent.BossBarColor.RED);
			bar.setProgress(clamp01(value / barMax));
			bar.setName(Component.translatable("message.summy-reliquary-apocrypha.apoptosis.injured",
					String.format("%.1f", injured / 20.0D)));
		} else if (resist > 0) {
			int total = resistanceTotalTicks();
			bar.setColor(BossEvent.BossBarColor.WHITE);
			bar.setProgress(clamp01(resist / (double) total));
			bar.setName(Component.translatable("message.summy-reliquary-apocrypha.apoptosis.resist",
					String.format("%.1f", resist / 20.0D)));
		} else {
			bar.setColor(BossEvent.BossBarColor.PURPLE);
			bar.setProgress(clamp01(value / barMax));
			bar.setName(Component.translatable("message.summy-reliquary-apocrypha.apoptosis.stack",
					(int) Math.round(value / barMax * 100.0D)));
		}
	}

	private static float clamp01(double value) {
		return (float) Math.max(0.0D, Math.min(1.0D, value));
	}

	private static void removeBar(UUID victim) {
		ServerBossEvent bar = BOSS_BARS.remove(victim);
		if (bar != null) {
			bar.removeAllPlayers();
		}
	}

	/** 服务器停止：清空登记与所有 Boss 条 */
	public static void clear() {
		ACTIVE.clear();
		EXECUTE_HITS.clear();
		MELEE_ATTACK_TICKS.clear();
		MELEE_MAIN_TARGETS.clear();
		MELEE_HITS.clear();
		MELEE_CONTEXTS.clear();
		for (ServerBossEvent bar : BOSS_BARS.values()) {
			bar.removeAllPlayers();
		}
		BOSS_BARS.clear();
	}
}
