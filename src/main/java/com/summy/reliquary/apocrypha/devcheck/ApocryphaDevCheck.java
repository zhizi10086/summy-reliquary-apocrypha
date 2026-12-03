package com.summy.reliquary.apocrypha.devcheck;

import com.summy.reliquary.apocrypha.Apocrypha;
import com.summy.reliquary.apocrypha.client.ApocryphaClientInput;
import com.summy.reliquary.apocrypha.client.ApoptosisBarState;
import com.summy.reliquary.apocrypha.config.ApocryphaConfig;
import com.summy.reliquary.apocrypha.effect.Apoptosis;
import com.summy.reliquary.apocrypha.effect.FallenPlumeWings;
import com.summy.reliquary.apocrypha.effect.FeatherCharge;
import com.summy.reliquary.apocrypha.effect.HoverFlight;
import com.summy.reliquary.apocrypha.effect.NewTestamentEffect;
import com.summy.reliquary.apocrypha.effect.PairedWings;
import com.summy.reliquary.apocrypha.effect.SacramentArrows;
import com.summy.reliquary.apocrypha.effect.WitheredBrush;
import com.summy.reliquary.apocrypha.entity.HolyArrow;
import com.summy.reliquary.apocrypha.entity.NewTestamentArrow;
import com.summy.reliquary.apocrypha.integration.SummyEnchantmentRef;
import com.summy.reliquary.apocrypha.item.InverseFeatherHoverItem;
import com.summy.reliquary.apocrypha.loot.ApocryphaAcquisition;
import com.summy.reliquary.apocrypha.net.AirJumpSettingsMessage;
import com.summy.reliquary.apocrypha.net.ApocryphaNetworking;
import com.summy.reliquary.apocrypha.slot.ApocryphaSlots;
import com.summy.reliquary.apocrypha.text.ApocryphaText;
import com.summy.reliquary.effect.HolyLightEffect;
import com.summy.reliquary.effect.PlayerFlags;
import com.summy.reliquary.effect.SlotSizing;
import com.summy.reliquary.effect.TrueDamageLimits;
import com.summy.reliquary.util.CurioHelper;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;

/**
 * SRA 真实客户端开发自检。
 *
 * <p>只在 {@code gradlew runClient -Pdevcheck} 时启用。脚本使用当前世界/玩家，
 * 会清理玩家物品并修改栏位状态，因此必须只在专用测试世界中运行。
 */
@EventBusSubscriber(modid = Apocrypha.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ApocryphaDevCheck {
	private static final boolean ENABLED = Boolean.getBoolean("summy_apocrypha.devcheck");
	private static final int CLIENT_IDLE_STOP_TICKS = 1200;
	private static final int CLIENT_TOTAL_STOP_TICKS = 6000;
	private static final String TARGET_TAG = "sra_devcheck_target";

	private static final List<String> FAILURES = new ArrayList<>();
	private static final AtomicInteger PENDING_SCREENSHOTS = new AtomicInteger();
	private static int serverTick;
	private static int idleTicks;
	private static int totalClientTicks;
	private static int visualStep;
	private static int visualWait;
	private static int checks;
	private static boolean finished;
	private static boolean worldPrepared;
	private static volatile boolean checksComplete;
	private static boolean clientCacheChecked;
	private static boolean reduceTestElement;
	private static volatile boolean requestClientRespawn;
	private static volatile boolean inventoryVisualReady;
	private static volatile boolean barVisualReady;
	private static Zombie barTarget;
	private static Zombie finalSongWitness;
	private static boolean finalSongDeath;
	private static boolean rejectSacramentArrow;
	private static boolean rejectRestoreDrop;
	private static final String RESTORE_ALREADY_DELIVERED = "SRA DevCheck Delivered";
	private static final String RESTORE_STILL_PENDING = "SRA DevCheck Pending";
	private static final String RESTORE_NEXT_DEATH = "SRA DevCheck Next";
	private static Zombie volleyWitness;
	private static int volleyWitnessHits;
	private static Vec3 removedVolleyCenter;
	private static boolean volleyCallbackRan;
	private static Vec3 swiftVolleyCenter;
	private static final List<String> RECOVERY_TEST_NAMES = List.of("SRA DevCheck A", "SRA DevCheck B");

	private ApocryphaDevCheck() {
	}

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		if (!ENABLED) {
			return;
		}
		List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
		if (players.isEmpty()) {
			if (!worldPrepared) {
				serverTick = 0;
			}
			return;
		}
		ServerPlayer player = players.get(0);
		if (!player.isAlive()) {
			// 上一轮死亡测试可能把测试世界留在死亡界面；由客户端走原版重生命令。
			requestClientRespawn = true;
			return;
		}
		if (serverTick < 20 && !PlayerFlags.isDataReady(player)) {
			return;
		}
		serverTick++;
		try {
			switch (serverTick) {
				case 20 -> prepareWorld(player);
				case 40 -> setAngel(player);
				case 60 -> checkSlots(player, true);
				case 80 -> equipAngel(player);
				case 100 -> checkEquipped(player, true);
				case 120 -> setDemon(player);
				case 140 -> checkSlots(player, false);
				case 160 -> equipDemon(player);
				case 180 -> checkEquipped(player, false);
				case 200 -> prepareInventoryVisual(player);
				case 320 -> checkLootCommand(player);
				case 340 -> checkRealChest(player);
				case 350 -> checkHumbleingBundleBonus(player);
				case 355 -> checkChestAndBonusSingleAdvance(player);
				case 360 -> checkItemProtection(player);
				case 400 -> setupApoptosisBar(player);
				case 420 -> checkApoptosisBar();
				case 440 -> checkProjectileRulesAndAirJumps(player);
				case 450 -> prepareDemonCombatSlots(player);
				case 460 -> checkFear(player);
				case 480 -> checkElementAndExecute(player);
				case 500 -> checkStrictSwitch(player);
				case 510 -> checkSacramentRelease(player);
				case 511 -> prepareReentrantVolley(player);
				case 516 -> checkReentrantVolley();
				case 530 -> prepareMissingTargetVolley(player);
				case 536 -> checkMissingTargetVolley(player);
				case 520 -> checkBilingualTooltipTemplates();
				case 540 -> checkDependencyRules(player);
				case 550 -> checkNewTestamentSeScaling(player);
				case 551 -> triggerZeroSwiftRatio(player);
				case 558 -> checkZeroSwiftRatio(player);
				case 560 -> checkFixedDamageBlacklist(player);
				case 570 -> checkFixedDamageEntrypoints(player);
				case 578 -> prepareRestoreRetry(player);
				case 582 -> repeatDeathWhileRestorePending(player);
				case 586 -> checkPreviousRestoreAfterSecondDeath(player);
				case 600 -> prepareDeathScenario(player, false);
				case 620 -> startFinalSongDeath(player, false);
				case 660 -> respawnTestPlayer(player);
				case 700 -> checkDeathRestore(player, false);
				case 760 -> prepareDeathScenario(player, true);
				case 780 -> startFinalSongDeath(player, true);
				case 820 -> respawnTestPlayer(player);
				case 860 -> {
					checkDeathRestore(player, true);
					run(player, "gamerule keepInventory false");
					player.setInvulnerable(true);
					player.setHealth(player.getMaxHealth());
					checksComplete = true;
				}
				default -> {
				}
			}
		} catch (Throwable throwable) {
			FAILURES.add("服务端步骤 " + serverTick + " 异常：" + throwable);
			log("服务端步骤 " + serverTick + " 异常：" + throwable);
			throwable.printStackTrace();
		}
	}

	@SubscribeEvent
	public static void onClientTick(ClientTickEvent.Post event) {
		if (!ENABLED) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		totalClientTicks++;
		if (totalClientTicks > CLIENT_TOTAL_STOP_TICKS) {
			finish(client, "硬停止：客户端总 tick 超限");
			return;
		}
		if (client.player == null || client.level == null) {
			idleTicks++;
			if (idleTicks > CLIENT_IDLE_STOP_TICKS) {
				finish(client, "硬停止：等待测试世界超时");
			}
			return;
		}
		idleTicks = 0;
		if (client.player.isDeadOrDying()) {
			requestClientRespawn = true;
		}
		if (requestClientRespawn && client.player.isDeadOrDying()) {
			requestClientRespawn = false;
			client.player.respawn();
		}
		if (!clientCacheChecked) {
			var settings = ApocryphaClientInput.receivedSettingsForTest();
			check("客户端收到协议 4 的空跳配置", settings != null && "4".equals(ApocryphaNetworking.protocolVersion()),
					"settings=" + settings);
			ApocryphaClientInput.acceptSettings(new AirJumpSettingsMessage(true, 0, 0.5D));
			var zeroJumpLines = InverseFeatherHoverItem.shiftLines();
			String zeroJumpText = zeroJumpLines.get(zeroJumpLines.size() - 1).getString();
			ApocryphaClientInput.acceptSettings(new AirJumpSettingsMessage(true, 3, 0.5D));
			var threeJumpLines = InverseFeatherHoverItem.shiftLines();
			String threeJumpText = threeJumpLines.get(threeJumpLines.size() - 1).getString();
			ApocryphaClientInput.acceptSettings(settings);
			check("逆羽提示随服务端空跳次数变化",
					zeroJumpText.matches(".*\\b0\\b.*") && threeJumpText.matches(".*\\b3\\b.*"),
					"zero=" + zeroJumpText + ", three=" + threeJumpText);
			int fakeId = Integer.MAX_VALUE - 7;
			ApoptosisBarState.accept(fakeId, 0.0F, 0, 60, 240, 120);
			check("凋亡条按专服给的时长显示抵抗进度",
					ApoptosisBarState.get(fakeId).progress() == 0.5F, "60/120");
			ApoptosisBarState.accept(fakeId, 0.0F, 180, 0, 240, 120);
			check("凋亡条按专服给的时长显示损伤进度",
					ApoptosisBarState.get(fakeId).progress() == 0.75F, "180/240");
			ApoptosisBarState.tick(client.level);
			check("凋亡条会清理不存在实体的缓存",
					ApoptosisBarState.get(Integer.MAX_VALUE - 7) == null, "fake entity id");
			clientCacheChecked = true;
		}
		runVisualChecks(client);
	}

	/** 自检用：模拟其它模组在 NORMAL 阶段削减元素伤害，验证 LOWEST 仍钉回固定值。 */
	@SubscribeEvent
	public static void onTestElementReduction(LivingIncomingDamageEvent event) {
		if (ENABLED && reduceTestElement
				&& "summy-reliquary-apocrypha.apoptosis_element".equals(event.getSource().getMsgId())) {
			event.setAmount(event.getAmount() * 0.5F);
		}
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		if (!ENABLED) {
			return;
		}
		if (barTarget != null) {
			Apoptosis.clearForTest(barTarget);
			barTarget.discard();
			barTarget = null;
		}
	}

	private static void prepareWorld(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		// 自检必须在内存中启用玩法：正式测试实例可能保留 enable=false，
		// 但严格总开关本身由后续专用用例验证，不能让它压掉其余检查。
		ApocryphaConfig.setEnableForTest(true);
		run(player, "gamerule doMobSpawning false");
		run(player, "gamerule keepInventory false");
		run(player, "gamerule doDaylightCycle false");
		run(player, "difficulty easy");
		run(player, "time set night");
		player.setInvulnerable(true);
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getInventory().clearContent();
		level.getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(32.0D),
				zombie -> zombie.getTags().contains(TARGET_TAG)).forEach(zombie -> {
					Apoptosis.clearForTest(zombie);
					zombie.discard();
				});
		CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
			for (var entry : handler.getCurios().entrySet()) {
				for (int slot = 0; slot < entry.getValue().getSlots(); slot++) {
					handler.setEquippedCurio(entry.getKey(), slot, ItemStack.EMPTY);
				}
			}
		});
		PlayerFlags.setAngel(player, false);
		PlayerFlags.setDemon(player, false);
		forceSlots(player, false);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		worldPrepared = true;
		check("测试世界已准备", level != null && player.isAlive(), "player=" + player.getName().getString());
	}

	/** 准备一轮真实死亡测试：背包 1 件、Curio 1 件。 */
	private static void prepareDeathScenario(ServerPlayer player, boolean keepInventory) {
		clearInventory(player);
		CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
			for (var entry : handler.getCurios().entrySet()) {
				for (int slot = 0; slot < entry.getValue().getSlots(); slot++) {
					handler.setEquippedCurio(entry.getKey(), slot, ItemStack.EMPTY);
				}
			}
		});
		PlayerFlags.setAngel(player, false);
		PlayerFlags.setDemon(player, true);
		forceSlots(player, false);
		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		for (String name : RECOVERY_TEST_NAMES) {
			ItemStack stack = new ItemStack(Apocrypha.NEW_TESTAMENT.get());
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
			player.getInventory().add(stack);
		}
		run(player, "gamerule keepInventory " + keepInventory);
		player.setInvulnerable(false);
		player.setHealth(player.getMaxHealth());
		Apoptosis.setStateForTest(player, 100, 0);
		int bag = countItem(player, Apocrypha.NEW_TESTAMENT.get());
		int worn = countItem(player, Apocrypha.FALLEN_HEAVEN.get());
		check("死亡测试已准备（keepInventory=" + keepInventory + "）", bag == 2 && worn == 1,
				"new_testament=" + bag + ", fallen_heaven=" + worn);
	}

	private static void startFinalSongDeath(ServerPlayer player, boolean lastPulse) {
		finalSongDeath = false;
		player.setHealth(1.0F);
		if (!lastPulse) {
			finalSongWitness = spawnCheckZombie(player, 100.0D);
			if (finalSongWitness != null) {
				Apoptosis.armFinalSongForTest(finalSongWitness, false, 4.0D);
			}
		}
		Apoptosis.armFinalSongForTest(player, lastPulse, 100.0D);
	}

	@SubscribeEvent
	public static void onFinalSongTestDeath(LivingDeathEvent event) {
		if (ENABLED && event.getEntity() instanceof ServerPlayer
				&& "summy-reliquary-apocrypha.apoptosis_element".equals(event.getSource().getMsgId())) {
			finalSongDeath = true;
		}
	}

	private static void respawnTestPlayer(ServerPlayer player) {
		check("测试玩家已由客户端请求重生", player.isAlive(),
				"alive=" + player.isAlive() + ", health=" + player.getHealth());
	}

	private static void checkDeathRestore(ServerPlayer player, boolean keepInventory) {
		int bag = countItem(player, Apocrypha.NEW_TESTAMENT.get());
		int worn = countItem(player, Apocrypha.FALLEN_HEAVEN.get());
		boolean apoptosisCleared = !Apoptosis.isInjured(player) && Apoptosis.resistTicks(player) == 0;
		List<String> names = new ArrayList<>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(Apocrypha.NEW_TESTAMENT.get())) {
				names.add(stack.getHoverName().getString());
			}
		}
		check("死亡恢复保留两件不同数据的饰品（keepInventory=" + keepInventory + "）",
				bag == 2 && worn == 1 && names.containsAll(RECOVERY_TEST_NAMES) && apoptosisCleared,
				"names=" + names + ", fallen_heaven=" + worn + ", apoptosisCleared=" + apoptosisCleared);
		check(keepInventory ? "终歌末笔致死后可正常重生" : "终歌中途致死后可正常重生",
				finalSongDeath && player.isAlive() && apoptosisCleared, "finalSongDeath=" + finalSongDeath);
		if (!keepInventory) {
			check("终歌杀死玩家后仍继续结算另一目标", finalSongWitness != null && finalSongWitness.isAlive()
					&& finalSongWitness.getHealth() < finalSongWitness.getMaxHealth(),
					"health=" + (finalSongWitness == null ? "missing" : finalSongWitness.getHealth()));
			if (finalSongWitness != null) {
				Apoptosis.clearForTest(finalSongWitness);
				finalSongWitness.discard();
				finalSongWitness = null;
			}
		}
	}

	private static void setAngel(ServerPlayer player) {
		PlayerFlags.setDemon(player, false);
		PlayerFlags.setAngel(player, true);
		forceSlots(player, true);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		check("天使标记已设置", PlayerFlags.hasAngel(player), "angel=" + PlayerFlags.hasAngel(player));
	}

	private static void setDemon(ServerPlayer player) {
		PlayerFlags.setAngel(player, false);
		PlayerFlags.setDemon(player, true);
		forceSlots(player, false);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		check("恶魔标记已设置", PlayerFlags.isDemon(player), "demon=" + PlayerFlags.isDemon(player));
	}

	private static void checkSlots(ServerPlayer player, boolean angel) {
		List<String> slots = angel ? ApocryphaSlots.ANGEL_SERIES_SLOTS : ApocryphaSlots.DEMON_SERIES_SLOTS;
		boolean ok = true;
		for (String slot : slots) {
			int count = SlotSizing.slotsOf(player, slot);
			ok &= count == 1;
			log("栏位 " + slot + " = " + count + "（期望 1）");
		}
		check(angel ? "新约五个栏位各 1 格" : "凋亡五个栏位各 1 格", ok, "slots=" + slots);
	}

	private static void equipAngel(ServerPlayer player) {
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_TALENT, Apocrypha.SWIFT_FEATHER_COVENANT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_GRACE, Apocrypha.WING_FEATHER_SACRAMENT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_BLESSING, Apocrypha.INVERSE_FEATHER_HOVER.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_REVELATION, Apocrypha.PAIRED_WINGS.get());
	}

	private static void equipDemon(ServerPlayer player) {
		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		equip(player, ApocryphaSlots.PERDITION_EXEGESIS, Apocrypha.FALLEN_PLUME.get());
		equip(player, ApocryphaSlots.PERDITION_MASS, Apocrypha.SCOURGED_HEART.get());
		equip(player, ApocryphaSlots.PERDITION_MERCY, Apocrypha.WITHERED_BRUSH.get());
		equip(player, ApocryphaSlots.PERDITION_REQUIEM, Apocrypha.FINAL_SONG.get());
	}

	private static void checkEquipped(ServerPlayer player, boolean angel) {
		List<Item> items = angel
				? List.of(Apocrypha.NEW_TESTAMENT.get(), Apocrypha.SWIFT_FEATHER_COVENANT.get(),
						Apocrypha.WING_FEATHER_SACRAMENT.get(), Apocrypha.INVERSE_FEATHER_HOVER.get(),
						Apocrypha.PAIRED_WINGS.get())
				: List.of(Apocrypha.FALLEN_HEAVEN.get(), Apocrypha.FALLEN_PLUME.get(),
						Apocrypha.SCOURGED_HEART.get(), Apocrypha.WITHERED_BRUSH.get(),
						Apocrypha.FINAL_SONG.get());
		boolean ok = true;
		for (Item item : items) {
			boolean worn = CurioHelper.wears(player, item);
			ok &= worn;
			log("佩戴 " + item.getDescriptionId() + " = " + worn);
		}
		check(angel ? "新约五件均可佩戴" : "凋亡五件均可佩戴", ok, "items=" + items.size());
	}

	/** 准备物品图标与恶魔羽翼视检；客户端会等待本阶段完成后才开始截图。 */
	private static void prepareInventoryVisual(ServerPlayer player) {
		clearInventory(player);
		List<Item> items = List.of(
				Apocrypha.NEW_TESTAMENT.get(),
				Apocrypha.SWIFT_FEATHER_COVENANT.get(),
				Apocrypha.WING_FEATHER_SACRAMENT.get(),
				Apocrypha.INVERSE_FEATHER_HOVER.get(),
				Apocrypha.PAIRED_WINGS.get(),
				Apocrypha.FALLEN_HEAVEN.get(),
				Apocrypha.FALLEN_PLUME.get(),
				Apocrypha.SCOURGED_HEART.get(),
				Apocrypha.WITHERED_BRUSH.get(),
				Apocrypha.FINAL_SONG.get());
		for (Item item : items) {
			player.getInventory().add(new ItemStack(item));
		}
		FallenPlumeWings.flash(player);
		boolean allVisible = items.stream().allMatch(item ->
				player.getInventory().contains(new ItemStack(item)));
		check("10 件饰品已放入视检背包", allVisible, "items=" + items.size());
		inventoryVisualReady = true;
	}

	private static void checkLootCommand(ServerPlayer player) {
		clearInventory(player);
		PlayerFlags.setDemon(player, false);
		PlayerFlags.setAngel(player, true);
		forceSlots(player, true);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		int ownedBefore = ApocryphaAcquisition.ownedMaskForTest(player, true);
		run(player, "loot give @s loot minecraft:chests/simple_dungeon");
		int ownedAfter = ApocryphaAcquisition.ownedMaskForTest(player, true);
		int pityAfter = ApocryphaAcquisition.pityForTest(player, true);
		check("`/loot` 不触发 SRA 获取", ownedBefore == ownedAfter && ownedAfter == 0 && pityAfter == 0,
				"owned=" + ownedAfter + ", pity=" + pityAfter);
		clearInventory(player);
	}

	private static void checkRealChest(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		clearInventory(player);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		PlayerFlags.setDemon(player, false);
		PlayerFlags.setAngel(player, true);
		forceSlots(player, true);
		BlockPos pos = player.blockPosition().offset(2, 0, 0);
		level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
			check("真实箱子测试", false, "未找到 ChestBlockEntity");
			return;
		}
		chest.setLootTable(lootTableKey(
				ResourceLocation.fromNamespaceAndPath("minecraft", "chests/simple_dungeon")), 0L);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
				player, InteractionHand.MAIN_HAND, pos, hit));
		chest.unpackLootTable(player);
		int owned = ApocryphaAcquisition.ownedMaskForTest(player, true);
		check("真实箱子发放新约基础件", (owned & 1) != 0, "owned=" + owned);
		level.removeBlock(pos, false);
		clearInventory(player);

		checkDoubleChestConnectedHalf(player);
		checkDoubleChestSingleConsume(player);
	}

	/** 慈善捆绑包 BONUS 事件应直接推进当前路线一次，不依赖第二次真实右键。 */
	private static void checkHumbleingBundleBonus(ServerPlayer player) {
		clearInventory(player);
		PlayerFlags.setDemon(player, false);
		PlayerFlags.setAngel(player, true);
		forceSlots(player, true);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		ApocryphaAcquisition.setStateForTest(player, true, 1,
				ApocryphaConfig.acquisitionPityChests());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());

		ServerLevel level = player.serverLevel();
		ResourceLocation table = ResourceLocation.fromNamespaceAndPath(
				"minecraft", "chests/simple_dungeon");
		var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
				.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
						Vec3.atCenterOf(player.blockPosition()))
				.withOptionalParameter(
						net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY,
						player)
				.withLuck(player.getLuck())
				.create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
		var context = new net.minecraft.world.level.storage.loot.LootContext.Builder(params)
				.withQueriedLootTableId(table)
				.create(java.util.Optional.empty());
		NeoForge.EVENT_BUS.post(new com.summy.reliquary.loot.HumbleingBundleBonusChestEvent(
				player, level, context));

		int ownedAfter = ApocryphaAcquisition.ownedMaskForTest(player, true);
		int pityAfter = ApocryphaAcquisition.pityForTest(player, true);
		check("慈善捆绑包 BONUS 推进 SRA 一次",
				(ownedAfter & 1) != 0 && Integer.bitCount(ownedAfter) == 2 && pityAfter == 0,
				"owned=" + ownedAfter + ", pity=" + pityAfter);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		clearInventory(player);
	}

	/** 点击半边没有 LootTable、连接半边有时，仍必须按一次真实开箱结算。 */
	/** 同一物理箱子的普通 pass 与慈善 BONUS 合计只能推进一次。 */
	private static void checkChestAndBonusSingleAdvance(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		clearInventory(player);
		PlayerFlags.setDemon(player, false);
		PlayerFlags.setAngel(player, true);
		forceSlots(player, true);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		ApocryphaAcquisition.setStateForTest(player, true, 1,
				ApocryphaConfig.acquisitionPityChests());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());

		BlockPos pos = player.blockPosition().offset(8, 0, 0);
		level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		ResourceLocation table = ResourceLocation.fromNamespaceAndPath(
				"minecraft", "chests/simple_dungeon");
		if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
			check("同一物理开箱只推进一次", false, "未找到 ChestBlockEntity");
			return;
		}
		chest.setLootTable(lootTableKey(table), 0L);
		postBlockInteraction(player, pos);
		chest.unpackLootTable(player);

		var context = chestContext(player, table, Vec3.atCenterOf(pos));
		NeoForge.EVENT_BUS.post(new com.summy.reliquary.loot.HumbleingBundleBonusChestEvent(
				player, level, context));
		int owned = ApocryphaAcquisition.ownedMaskForTest(player, true);
		int pity = ApocryphaAcquisition.pityForTest(player, true);
		int count = countManagedItems(player);
		check("同一物理开箱只推进一次",
				Integer.bitCount(owned) == 2 && pity == 0 && count == 2,
				"owned=" + owned + ", pity=" + pity + ", count=" + count);
		level.removeBlock(pos, false);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		clearInventory(player);
	}

	private static net.minecraft.world.level.storage.loot.LootContext chestContext(ServerPlayer player,
			ResourceLocation table, Vec3 origin) {
		var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(player.serverLevel())
				.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, origin)
				.withOptionalParameter(
						net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY,
						player)
				.withLuck(player.getLuck())
				.create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
		return new net.minecraft.world.level.storage.loot.LootContext.Builder(params)
				.withQueriedLootTableId(table)
				.create(java.util.Optional.empty());
	}

	private static void checkDoubleChestConnectedHalf(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		clearInventory(player);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		BlockPos clicked = player.blockPosition().offset(4, 0, 0);
		BlockState left = Blocks.CHEST.defaultBlockState()
				.setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH)
				.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, ChestType.LEFT);
		Direction connectedDirection = net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left);
		BlockPos other = clicked.relative(connectedDirection);
		BlockState right = Blocks.CHEST.defaultBlockState()
				.setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH)
				.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, ChestType.RIGHT);
		level.setBlockAndUpdate(clicked, left);
		level.setBlockAndUpdate(other, right);
		if (!(level.getBlockEntity(other) instanceof ChestBlockEntity otherChest)) {
			check("双箱另一半来源匹配", false, "连接半边不是 ChestBlockEntity");
			level.removeBlock(clicked, false);
			level.removeBlock(other, false);
			return;
		}
		otherChest.setLootTable(lootTableKey(
				ResourceLocation.fromNamespaceAndPath("minecraft", "chests/simple_dungeon")), 0L);
		postBlockInteraction(player, clicked);
		otherChest.unpackLootTable(player);
		int owned = ApocryphaAcquisition.ownedMaskForTest(player, true);
		check("双箱另一半来源匹配", (owned & 1) != 0, "owned=" + owned);
		level.removeBlock(clicked, false);
		level.removeBlock(other, false);
		clearInventory(player);
	}

	/** 双箱两半都带表时，同一次交互只能消费一次来源窗口。 */
	private static void checkDoubleChestSingleConsume(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		clearInventory(player);
		ApocryphaAcquisition.clearAcquisitionForTest(player);
		BlockPos first = player.blockPosition().offset(6, 0, 0);
		BlockState left = Blocks.CHEST.defaultBlockState()
				.setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH)
				.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, ChestType.LEFT);
		Direction connectedDirection = net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left);
		BlockPos second = first.relative(connectedDirection);
		BlockState right = Blocks.CHEST.defaultBlockState()
				.setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH)
				.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, ChestType.RIGHT);
		level.setBlockAndUpdate(first, left);
		level.setBlockAndUpdate(second, right);
		if (!(level.getBlockEntity(first) instanceof ChestBlockEntity firstChest)
				|| !(level.getBlockEntity(second) instanceof ChestBlockEntity secondChest)) {
			check("双箱只消费一次来源", false, "双箱方块实体不完整");
			level.removeBlock(first, false);
			level.removeBlock(second, false);
			return;
		}
		ResourceLocation table = ResourceLocation.fromNamespaceAndPath("minecraft", "chests/simple_dungeon");
		firstChest.setLootTable(lootTableKey(table), 0L);
		secondChest.setLootTable(lootTableKey(table), 1L);
		postBlockInteraction(player, first);
		firstChest.unpackLootTable(player);
		secondChest.unpackLootTable(player);
		int count = countItem(player, Apocrypha.NEW_TESTAMENT.get());
		check("双箱只消费一次来源", count == 1, "new_testament=" + count);
		level.removeBlock(first, false);
		level.removeBlock(second, false);
		clearInventory(player);
	}

	private static void postBlockInteraction(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
				player, InteractionHand.MAIN_HAND, pos, hit));
	}

	private static ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTableKey(
			ResourceLocation table) {
		return ResourceKey.create(Registries.LOOT_TABLE, table);
	}

	private static void checkItemProtection(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 1.0D, player.getZ(),
				new ItemStack(Apocrypha.FALLEN_HEAVEN.get()));
		level.addFreshEntity(item);
		check("SRA 掉落实体不可摧毁", item.isInvulnerable(), "invulnerable=" + item.isInvulnerable());
		check("SRA 掉落实体无限寿命", item.getAge() == -32768, "age=" + item.getAge());
		item.discard();
	}

	private static void setupApoptosisBar(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		BlockPos feet = player.blockPosition();
		// 在测试世界的当前位置搭一个短平台，保证镜头、目标与头顶条不会被地形遮挡。
		for (int x = -3; x <= 3; x++) {
			for (int z = -2; z <= 8; z++) {
				BlockPos floor = feet.offset(x, -1, z);
				level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
				for (int y = 0; y <= 3; y++) {
					BlockPos air = feet.offset(x, y, z);
					if (!air.equals(feet)) {
						level.setBlockAndUpdate(air, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		Zombie zombie = EntityType.ZOMBIE.create(level);
		if (zombie == null) {
			check("凋亡条测试目标", false, "Zombie 创建失败");
			return;
		}
		double centerX = feet.getX() + 0.5D;
		double centerY = feet.getY();
		double centerZ = feet.getZ() + 0.5D;
		zombie.moveTo(centerX, centerY, centerZ + 5.0D, 180.0F, 0.0F);
		zombie.setNoAi(true);
		zombie.setInvulnerable(true);
		zombie.setPersistenceRequired();
		zombie.addTag(TARGET_TAG);
		level.addFreshEntity(zombie);
		Apoptosis.setStateForTest(zombie, 240, 0);
		barTarget = zombie;
		// yaw=0 面向 +Z；轻微抬头让目标与头顶条落在画面中央。
		player.teleportTo(level, centerX, centerY, centerZ, 0.0F, -8.0F);
		check("凋亡测试目标已生成", Apoptosis.isInjured(zombie), "target=" + zombie.getUUID());
		barVisualReady = true;
	}

	private static void checkApoptosisBar() {
		check("凋亡状态已同步", barTarget != null && Apoptosis.isInjured(barTarget), "barTarget=" + barTarget);
	}

	private static void checkProjectileRulesAndAirJumps(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), null);
		SpectralArrow spectral = new SpectralArrow(level, player, new ItemStack(Items.SPECTRAL_ARROW), null);
		ThrownTrident trident = new ThrownTrident(level, player, new ItemStack(Items.TRIDENT));
		check("普通箭被识别为弓箭", NewTestamentEffect.isPlayerBowArrowForTest(arrow), arrow.getType().toString());
		check("光灵箭被识别为弓箭", NewTestamentEffect.isPlayerBowArrowForTest(spectral),
				spectral.getType().toString());
		check("三叉戟不会误触发旧箭矢机制", !NewTestamentEffect.isPlayerBowArrowForTest(trident),
				trident.getType().toString());

		ApocryphaClientInput.resetAirJumpForTest();
		var zeroJumps = new AirJumpSettingsMessage(true, 0, 0.5D);
		var oneJump = new AirJumpSettingsMessage(true, 1, 0.5D);
		var twoJumps = new AirJumpSettingsMessage(true, 2, 0.5D);
		check("air_jumps=0 时无空中跳跃", !ApocryphaClientInput.consumeAirJumpForTest(zeroJumps), "max=0");
		ApocryphaClientInput.resetAirJumpForTest();
		boolean firstOne = ApocryphaClientInput.consumeAirJumpForTest(oneJump);
		boolean secondOne = ApocryphaClientInput.consumeAirJumpForTest(oneJump);
		check("air_jumps=1 时只允许一次", firstOne && !secondOne, "first=" + firstOne + ", second=" + secondOne);
		ApocryphaClientInput.resetAirJumpForTest();
		boolean firstTwo = ApocryphaClientInput.consumeAirJumpForTest(twoJumps);
		boolean secondTwo = ApocryphaClientInput.consumeAirJumpForTest(twoJumps);
		boolean thirdTwo = ApocryphaClientInput.consumeAirJumpForTest(twoJumps);
		check("air_jumps=2 时允许两次", firstTwo && secondTwo && !thirdTwo,
				"results=" + firstTwo + "/" + secondTwo + "/" + thirdTwo);
	}

	private static void checkFear(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		Zombie mob = EntityType.ZOMBIE.create(level);
		if (mob == null) {
			check("恐惧生物测试目标", false, "Zombie 创建失败");
			return;
		}
		mob.moveTo(player.position().add(2.0D, 0.0D, 0.0D));
		mob.setNoAi(false);
		level.addFreshEntity(mob);
		WitheredBrush.applyFear(level, player, mob);
		check("恐惧生物进入硬停状态", WitheredBrush.isFearedForTest(mob) && mob.isNoAi(),
				"feared=" + WitheredBrush.isFearedForTest(mob) + ", noAi=" + mob.isNoAi());
		WitheredBrush.clear(mob);
		check("恐惧结束后恢复生物 AI", !WitheredBrush.isFearedForTest(mob) && !mob.isNoAi(),
				"feared=" + WitheredBrush.isFearedForTest(mob) + ", noAi=" + mob.isNoAi());
		mob.discard();

		ApocryphaConfig.setFearAffectsPlayersForTest(true);
		Minecart minecart = EntityType.MINECART.create(level);
		if (minecart != null) {
			minecart.moveTo(player.position());
			level.addFreshEntity(minecart);
			boolean mounted = player.startRiding(minecart, true);
			WitheredBrush.applyFear(level, player, player);
			double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
			check("玩家恐惧会强制下马并停止移动", mounted && !player.isPassenger()
							&& WitheredBrush.isFearedForTest(player) && speed <= 1.0E-9D,
					"mounted=" + mounted + ", passenger=" + player.isPassenger() + ", speed=" + speed);
			WitheredBrush.clear(player);
			check("玩家恐惧清理后恢复移动", !WitheredBrush.isFearedForTest(player)
							&& player.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.0D,
					"speed=" + player.getAttributeValue(Attributes.MOVEMENT_SPEED));
			minecart.discard();
		} else {
			check("玩家恐惧下马测试", false, "Minecart 创建失败");
		}
		ApocryphaConfig.setFearAffectsPlayersForTest(false);
	}

	/** 先切换栏位并等待客户端同步，下一阶段再穿戴，避免旧栏位中的物品栈写入已缩为零格的新栏位。 */
	private static void prepareDemonCombatSlots(ServerPlayer player) {
		clearCurios(player);
		PlayerFlags.setAngel(player, false);
		PlayerFlags.setDemon(player, true);
		forceSlots(player, false);
	}

	private static void checkElementAndExecute(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		Zombie fixedTarget = EntityType.ZOMBIE.create(level);
		if (fixedTarget == null) {
			check("固定元素伤害测试", false, "Zombie 创建失败");
			return;
		}
		fixedTarget.moveTo(player.position().add(3.0D, 0.0D, 0.0D));
		fixedTarget.setNoAi(true);
		fixedTarget.setHealth(fixedTarget.getMaxHealth());
		level.addFreshEntity(fixedTarget);
		reduceTestElement = true;
		boolean landed = Apoptosis.dealElementDamageForTest(player, fixedTarget, 10.0F);
		reduceTestElement = false;
		float lost = fixedTarget.getMaxHealth() - fixedTarget.getHealth();
		check("元素伤害固定值覆盖减伤", landed && Math.abs(lost - 10.0F) < 0.05F,
				"lost=" + lost + "（期望 10）");
		Apoptosis.clearForTest(fixedTarget);
		fixedTarget.discard();

		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		equip(player, ApocryphaSlots.PERDITION_MASS, Apocrypha.SCOURGED_HEART.get());
		boolean wearsHeart = CurioHelper.wears(player, Apocrypha.SCOURGED_HEART.get());
		boolean wearsHeaven = CurioHelper.wears(player, Apocrypha.FALLEN_HEAVEN.get());
		check("堕天与笞心已佩戴（固定伤害斩杀测试）", wearsHeart && wearsHeaven,
				"wearsHeart=" + wearsHeart + ", wearsHeaven=" + wearsHeaven);
		Zombie executeTarget = EntityType.ZOMBIE.create(level);
		if (executeTarget == null) {
			check("固定伤害激活斩杀", false, "Zombie 创建失败");
			return;
		}
		executeTarget.moveTo(player.position().add(3.0D, 0.0D, 0.0D));
		executeTarget.setNoAi(true);
		executeTarget.setHealth(1.5F);
		level.addFreshEntity(executeTarget);
		Apoptosis.setStateForTest(executeTarget, 100, 0, player.getUUID());
		ResourceKey<DamageType> holyLightKey = ResourceKey.create(Registries.DAMAGE_TYPE,
				ResourceLocation.fromNamespaceAndPath("summy-reliquary", "holy_light"));
		var holder = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(holyLightKey).orElse(null);
		if (holder == null) {
			check("固定伤害激活斩杀", false, "缺少 summy-reliquary:holy_light");
		} else {
			DamageSource fixedSource = new DamageSource(holder, null, player);
			executeTarget.invulnerableTime = 0;
			executeTarget.hurt(fixedSource, 0.5F);
			check("玩家归属固定伤害可激活笞心斩杀", !executeTarget.isAlive(),
					"health=" + executeTarget.getHealth() + ", wearsHeart=" + wearsHeart
							+ ", executeUsed=" + Apoptosis.executeUsedForTest(executeTarget));
		}
		Apoptosis.clearForTest(executeTarget);
		executeTarget.discard();
		checkMitigatedExecute(player);
	}

	private static void checkMitigatedExecute(ServerPlayer player) {
		Zombie victim = spawnCheckZombie(player, 20.0D, 4.5F);
		if (victim == null) {
			check("斩杀按实际扣血判断", false, "Zombie 创建失败");
			return;
		}
		Apoptosis.setStateForTest(victim, 100, 0, player.getUUID());
		victim.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 3));
		victim.hurt(player.damageSources().playerAttack(player), 2.0F);
		check("有抗性时笞心不会按减伤前金额提前斩杀", victim.isAlive() && victim.getHealth() > 3.0F
				&& !Apoptosis.executeUsedForTest(victim), "health=" + victim.getHealth());

		victim.removeEffect(MobEffects.DAMAGE_RESISTANCE);
		victim.setHealth(3.2F);
		victim.invulnerableTime = 0;
		victim.hurt(player.damageSources().playerAttack(player), 0.5F);
		check("第二击实际压入阈值时笞心仍可斩杀", !victim.isAlive()
				&& Apoptosis.executeUsedForTest(victim), "health=" + victim.getHealth());
		Apoptosis.clearForTest(victim);
		victim.discard();
	}

	private static void checkDependencyRules(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		check("凋亡定值配置使用两位小数", Math.abs(ApocryphaConfig.apoptosisPushPerHitBase() - 16.67D) < 1.0E-9D
						&& Math.abs(ApocryphaConfig.apoptosisPushPerHitWithSecond() - 25.00D) < 1.0E-9D,
				"base=" + ApocryphaConfig.apoptosisPushPerHitBase()
						+ ", plume=" + ApocryphaConfig.apoptosisPushPerHitWithSecond());
		check("定值推条提示固定两位小数",
				"16.67".equals(ApocryphaText.number2(ApocryphaConfig.apoptosisPushPerHitBase()))
						&& "25.00".equals(ApocryphaText.number2(ApocryphaConfig.apoptosisPushPerHitWithSecond())),
				"base=" + ApocryphaText.number2(ApocryphaConfig.apoptosisPushPerHitBase())
						+ ", plume=" + ApocryphaText.number2(ApocryphaConfig.apoptosisPushPerHitWithSecond()));

		clearCurios(player);
		PlayerFlags.setDemon(player, false);
		PlayerFlags.setAngel(player, true);
		forceSlots(player, true);
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_GRACE, Apocrypha.WING_FEATHER_SACRAMENT.get());
		FeatherCharge.setStateForTest(player, 8, 1);
		FeatherCharge.consumePair(player);
		NewTestamentEffect.applyHealingTriggerForTest(player, true);
		check("圣餐之矢命中不回补光羽", FeatherCharge.charge(player) == 6,
				"charge=" + FeatherCharge.charge(player) + "（期望 6）");
		NewTestamentEffect.applyHealingTriggerForTest(player, false);
		check("普通箭命中回补光羽", FeatherCharge.charge(player) == 8,
				"charge=" + FeatherCharge.charge(player) + "（期望 8）");
		FeatherCharge.setStateForTest(player, 8, 1);
		unequip(player, ApocryphaSlots.NEW_TESTAMENT_HALO);
		boolean noConsumeWithoutNewTestament = !FeatherCharge.canConsume(player);
		FeatherCharge.tickDecayForTest(player);
		check("卸下新约后光羽冻结并禁止消耗",
				noConsumeWithoutNewTestament && FeatherCharge.charge(player) == 8
						&& FeatherCharge.decayTimerForTest(player) == 1,
				"canConsume=" + !noConsumeWithoutNewTestament + ", charge=" + FeatherCharge.charge(player)
						+ ", timer=" + FeatherCharge.decayTimerForTest(player));
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());
		FeatherCharge.tickDecayForTest(player);
		check("重新佩戴新约后光羽继续衰减", FeatherCharge.charge(player) == 6,
				"charge=" + FeatherCharge.charge(player) + "（期望 6）");
		clearCurios(player);
		equip(player, ApocryphaSlots.NEW_TESTAMENT_BLESSING, Apocrypha.INVERSE_FEATHER_HOVER.get());
		check("逆羽被动可脱离新约独立佩戴", HoverFlight.wears(player)
						&& !CurioHelper.wears(player, Apocrypha.NEW_TESTAMENT.get()),
				"wearsInverse=" + HoverFlight.wears(player));
		clearCurios(player);
		equip(player, ApocryphaSlots.NEW_TESTAMENT_REVELATION, Apocrypha.PAIRED_WINGS.get());
		check("比翼主效果可脱离新约独立佩戴", PairedWings.wears(player)
						&& !CurioHelper.wears(player, Apocrypha.NEW_TESTAMENT.get()),
				"wearsPaired=" + PairedWings.wears(player));

		clearCurios(player);
		PlayerFlags.setAngel(player, false);
		PlayerFlags.setDemon(player, true);
		forceSlots(player, false);
		equip(player, ApocryphaSlots.PERDITION_EXEGESIS, Apocrypha.FALLEN_PLUME.get());
		Zombie plumeOnly = spawnCheckZombie(player, 100.0D);
		boolean plumeOnlyPushed = plumeOnly != null && Apoptosis.pushForTest(player, plumeOnly, 10.0F);
		check("仅佩戴坠羽不能推凋亡条", plumeOnly != null && !plumeOnlyPushed,
				"pushed=" + plumeOnlyPushed + ", value=" + (plumeOnly == null ? -1 : Apoptosis.value(plumeOnly)));
		if (plumeOnly != null) {
			Apoptosis.clearForTest(plumeOnly);
			plumeOnly.discard();
		}

		unequip(player, ApocryphaSlots.PERDITION_EXEGESIS);
		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		Zombie baseTarget = spawnCheckZombie(player, 100.0D);
		if (baseTarget == null) {
			check("定值推条测试目标", false, "Zombie 创建失败");
		} else {
			for (int hit = 0; hit < 5; hit++) {
				Apoptosis.pushForTest(player, baseTarget, 10.0F);
			}
			double fiveHitValue = Apoptosis.value(baseTarget);
			boolean notBurstYet = !Apoptosis.isInjured(baseTarget)
					&& Math.abs(fiveHitValue - 83.35D) < 0.02D;
			Apoptosis.pushForTest(player, baseTarget, 10.0F);
			check("基础档第 6 刀按定值爆条", notBurstYet && Apoptosis.isInjured(baseTarget),
					"fiveHit=" + fiveHitValue + ", injured=" + Apoptosis.isInjured(baseTarget));
			check("未佩戴终歌时不开启灼伤", !Apoptosis.songEnabledForTest(baseTarget),
					"songEnabled=" + Apoptosis.songEnabledForTest(baseTarget)
							+ ", burstDamage=" + Apoptosis.burstDamageForTest(baseTarget));
			Apoptosis.clearForTest(baseTarget);
			baseTarget.discard();
		}

		equip(player, ApocryphaSlots.PERDITION_EXEGESIS, Apocrypha.FALLEN_PLUME.get());
		Zombie plumeTarget = spawnCheckZombie(player, 100.0D);
		if (plumeTarget == null) {
			check("坠羽定值推条测试目标", false, "Zombie 创建失败");
		} else {
			for (int hit = 0; hit < 3; hit++) {
				Apoptosis.pushForTest(player, plumeTarget, 10.0F);
			}
			double threeHitValue = Apoptosis.value(plumeTarget);
			Apoptosis.pushForTest(player, plumeTarget, 10.0F);
			check("堕天加坠羽第 4 刀按定值爆条",
					Math.abs(threeHitValue - 75.0D) < 0.01D && Apoptosis.isInjured(plumeTarget)
							&& Math.abs(Apoptosis.burstDamageForTest(plumeTarget) - 24.0D) < 0.01D
							&& Math.abs(Apoptosis.extraPercentForTest(plumeTarget) - 20.0D) < 0.01D,
					"threeHit=" + threeHitValue + ", burst=" + Apoptosis.burstDamageForTest(plumeTarget)
							+ ", extra=" + Apoptosis.extraPercentForTest(plumeTarget));
			Apoptosis.clearForTest(plumeTarget);
			plumeTarget.discard();
		}

		Zombie realMeleeTarget = spawnCheckZombie(player, 100.0D, 80.0F);
		if (realMeleeTarget == null) {
			check("真实玩家近战可推进凋亡条", false, "Zombie 创建失败");
		} else {
			realMeleeTarget.invulnerableTime = 0;
			player.attack(realMeleeTarget);
			double gained = Apoptosis.value(realMeleeTarget);
			check("真实玩家近战可推进凋亡条", Math.abs(gained - 25.0D) < 0.01D,
					"value=" + gained + ", source=player_attack");
			Apoptosis.clearMeleeWindowsForTest();
			Apoptosis.clearForTest(realMeleeTarget);
			realMeleeTarget.discard();
		}

		Zombie surpriseTarget = spawnCheckZombie(player, 100.0D, 90.0F);
		if (surpriseTarget == null) {
			check("SE 出其不意可追加推条", false, "Zombie 创建失败");
		} else {
			long tick = player.serverLevel().getServer().getTickCount();
			Apoptosis.prepareSeMeleeContextForTest(player, surpriseTarget, tick, 1, 0);
			var source = player.damageSources().playerAttack(player);
			surpriseTarget.invulnerableTime = 0;
			surpriseTarget.hurt(source, 1.0F);
			surpriseTarget.invulnerableTime = 0;
			surpriseTarget.hurt(source, 1.0F);
			double value = Apoptosis.value(surpriseTarget);
			check("SE 出其不意可追加推条", Math.abs(value - 50.0D) < 0.01D,
					"value=" + value + "（期望 50 = 主命中 25 + 出其不意 25）");
			Apoptosis.clearMeleeWindowsForTest();
			Apoptosis.clearForTest(surpriseTarget);
			surpriseTarget.discard();
		}

		Zombie electricMain = spawnCheckZombie(player, 100.0D, 90.0F);
		Zombie electricTarget = spawnCheckZombie(player, 100.0D, 90.0F);
		if (electricMain == null || electricTarget == null) {
			check("SE 电刀可追加推条", false, "Zombie 创建失败");
		} else {
			long tick = player.serverLevel().getServer().getTickCount();
			Apoptosis.prepareSeMeleeContextForTest(player, electricMain, tick, 0, 1);
			var source = player.damageSources().playerAttack(player);
			electricTarget.invulnerableTime = 0;
			electricTarget.hurt(source, 1.0F);
			electricTarget.invulnerableTime = 0;
			electricTarget.hurt(source, 1.0F);
			double value = Apoptosis.value(electricTarget);
			check("SE 电刀可追加推条", Math.abs(value - 25.0D) < 0.01D,
					"value=" + value + "（期望 25，覆盖 0 tick 延迟且同目标不重复）");
			Apoptosis.clearMeleeWindowsForTest();
			Apoptosis.clearForTest(electricTarget);
			electricTarget.discard();
			electricMain.discard();
		}

		equip(player, ApocryphaSlots.PERDITION_MASS, Apocrypha.SCOURGED_HEART.get());
		Zombie ownerTarget = spawnCheckZombie(player, 100.0D);
		if (ownerTarget == null) {
			check("笞心归属测试目标", false, "Zombie 创建失败");
		} else {
			for (int hit = 0; hit < 6; hit++) {
				Apoptosis.pushForTest(player, ownerTarget, 10.0F);
			}
			check("笞心爆条登记引爆者", player.getUUID().equals(Apoptosis.executeOwnerForTest(ownerTarget)),
					"owner=" + Apoptosis.executeOwnerForTest(ownerTarget));
			Apoptosis.clearForTest(ownerTarget);
			ownerTarget.discard();
		}

		Zombie ownerExecute = spawnCheckZombie(player, 20.0D, 1.5F);
		if (ownerExecute != null) {
			Apoptosis.setStateForTest(ownerExecute, 100, 0, player.getUUID());
			ownerExecute.invulnerableTime = 0;
			ownerExecute.hurt(player.damageSources().playerAttack(player), 0.5F);
			check("笞心引爆者可斩杀自己的损伤状态", !ownerExecute.isAlive(),
					"health=" + ownerExecute.getHealth() + ", used=" + Apoptosis.executeUsedForTest(ownerExecute));
			Apoptosis.clearForTest(ownerExecute);
			ownerExecute.discard();
		}

		Zombie foreignState = spawnCheckZombie(player, 20.0D, 1.5F);
		if (foreignState != null) {
			Apoptosis.setStateForTest(foreignState, 100, 0, UUID.randomUUID());
			foreignState.invulnerableTime = 0;
			foreignState.hurt(player.damageSources().playerAttack(player), 0.5F);
			check("笞心不能接手他人的损伤状态", foreignState.isAlive(),
					"health=" + foreignState.getHealth());
			Apoptosis.clearForTest(foreignState);
			foreignState.discard();
		}

		unequip(player, ApocryphaSlots.PERDITION_SYNECDOCHE);
		Zombie noBaseExecute = spawnCheckZombie(player, 20.0D, 1.5F);
		if (noBaseExecute != null) {
			Apoptosis.setStateForTest(noBaseExecute, 100, 0, player.getUUID());
			noBaseExecute.invulnerableTime = 0;
			noBaseExecute.hurt(player.damageSources().playerAttack(player), 0.5F);
			check("笞心缺少堕天时不能斩杀", noBaseExecute.isAlive(),
					"health=" + noBaseExecute.getHealth());
			Apoptosis.clearForTest(noBaseExecute);
			noBaseExecute.discard();
		}
		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		unequip(player, ApocryphaSlots.PERDITION_MASS);
		Zombie noHeartExecute = spawnCheckZombie(player, 20.0D, 1.5F);
		if (noHeartExecute != null) {
			Apoptosis.setStateForTest(noHeartExecute, 100, 0, player.getUUID());
			noHeartExecute.invulnerableTime = 0;
			noHeartExecute.hurt(player.damageSources().playerAttack(player), 0.5F);
			check("笞心卸下后不能斩杀", noHeartExecute.isAlive(),
					"health=" + noHeartExecute.getHealth());
			Apoptosis.clearForTest(noHeartExecute);
			noHeartExecute.discard();
		}

		clearCurios(player);
		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		equip(player, ApocryphaSlots.PERDITION_REQUIEM, Apocrypha.FINAL_SONG.get());
		Zombie songTarget = spawnCheckZombie(player, 100.0D);
		if (songTarget != null) {
			for (int hit = 0; hit < 6; hit++) {
				Apoptosis.pushForTest(player, songTarget, 10.0F);
			}
			check("终歌需同戴堕天并亲手引爆",
					Apoptosis.isInjured(songTarget)
							&& Math.abs(Apoptosis.healReductionForTest(songTarget) - 95.0D) < 0.01D
							&& Math.abs(Apoptosis.damageTakenBonusForTest(songTarget) - 30.0D) < 0.01D,
					"heal=" + Apoptosis.healReductionForTest(songTarget)
							+ ", bonus=" + Apoptosis.damageTakenBonusForTest(songTarget));
			Apoptosis.clearForTest(songTarget);
			songTarget.discard();
		}

		clearCurios(player);
		equip(player, ApocryphaSlots.PERDITION_MERCY, Apocrypha.WITHERED_BRUSH.get());
		Zombie fearWithoutBase = spawnCheckZombie(player, 100.0D);
		boolean fearPush = fearWithoutBase != null && Apoptosis.pushForTest(player, fearWithoutBase, 10.0F);
		check("枯笔缺少堕天时不能引发恐惧", fearWithoutBase != null && !fearPush
						&& !WitheredBrush.isFearedForTest(fearWithoutBase),
				"pushed=" + fearPush);
		if (fearWithoutBase != null) {
			Apoptosis.clearForTest(fearWithoutBase);
			WitheredBrush.clear(fearWithoutBase);
			fearWithoutBase.discard();
		}
		equip(player, ApocryphaSlots.PERDITION_SYNECDOCHE, Apocrypha.FALLEN_HEAVEN.get());
		Zombie fearTarget = spawnCheckZombie(player, 100.0D);
		if (fearTarget != null) {
			for (int hit = 0; hit < 6; hit++) {
				Apoptosis.pushForTest(player, fearTarget, 10.0F);
			}
			check("枯笔同戴堕天并引爆后施加恐惧", WitheredBrush.isFearedForTest(fearTarget),
					"feared=" + WitheredBrush.isFearedForTest(fearTarget));
			Apoptosis.clearForTest(fearTarget);
			WitheredBrush.clear(fearTarget);
			fearTarget.discard();
		}

		clearCurios(player);
		FallenPlumeWings.clear(player);
	}

	private static void checkNewTestamentSeScaling(ServerPlayer player) {
		Arrow untrackedArrow = new Arrow(player.serverLevel(), player, new ItemStack(Items.ARROW), null);
		float bridgedMultiplier = SummyEnchantmentRef.deathEyeMultiplier(untrackedArrow);
		check("死亡之眼 1 倍不改变新约触发基准",
				Math.abs(NewTestamentEffect.normalizeTriggerAmountForTest(100.0F, bridgedMultiplier)
						- 100.0F) < 0.001F,
				"raw=100, bridged multiplier=" + bridgedMultiplier);
		check("死亡之眼 3 倍从新约触发基准剥离",
				Math.abs(NewTestamentEffect.normalizeTriggerAmountForTest(574.68F, 3.0F)
						- 191.56F) < 0.01F,
				"raw=574.68, multiplier=3");
		check("非法死亡之眼倍率回退原值",
				Math.abs(NewTestamentEffect.normalizeTriggerAmountForTest(100.0F, 0.0F)
						- 100.0F) < 0.001F,
				"raw=100, multiplier=0");

		NewTestamentEffect.clearShotClaimsForTest();
		UUID playerId = player.getUUID();
		int targetA = Integer.MAX_VALUE - 100;
		int targetB = Integer.MAX_VALUE - 101;
		long tick = player.serverLevel().getServer().getTickCount();
		check("同 tick 同目标首个箭允许判定",
				NewTestamentEffect.claimShotForTest(playerId, targetA, tick), "first");
		check("同 tick 同目标后续箭被合并",
				!NewTestamentEffect.claimShotForTest(playerId, targetA, tick), "duplicate");
		check("同 tick 不同目标仍各自判定",
				NewTestamentEffect.claimShotForTest(playerId, targetB, tick), "other target");
		check("同 tick 不同射手对同目标独立判定",
				NewTestamentEffect.claimShotForTest(UUID.randomUUID(), targetA, tick), "other shooter");
		check("同一目标下一 tick 重新允许判定",
				NewTestamentEffect.claimShotForTest(playerId, targetA, tick + 1), "next tick");
		NewTestamentEffect.clearShotClaimsForTest();
	}

	/** SR 2.0.0：三类 SRA 真伤同时免 SR 正面增伤与 SE 死神祝福，但仍按固定基础值破限伤。 */
	private static void checkFixedDamageBlacklist(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		TagKey<DamageType> srTag = TagKey.create(Registries.DAMAGE_TYPE,
				ResourceLocation.fromNamespaceAndPath("summy-reliquary",
						"fixed_true_damage_no_bonus"));
		TagKey<DamageType> seTag = TagKey.create(Registries.DAMAGE_TYPE,
				ResourceLocation.fromNamespaceAndPath("summy_enchantment",
						"no_deaths_blessing_outgoing"));
		String[] paths = {"new_testament_arrow", "holy_arrow", "apoptosis_element"};
		boolean tagsOk = true;
		for (String path : paths) {
			DamageSource source = sraDamageSource(level, player, path);
			boolean srTagged = source != null && source.is(srTag);
			boolean seTagged = source != null && source.is(seTag);
			boolean srNoBonus = source != null
					&& HolyLightEffect.isFixedDamageWithoutBonus(source)
					&& !HolyLightEffect.shouldApplyPlayerDamageBonuses(source);
			tagsOk &= srTagged && seTagged && srNoBonus;
			log("固定真伤标签 " + path + "：SR=" + srTagged
					+ "、SE=" + seTagged + "、免SR增伤=" + srNoBonus);
		}
		check("SRA 三类固定真伤同时进入 SR/SE 标签", tagsOk, "types=" + String.join(",", paths));

		DamageSource source = sraDamageSource(level, player, "new_testament_arrow");
		if (source == null) {
			check("固定真伤基础值补差", false, "缺少 new_testament_arrow 伤害类型");
			return;
		}
		boolean originalEnabled = com.summy.reliquary.config.ReliquaryConfig
				.trueDamageIgnoresDamageLimits();
		FixedCapZombie target = new FixedCapZombie(level, 5.0F, 30.0F);
		target.moveTo(player.position().add(4.0D, 0.0D, 0.0D));
		target.setNoAi(true);
		var maxHealth = target.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth != null) {
			maxHealth.setBaseValue(100.0D);
		}
		target.setHealth(100.0F);
		level.addFreshEntity(target);
		try {
			com.summy.reliquary.config.ReliquaryConfig
					.setTrueDamageIgnoresDamageLimitsForDevCheck(true);
			float before = target.getHealth();
			boolean landed = TrueDamageLimits.hurt(target, source, 20.0F);
			float lost = before - target.getHealth();
			check("固定真伤只按基础 20 补差", landed && Math.abs(lost - 20.0F) < 1.0E-4F,
					"lost=" + lost + "（观察值 30，实际受理 5，期望总损失 20）");
		} finally {
			com.summy.reliquary.config.ReliquaryConfig
					.setTrueDamageIgnoresDamageLimitsForDevCheck(originalEnabled);
			target.discard();
		}
	}

	/** 逐一走四个真实产伤入口，避免只验证静态标签而未验证实际调用点。 */
	private static void checkFixedDamageEntrypoints(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		boolean originalEnabled = com.summy.reliquary.config.ReliquaryConfig
				.trueDamageIgnoresDamageLimits();
		NewTestamentArrow arrow = new NewTestamentArrow(level, player);
		HolyArrow holyArrow = new HolyArrow(level, player);
		try {
			com.summy.reliquary.config.ReliquaryConfig
					.setTrueDamageIgnoresDamageLimitsForDevCheck(true);

			FixedCapZombie arrowTarget = fixedCapTarget(level, player, 12.0D);
			float arrowBefore = arrowTarget.getHealth();
			boolean arrowLanded = arrow.resolveImpactForTest(level, player, arrowTarget, 20.0F);
			float arrowLost = arrowBefore - arrowTarget.getHealth();
			check("普通落箭真实入口固定补差",
					arrowLanded && Math.abs(arrowLost - 20.0F) < 1.0E-4F,
					"lost=" + arrowLost);
			arrowTarget.discard();

			FixedCapZombie holyTarget = fixedCapTarget(level, player, 14.0D);
			float holyBefore = holyTarget.getHealth();
			boolean holyLanded = holyArrow.resolveImpactForTest(level, player, holyTarget, 20.0F);
			float holyLost = holyBefore - holyTarget.getHealth();
			check("圣光矢真实入口固定补差",
					holyLanded && Math.abs(holyLost - 20.0F) < 1.0E-4F,
					"lost=" + holyLost);
			holyTarget.discard();

			FixedCapZombie instantTarget = fixedCapTarget(level, player, 16.0D);
			float instantBefore = instantTarget.getHealth();
			NewTestamentEffect.settleInstantlyForTest(level, player, instantTarget, 3, 20.0F);
			float instantLost = instantBefore - instantTarget.getHealth();
			check("逆羽瞬时落箭逐笔固定补差",
					Math.abs(instantLost - 60.0F) < 1.0E-4F,
					"lost=" + instantLost);
			com.summy.reliquary.apocrypha.effect.ScatterVolley.clearShooter(player.getUUID());
			instantTarget.discard();

			FixedCapZombie elementTarget = fixedCapTarget(level, player, 18.0D);
			float elementBefore = elementTarget.getHealth();
			boolean elementLanded = Apoptosis.dealElementDamageForTest(player, elementTarget, 20.0F);
			float elementLost = elementBefore - elementTarget.getHealth();
			check("凋亡元素伤害真实入口固定补差",
					elementLanded && Math.abs(elementLost - 20.0F) < 1.0E-4F,
					"lost=" + elementLost);
			elementTarget.discard();
		} finally {
			com.summy.reliquary.config.ReliquaryConfig
					.setTrueDamageIgnoresDamageLimitsForDevCheck(originalEnabled);
			com.summy.reliquary.apocrypha.effect.ScatterVolley.clearShooter(player.getUUID());
		}
	}

	private static FixedCapZombie fixedCapTarget(ServerLevel level, ServerPlayer player, double xOffset) {
		FixedCapZombie target = new FixedCapZombie(level, 5.0F, 30.0F);
		target.moveTo(player.position().add(xOffset, 0.0D, 0.0D));
		target.setNoAi(true);
		var maxHealth = target.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth != null) {
			maxHealth.setBaseValue(100.0D);
		}
		target.setHealth(100.0F);
		level.addFreshEntity(target);
		return target;
	}

	private static DamageSource sraDamageSource(ServerLevel level, ServerPlayer attacker, String path) {
		ResourceKey<DamageType> key = ResourceKey.create(Registries.DAMAGE_TYPE, Apocrypha.id(path));
		return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
				.getHolder(key)
				.map(holder -> new DamageSource(holder, attacker, attacker))
				.orElse(null);
	}

	/** 模拟第三方把事件金额观察为不同值、实际 hurt 只受理固定上限。 */
	private static final class FixedCapZombie extends Zombie {
		private final float cap;
		private final float observedAmount;

		private FixedCapZombie(ServerLevel level, float cap, float observedAmount) {
			super(EntityType.ZOMBIE, level);
			this.cap = cap;
			this.observedAmount = observedAmount;
		}

		@Override
		public boolean hurt(DamageSource source, float amount) {
			TrueDamageLimits.capture(new LivingIncomingDamageEvent(
					this, new DamageContainer(source, observedAmount)));
			float accepted = Math.min(Math.max(0.0F, amount), cap);
			setHealth(Math.max(0.0F, getHealth() - accepted));
			return true;
		}
	}

	private static void checkStrictSwitch(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		setAngel(player);
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());
		FeatherCharge.setStateForTest(player, 8, 1);
		ApocryphaConfig.setEnableForTest(false);
		FeatherCharge.tickDecayForTest(player);
		check("总开关关闭时保留光羽和倒计时", FeatherCharge.charge(player) == 8
				&& FeatherCharge.decayTimerForTest(player) == 1, "charge=" + FeatherCharge.charge(player)
				+ ", timer=" + FeatherCharge.decayTimerForTest(player));
		FallenPlumeWings.clear(player);
		FallenPlumeWings.flash(player);
		check("总开关关闭时不能展开恶魔翅膀", !FallenPlumeWings.isActiveForTest(player),
				"active=" + FallenPlumeWings.isActiveForTest(player));

		Zombie mob = EntityType.ZOMBIE.create(level);
		if (mob != null) {
			mob.moveTo(player.position().add(2.0D, 0.0D, 0.0D));
			level.addFreshEntity(mob);
			WitheredBrush.applyFear(level, player, mob);
			check("总开关关闭时不能施加恐惧", !WitheredBrush.isFearedForTest(mob),
					"feared=" + WitheredBrush.isFearedForTest(mob));
			WitheredBrush.clear(mob);
			mob.discard();
		}
		ApocryphaClientInput.resetAirJumpForTest();
		check("总开关关闭时客户端不消费二段跳",
				!ApocryphaClientInput.consumeAirJumpForTest(new AirJumpSettingsMessage(false, 1, 0.5D)),
				"max=1");
		ApocryphaConfig.setEnableForTest(true);
		check("总开关已恢复", ApocryphaConfig.enable(), "enable=" + ApocryphaConfig.enable());
		FeatherCharge.tickDecayForTest(player);
		check("重开总开关后继续光羽衰减", FeatherCharge.charge(player) == 6,
				"charge=" + FeatherCharge.charge(player));
	}

	private static void checkSacramentRelease(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		setAngel(player);
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_GRACE, Apocrypha.WING_FEATHER_SACRAMENT.get());
		FeatherCharge.setStateForTest(player, 8, 600);
		ItemStack oldHand = player.getMainHandItem();
		ItemStack oldOffhand = player.getOffhandItem();
		ItemStack bow = new ItemStack(Items.BOW);
		player.setItemInHand(InteractionHand.MAIN_HAND, bow);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 4));
		try {
			int duration = bow.getUseDuration(player);
			player.startUsingItem(InteractionHand.MAIN_HAND);
			((BowItem) bow.getItem()).releaseUsing(bow, level, player, duration - 1);
			check("圣餐轻点弓不扣光羽", FeatherCharge.charge(player) == 8,
					"charge=" + FeatherCharge.charge(player));

			FeatherCharge.setStateForTest(player, 8, 600);
			rejectSacramentArrow = true;
			try {
				((BowItem) bow.getItem()).releaseUsing(bow, level, player, duration - 20);
				check("箭矢生成被取消时不扣光羽", FeatherCharge.charge(player) == 8,
						"charge=" + FeatherCharge.charge(player));
			} finally {
				rejectSacramentArrow = false;
			}
			((BowItem) bow.getItem()).releaseUsing(bow, level, player, duration - 20);
			List<Arrow> arrows = level.getEntitiesOfClass(Arrow.class, player.getBoundingBox().inflate(4),
					arrow -> arrow.getOwner() == player);
			long marked = arrows.stream().filter(arrow -> SacramentArrows.isSacrament(
					level.damageSources().arrow(arrow, player))).count();
			check("实际出箭后扣一对光羽并标记圣餐", FeatherCharge.charge(player) == 6 && marked == 1,
					"charge=" + FeatherCharge.charge(player) + ", marked=" + marked);
			arrows.forEach(Arrow::discard);
			checkSacramentCrossbow(player, false);
			checkSacramentCrossbow(player, true);
		} finally {
			player.stopUsingItem();
			player.setItemInHand(InteractionHand.MAIN_HAND, oldHand);
			player.setItemInHand(InteractionHand.OFF_HAND, oldOffhand);
		}
	}

	private static void checkSacramentCrossbow(ServerPlayer player, boolean multishot) {
		ServerLevel level = player.serverLevel();
		ItemStack weapon = new ItemStack(Items.CROSSBOW);
		if (multishot) {
			weapon.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
					.getHolderOrThrow(Enchantments.MULTISHOT), 1);
		}
		player.stopUsingItem();
		player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(multishot ? Items.ARROW : Items.FIREWORK_ROCKET, 4));
		player.startUsingItem(InteractionHand.MAIN_HAND);
		CrossbowItem crossbow = (CrossbowItem) weapon.getItem();
		crossbow.releaseUsing(weapon, level, player, weapon.getUseDuration(player) - 60);
		player.stopUsingItem();
		FeatherCharge.setStateForTest(player, 8, 600);
		crossbow.use(level, player, InteractionHand.MAIN_HAND);
		if (multishot) {
			List<Arrow> arrows = level.getEntitiesOfClass(Arrow.class, player.getBoundingBox().inflate(4),
					arrow -> arrow.getOwner() == player);
			long marked = arrows.stream().filter(arrow -> SacramentArrows.isSacrament(
					level.damageSources().arrow(arrow, player))).count();
			check("多重射击三支箭只标记一支圣餐", arrows.size() == 3 && marked == 1 && FeatherCharge.charge(player) == 6,
					"arrows=" + arrows.size() + ", marked=" + marked + ", charge=" + FeatherCharge.charge(player));
			arrows.forEach(Arrow::discard);
		} else {
			List<FireworkRocketEntity> rockets = level.getEntitiesOfClass(FireworkRocketEntity.class,
					player.getBoundingBox().inflate(4), rocket -> true);
			check("烟花弩实际发射且不扣光羽", rockets.size() == 1 && FeatherCharge.charge(player) == 8,
					"rockets=" + rockets.size() + ", charge=" + FeatherCharge.charge(player));
			rockets.forEach(FireworkRocketEntity::discard);
		}
	}

	@SubscribeEvent
	public static void onReviewFixtureEntityJoin(EntityJoinLevelEvent event) {
		if (!ENABLED || event.getLevel().isClientSide()) {
			return;
		}
		if (rejectSacramentArrow && event.getEntity() instanceof Arrow
				|| rejectRestoreDrop && event.getEntity() instanceof ItemEntity item
						&& RESTORE_STILL_PENDING.equals(item.getItem().getHoverName().getString())) {
			event.setCanceled(true);
		}
	}

	private static void prepareReentrantVolley(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		volleyCallbackRan = false;
		volleyWitnessHits = 0;
		Zombie callback = new Zombie(EntityType.ZOMBIE, level) {
			@Override
			public boolean hurt(DamageSource source, float amount) {
				if (!isVolleyTestHit(source, player)) {
					return super.hurt(source, amount);
				}
				volleyCallbackRan = true;
				PairedWings.clearShooter(player.getUUID());
				discard();
				return false;
			}
		};
		callback.setPos(player.getX() + 8.0D, player.getY(), player.getZ());
		callback.setNoAi(true);
		level.addFreshEntity(callback);
		// 只统计该射手的落箭是否进入受伤入口，避免环境伤害干扰批次撤销的判断。
		volleyWitness = new Zombie(EntityType.ZOMBIE, level) {
			@Override
			public boolean hurt(DamageSource source, float amount) {
				if (isVolleyTestHit(source, player)) {
					volleyWitnessHits++;
				}
				return super.hurt(source, amount);
			}
		};
		volleyWitness.setPos(player.getX() + 3.0D, player.getY() + 4.0D, player.getZ());
		volleyWitness.setNoGravity(true);
		volleyWitness.setNoAi(true);
		level.addFreshEntity(volleyWitness);
		PairedWings.enqueueVolley(level, player, callback, callback.position(), 1, 1.0D, 5.0F, true);
		PairedWings.enqueueVolley(level, player, volleyWitness, volleyWitness.position(), 1, 1.0D, 5.0F, true);
	}

	private static boolean isVolleyTestHit(DamageSource source, ServerPlayer shooter) {
		return source.getEntity() == shooter && source.getDirectEntity() instanceof NewTestamentArrow;
	}

	private static void checkReentrantVolley() {
		check("比翼伤害回调撤销同一射手本 tick 的待发批次", volleyCallbackRan
				&& volleyWitness.isAlive() && volleyWitnessHits == 0,
				"callback=" + volleyCallbackRan + ", hits=" + volleyWitnessHits + ", health=" + volleyWitness.getHealth());
		volleyWitness.discard();
		volleyWitness = null;
	}

	private static void prepareMissingTargetVolley(ServerPlayer player) {
		Zombie target = spawnCheckZombie(player, 20.0D);
		target.setPos(player.getX() + 14.0D, player.getY(), player.getZ() + 8.0D);
		removedVolleyCenter = target.position();
		PairedWings.enqueueVolley(player.serverLevel(), player, target, removedVolleyCenter, 1, 1.0D, 5.0F, true);
		target.discard();
	}

	private static void checkMissingTargetVolley(ServerPlayer player) {
		List<NewTestamentArrow> arrows = player.serverLevel().getEntitiesOfClass(NewTestamentArrow.class,
				new AABB(removedVolleyCenter, removedVolleyCenter).inflate(4.0D, 24.0D, 4.0D),
				arrow -> arrow.getOwner() == player);
		check("逆羽目标移除后仍只补发视觉箭", arrows.size() == 1 && arrows.get(0).isVisualOnly(),
				"arrows=" + arrows.size());
		arrows.forEach(NewTestamentArrow::discard);
	}

	private static void triggerZeroSwiftRatio(ServerPlayer player) {
		setAngel(player);
		clearCurios(player);
		equip(player, ApocryphaSlots.NEW_TESTAMENT_HALO, Apocrypha.NEW_TESTAMENT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_TALENT, Apocrypha.SWIFT_FEATHER_COVENANT.get());
		equip(player, ApocryphaSlots.NEW_TESTAMENT_GRACE, Apocrypha.WING_FEATHER_SACRAMENT.get());
		FeatherCharge.setStateForTest(player, 8, 600);
		Zombie target = spawnCheckZombie(player, 100.0D);
		target.setPos(player.getX() + 6.0D, player.getY(), player.getZ() - 12.0D);
		swiftVolleyCenter = target.position();
		ServerLevel level = player.serverLevel();
		Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), null);
		int originalRatio = ApocryphaConfig.swiftDamageRatioPercent();
		try {
			ApocryphaConfig.setSwiftDamageRatioForTest(0);
			check("迅羽零比例测试通过圣餐触发落箭",
					SacramentArrows.markFiredArrow(arrow) && target.hurt(level.damageSources().arrow(arrow, player), 5.0F),
					"ratio=" + ApocryphaConfig.swiftDamageRatioPercent());
		} finally {
			ApocryphaConfig.setSwiftDamageRatioForTest(originalRatio);
			target.discard();
		}
	}

	private static void checkZeroSwiftRatio(ServerPlayer player) {
		List<NewTestamentArrow> arrows = player.serverLevel().getEntitiesOfClass(NewTestamentArrow.class,
				new AABB(swiftVolleyCenter, swiftVolleyCenter).inflate(4.0D, 24.0D, 4.0D),
				arrow -> arrow.getOwner() == player && !arrow.isVisualOnly());
		float fixedDamage = (float) ApocryphaConfig.arrowDamage();
		check("迅羽零比例产出的落箭仍钉住新约基础伤害",
				!arrows.isEmpty() && arrows.stream().allMatch(arrow -> arrow.pinnedDamage() == fixedDamage),
				"pinned=" + arrows.stream().map(NewTestamentArrow::pinnedDamage).toList());
		arrows.forEach(NewTestamentArrow::discard);
		com.summy.reliquary.apocrypha.effect.ScatterVolley.clearShooter(player.getUUID());
	}

	private static void prepareRestoreRetry(ServerPlayer player) {
		run(player, "gamemode survival @s");
		clearCurios(player);
		for (int slot = 0; slot < 36; slot++) {
			player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
		}
		player.getInventory().setItem(0, namedRestoreStack(RESTORE_ALREADY_DELIVERED));
		player.getInventory().setItem(1, namedRestoreStack(RESTORE_STILL_PENDING));
		rejectRestoreDrop = true;
		ApocryphaAcquisition.onLivingDeath(new LivingDeathEvent(player, player.damageSources().generic()));
		player.getInventory().setItem(0, ItemStack.EMPTY);
		player.getInventory().setItem(1, new ItemStack(Items.STONE, 64));
	}

	private static void repeatDeathWhileRestorePending(ServerPlayer player) {
		ItemStack delivered = player.getInventory().getItem(0);
		check("掉落被取消时仍保留已归还的部分", RESTORE_ALREADY_DELIVERED.equals(delivered.getHoverName().getString()),
				"first=" + delivered.getHoverName().getString());
		// 已领走的饰品不应再次发放；第二次死亡保留新件和上一次未归还的旧件。
		player.getInventory().setItem(0, namedRestoreStack(RESTORE_NEXT_DEATH));
		ApocryphaAcquisition.onLivingDeath(new LivingDeathEvent(player, player.damageSources().generic()));
		player.getInventory().setItem(0, ItemStack.EMPTY);
		player.getInventory().setItem(1, ItemStack.EMPTY);
		rejectRestoreDrop = false;
	}

	private static void checkPreviousRestoreAfterSecondDeath(ServerPlayer player) {
		List<String> names = new ArrayList<>();
		for (int slot = 0; slot < 36; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(Apocrypha.NEW_TESTAMENT.get())) {
				names.add(stack.getHoverName().getString());
			}
		}
		check("跨 tick 死亡合并未归还记录且不复制已领走的饰品",
				names.size() == 2 && names.containsAll(List.of(RESTORE_STILL_PENDING, RESTORE_NEXT_DEATH)),
				"names=" + names);
		player.getInventory().clearContent();
	}

	private static ItemStack namedRestoreStack(String name) {
		ItemStack stack = new ItemStack(Apocrypha.NEW_TESTAMENT.get());
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return stack;
	}

	private static void checkBilingualTooltipTemplates() {
		try {
			JsonObject zh = readLanguage("zh_cn");
			JsonObject en = readLanguage("en_us");
			String zhNew = renderTemplate(zh.get("item.summy-reliquary-apocrypha.new_testament.shift.2")
					.getAsString(), 35, 8, 25, 3, 5);
			String enNew = renderTemplate(en.get("item.summy-reliquary-apocrypha.new_testament.shift.2")
					.getAsString(), 35, 8, 25, 3, 5);
			String zhWing = renderTemplate(zh.get("item.summy-reliquary-apocrypha.wing_feather_sacrament.shift.7")
					.getAsString(), 10, 2);
			String enWing = renderTemplate(en.get("item.summy-reliquary-apocrypha.wing_feather_sacrament.shift.7")
					.getAsString(), 10, 2);
			zhNew = stripInlineMarkers(zhNew);
			enNew = stripInlineMarkers(enNew);
			zhWing = stripInlineMarkers(zhWing);
			enWing = stripInlineMarkers(enWing);
			check("中文新约提示参数顺序", zhNew.contains("35%") && zhNew.contains("8 格")
							&& zhNew.contains("0~25°") && zhNew.contains("3~5"),
					zhNew);
			check("英文新约提示参数顺序", enNew.contains("35%") && enNew.contains("8 blocks")
							&& enNew.contains("3~5") && enNew.contains("0~25°"),
					enNew);
			check("中文翼羽衰减参数顺序", zhWing.contains("10 秒后") && zhWing.contains("每 2 秒"),
					zhWing);
			check("英文翼羽衰减参数顺序", enWing.contains("after 10 s") && enWing.contains("every 2 s"),
					enWing);
		} catch (Throwable throwable) {
			check("双语提示模板读取", false, throwable.toString());
		}
	}

	private static JsonObject readLanguage(String locale) throws Exception {
		String path = "/assets/summy-reliquary-apocrypha/lang/" + locale + ".json";
		try (var stream = ApocryphaDevCheck.class.getResourceAsStream(path)) {
			if (stream == null) {
				throw new IllegalStateException("找不到语言文件 " + path);
			}
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static String renderTemplate(String template, Object... args) {
		String result = template;
		for (Object arg : args) {
			result = result.replaceFirst("%s", java.util.regex.Matcher.quoteReplacement(String.valueOf(arg)));
		}
		return result;
	}

	private static String stripInlineMarkers(String value) {
		return value.replaceAll("\\{[^|}]+\\|([^}]*)}", "$1");
	}

	private static void equip(ServerPlayer player, String slot, Item item) {
		CuriosApi.getCuriosInventory(player).ifPresent(handler ->
				handler.setEquippedCurio(slot, 0, new ItemStack(item)));
	}

	private static void unequip(ServerPlayer player, String slot) {
		CuriosApi.getCuriosInventory(player).ifPresent(handler ->
				handler.setEquippedCurio(slot, 0, ItemStack.EMPTY));
	}

	private static void clearCurios(ServerPlayer player) {
		CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
			for (var entry : handler.getCurios().entrySet()) {
				for (int slot = 0; slot < entry.getValue().getSlots(); slot++) {
					handler.setEquippedCurio(entry.getKey(), slot, ItemStack.EMPTY);
				}
			}
		});
	}

	private static Zombie spawnCheckZombie(ServerPlayer player, double maxHealth) {
		return spawnCheckZombie(player, maxHealth, (float) maxHealth);
	}

	private static Zombie spawnCheckZombie(ServerPlayer player, double maxHealth, float health) {
		ServerLevel level = player.serverLevel();
		Zombie zombie = EntityType.ZOMBIE.create(level);
		if (zombie == null) {
			return null;
		}
		zombie.moveTo(player.position().add(3.0D, 0.0D, 0.0D));
		zombie.setNoAi(true);
		zombie.setInvulnerable(false);
		var maxHealthAttribute = zombie.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealthAttribute != null) {
			maxHealthAttribute.setBaseValue(maxHealth);
		}
		zombie.setHealth(Math.min(health, zombie.getMaxHealth()));
		level.addFreshEntity(zombie);
		return zombie;
	}

	private static void clearInventory(ServerPlayer player) {
		player.getInventory().clearContent();
	}

	private static int countItem(ServerPlayer player, Item item) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		if (CurioHelper.wears(player, item)) {
			count++;
		}
		return count;
	}

	private static int countManagedItems(ServerPlayer player) {
		return countItem(player, Apocrypha.NEW_TESTAMENT.get())
				+ countItem(player, Apocrypha.SWIFT_FEATHER_COVENANT.get())
				+ countItem(player, Apocrypha.WING_FEATHER_SACRAMENT.get())
				+ countItem(player, Apocrypha.INVERSE_FEATHER_HOVER.get())
				+ countItem(player, Apocrypha.PAIRED_WINGS.get())
				+ countItem(player, Apocrypha.FALLEN_HEAVEN.get())
				+ countItem(player, Apocrypha.FALLEN_PLUME.get())
				+ countItem(player, Apocrypha.SCOURGED_HEART.get())
				+ countItem(player, Apocrypha.WITHERED_BRUSH.get())
				+ countItem(player, Apocrypha.FINAL_SONG.get());
	}

	private static void forceSlots(ServerPlayer player, boolean angel) {
		for (String slot : ApocryphaSlots.ANGEL_SERIES_SLOTS) {
			SlotSizing.sync(player, slot, angel ? 1 : 0);
		}
		for (String slot : ApocryphaSlots.DEMON_SERIES_SLOTS) {
			SlotSizing.sync(player, slot, angel ? 0 : 1);
		}
	}

	private static void run(ServerPlayer player, String command) {
		player.getServer().getCommands().performPrefixedCommand(
				player.createCommandSourceStack().withPermission(3), command);
	}

	/** 按服务端测试阶段推进视检，避免客户端在栏位、饰品和目标准备完成前抢拍。 */
	private static void runVisualChecks(Minecraft client) {
		if (visualStep == 0) {
			if (inventoryVisualReady) {
				visualStep = 1;
				visualWait = 10;
			}
			return;
		}
		if (visualStep == 6) {
			if (!barVisualReady) {
				return;
			}
			client.options.setCameraType(CameraType.FIRST_PERSON);
			visualStep = 7;
			visualWait = 20;
			return;
		}
		if (visualWait > 0) {
			visualWait--;
			return;
		}
		switch (visualStep) {
			case 1 -> {
				client.setScreen(new InventoryScreen(client.player));
				visualStep = 2;
				visualWait = 10;
			}
			case 2 -> {
				screenshot(client, "sra_devcheck_inventory.png");
				client.setScreen(null);
				visualStep = 3;
				visualWait = 10;
			}
			case 3 -> {
				client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				visualStep = 4;
				visualWait = 10;
			}
			case 4 -> {
				screenshot(client, "sra_devcheck_wings.png");
				visualStep = 5;
				visualWait = 10;
			}
			case 5 -> {
				client.options.setCameraType(CameraType.FIRST_PERSON);
				visualStep = 6;
			}
			case 7 -> {
				screenshot(client, "sra_devcheck_apoptosis.png");
				visualStep = 8;
				visualWait = 40;
			}
			case 8 -> {
				if (PENDING_SCREENSHOTS.get() == 0 && checksComplete) {
					finish(client, "客户端自检结束");
				}
			}
			default -> {
			}
		}
	}

	private static void screenshot(Minecraft client, String name) {
		PENDING_SCREENSHOTS.incrementAndGet();
		Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(),
				message -> {
					log("截图 " + name + "：" + message.getString());
					PENDING_SCREENSHOTS.decrementAndGet();
				});
	}

	private static synchronized void check(String label, boolean ok, String detail) {
		checks++;
		if (!ok) {
			FAILURES.add(label + "｜" + detail);
		}
		log((ok ? "OK  " : "FAIL") + " " + label + "｜" + detail);
	}

	private static void finish(Minecraft client, String reason) {
		if (finished) {
			return;
		}
		finished = true;
		log("===== " + reason + "：检查 " + checks + " 项，失败 " + FAILURES.size() + " 项 =====");
		for (String failure : FAILURES) {
			log("FAILED｜" + failure);
		}
		client.stop();
	}

	private static void log(String message) {
		Apocrypha.LOGGER.info("[DEVCHECK] {}", message);
	}
}
