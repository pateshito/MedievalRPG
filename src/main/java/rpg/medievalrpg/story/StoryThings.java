package rpg.medievalrpg.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.village.Settlements;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** What the main story adds to the world: its people, the page that was torn out and the gift of each ending. */
public final class StoryThings {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Medievalrpg.MODID);

    private static final DeferredHolder<EntityType<?>, EntityType<Figure>> FIGURE = ENTITIES.register("story_figure", () -> EntityType.Builder.<Figure>of(Figure::new, MobCategory.MISC)
            .sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(8).fireImmune().noSave().build("story_figure"));
    private static final DeferredHolder<EntityType<?>, EntityType<Blot>> BLOT = ENTITIES.register("blot", () -> EntityType.Builder.<Blot>of(Blot::new, MobCategory.MONSTER)
            .sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(8).build("blot"));

    /** The place written with the quill, and the one it was last used from. */
    record Places(Optional<GlobalPos> home, Optional<GlobalPos> away) {
        static final Places NONE = new Places(Optional.empty(), Optional.empty());
        static final Codec<Places> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                GlobalPos.CODEC.optionalFieldOf("home").forGetter(Places::home), GlobalPos.CODEC.optionalFieldOf("away").forGetter(Places::away)).apply(instance, Places::new));
    }

    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Places>> PLACES = COMPONENTS.registerComponentType("written_places",
            builder -> builder.persistent(Places.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Places.CODEC)));

    /** Whose a gift is, and which of those given to them: when one is given again, the old one is only a memory. */
    record Signed(UUID owner, int copy) {
        static final Codec<Signed> CODEC = RecordCodecBuilder.create(instance -> instance.group(net.minecraft.core.UUIDUtil.CODEC.fieldOf("owner").forGetter(Signed::owner),
                Codec.INT.fieldOf("copy").forGetter(Signed::copy)).apply(instance, Signed::new));
    }

    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Signed>> SIGNED = COMPONENTS.registerComponentType("story_owner",
            builder -> builder.persistent(Signed.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Signed.CODEC)));

    private static final DeferredItem<Item> PAGE = ITEMS.registerItem("lost_page", LostPage::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    private static final DeferredItem<Item> QUILL = ITEMS.registerItem("chronicle_quill", Quill::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
    private static final DeferredItem<Item> CROWN = ITEMS.registerItem("half_crown", properties -> new Told(properties, 2), new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
    private static final DeferredItem<Item> INK = ITEMS.registerItem("blank_ink", BlankInk::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
    private static final DeferredItem<Item> EGG = ITEMS.registerItem("blot_spawn_egg", properties -> new DeferredSpawnEggItem(BLOT, 0x121016, 0xC8202A, properties));

    /** Ticks the half crown needs before it holds back death again, those the ink lasts and those it needs, and those the quill rests. */
    static final int CROWN_REST = 15 * 60 * 20, FORGOTTEN = 25 * 20, INK_REST = 3 * 60 * 20, QUILL_REST = 45 * 20;
    private static final String CROWN_READY = "medievalrpg:half_crown_ready", REPLACED = "medievalrpg:story_gift_day", COPY = "medievalrpg:story_gift_copy";
    private static final Map<UUID, Long> NOBODY = new HashMap<>();

    private StoryThings() {}

    public static EntityType<Figure> figure() {
        return FIGURE.get();
    }

    public static EntityType<Blot> blot() {
        return BLOT.get();
    }

    /** For trying them: {@code kind} at {@code at}, and {@code player} in the Margin. */
    public static Figure show(ServerLevel level, FigureKind kind, Vec3 at, ServerPlayer player) {
        return Story.appear(level, kind, at, player);
    }

    public static void margin(ServerPlayer player) {
        Margin.enter(player);
    }

    static Item lostPage() {
        return PAGE.get();
    }

    static Item gift(Ending ending) {
        return switch (ending) {
            case NAME -> QUILL.get();
            case BURN -> CROWN.get();
            case CHAIR -> INK.get();
        };
    }

    public static List<Item> items() {
        return List.of(PAGE.get(), QUILL.get(), CROWN.get(), INK.get(), EGG.get());
    }

    /** What is remembered of {@code player} also after dying. */
    static net.minecraft.nbt.CompoundTag kept(Player player) {
        var data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new net.minecraft.nbt.CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** The gift of {@code ending} for {@code player} and nobody else; any they had before is worth nothing from now on. */
    static ItemStack signed(ServerPlayer player, Ending ending) {
        int copy = kept(player).getInt(COPY) + 1;
        kept(player).putInt(COPY, copy);
        var stack = new ItemStack(gift(ending));
        stack.set(SIGNED, new Signed(player.getUUID(), copy));
        return stack;
    }

    /** Whether {@code stack} works for {@code player}. Those that nobody signed, from the creative mode, work for everybody. */
    static boolean theirs(ServerPlayer player, ItemStack stack) {
        var signed = stack.get(SIGNED);
        return signed == null || signed.owner().equals(player.getUUID()) && signed.copy() == kept(player).getInt(COPY);
    }

    /** Tells whoever uses the gift of another, or an old copy, that it does nothing. Returns whether it is so. */
    private static boolean faded(Player player, ItemStack stack) {
        if (!(player instanceof ServerPlayer server) || theirs(server, stack)) return false;
        player.displayClientMessage(Component.translatable("item.medievalrpg.story_gift.faded"), true);
        return true;
    }

    /** Whoever has lost what the ending gave them gets it back, once a day, by asking for it. */
    static void replace(ServerPlayer player) {
        var ending = Story.state(player).ending().orElse(null);
        if (ending == null) return;
        java.util.function.Predicate<ItemStack> good = stack -> stack.is(gift(ending)) && theirs(player, stack);
        if (player.getInventory().contains(good) || player.getEnderChestInventory().hasAnyMatching(good)) return;
        long day = player.server.overworld().getDayTime() / 24_000;
        if (kept(player).getLong(REPLACED) > day) return;
        kept(player).putLong(REPLACED, day + 1);
        Story.give(player, signed(player, ending));
        player.sendSystemMessage(Component.translatable("story.medievalrpg.replaced").withStyle(ChatFormatting.GOLD));
    }

    // ---- the items

    /** An item that tells, line by line, what it is and what it does. */
    private static class Told extends Item {
        private final int lines;

        Told(Properties properties, int lines) {
            super(properties);
            this.lines = lines;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> text, TooltipFlag flag) {
            text.add(Component.translatable(getDescriptionId() + ".lore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            for (int line = 1; line <= lines; line++) text.add(Component.translatable(getDescriptionId() + ".hint." + line).withStyle(ChatFormatting.GOLD));
        }
    }

    /** The page the captain wore around the neck: it can be read. */
    private static final class LostPage extends Told {
        LostPage(Properties properties) {
            super(properties, 1);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (level.isClientSide) {
                for (int line = 1; line <= 3; line++) player.displayClientMessage(Component.translatable(getDescriptionId() + ".text." + line).withStyle(ChatFormatting.ITALIC), false);
                player.playSound(SoundEvents.BOOK_PAGE_TURN, 1, 0.8F);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
    }

    /** Writes down a place, and takes its owner there and back again. */
    private static final class Quill extends Told {
        Quill(Properties properties) {
            super(properties, 3);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> text, TooltipFlag flag) {
            super.appendHoverText(stack, context, text, flag);
            stack.getOrDefault(PLACES, Places.NONE).home().ifPresent(home -> text.add(Component.translatable(getDescriptionId() + ".written",
                    home.pos().getX(), home.pos().getY(), home.pos().getZ()).withStyle(ChatFormatting.AQUA)));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (Margin.in(level) || faded(player, stack)) return InteractionResultHolder.fail(stack);
            if (player.isSecondaryUseActive()) {
                if (!level.isClientSide) {
                    stack.set(PLACES, new Places(Optional.of(GlobalPos.of(level.dimension(), player.blockPosition())), Optional.empty()));
                    player.displayClientMessage(Component.translatable(getDescriptionId() + ".wrote").withStyle(ChatFormatting.AQUA), true);
                    level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, 1, 1.2F);
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (stack.getOrDefault(PLACES, Places.NONE).home().isEmpty()) {
                if (!level.isClientSide) player.displayClientMessage(Component.translatable(getDescriptionId() + ".blank"), true);
                return InteractionResultHolder.fail(stack);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity user) {
            return 40;
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.BOW;
        }

        @Override
        public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
            if (!(level instanceof ServerLevel server)) return;
            double turn = left * 0.45;
            server.sendParticles(ParticleTypes.ENCHANT, user.getX() + Math.cos(turn) * 0.9, user.getY() + (40 - left) * 0.05, user.getZ() + Math.sin(turn) * 0.9, 3, 0.05, 0.1, 0.05, 0);
            if (left % 10 == 0) server.playSound(null, user.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8F, 1.6F - left * 0.02F);
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
            if (!(user instanceof ServerPlayer player)) return stack;
            var places = stack.getOrDefault(PLACES, Places.NONE);
            var home = places.home().orElse(null);
            if (home == null) return stack;
            var here = GlobalPos.of(level.dimension(), player.blockPosition());
            boolean athome = home.dimension().equals(here.dimension()) && home.pos().distSqr(here.pos()) < 48 * 48;
            var to = athome ? places.away().orElse(null) : home;
            if (to == null) {
                player.displayClientMessage(Component.translatable(getDescriptionId() + ".here"), true);
                return stack;
            }
            if (!travel(player, to)) {
                player.displayClientMessage(Component.translatable(getDescriptionId() + ".lost"), true);
                return stack;
            }
            stack.set(PLACES, new Places(places.home(), athome ? Optional.empty() : Optional.of(here)));
            player.getCooldowns().addCooldown(this, QUILL_REST);
            return stack;
        }
    }

    /** Takes {@code player} to {@code to}, or as near above it as there is room. Returns whether it could. */
    static boolean travel(ServerPlayer player, GlobalPos to) {
        var level = player.server.getLevel(to.dimension());
        if (level == null) return false;
        level.getChunk(to.pos());
        var pos = to.pos().mutable();
        var size = player.getDimensions(player.getPose());
        for (int k = 0; k < 24 && !level.noCollision(size.makeBoundingBox(Vec3.atBottomCenterOf(pos)).deflate(0.05)); k++) pos.move(0, 1, 0);
        if (!level.noCollision(size.makeBoundingBox(Vec3.atBottomCenterOf(pos)).deflate(0.05))) return false;
        player.stopRiding();
        player.serverLevel().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1, player.getZ(), 60, 0.4, 0.8, 0.4, 0.4);
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        level.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.4F);
        return true;
    }

    /** With a drop of it the world forgets whoever wears it, until they strike somebody. */
    private static final class BlankInk extends Told {
        BlankInk(Properties properties) {
            super(properties, 2);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (faded(player, stack)) return InteractionResultHolder.fail(stack);
            if (player instanceof ServerPlayer server) {
                erase(server);
                player.getCooldowns().addCooldown(this, INK_REST);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    static void erase(ServerPlayer player) {
        var level = player.serverLevel();
        NOBODY.put(player.getUUID(), level.getGameTime() + FORGOTTEN);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, FORGOTTEN, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, FORGOTTEN, 1, false, false, true));
        for (var mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(64), mob -> mob.getTarget() == player)) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            mob.getNavigation().stop();
        }
        if (level.dimension() == Level.OVERWORLD) Settlements.get(level).all().stream().filter(village -> village.center.closerThan(player.blockPosition(), village.radius() + 64))
                .forEach(village -> NpcLaw.forget(level, player, village.center));
        level.sendParticles(ParticleTypes.WHITE_ASH, player.getX(), player.getY() + 1, player.getZ(), 120, 0.5, 0.9, 0.5, 0.05);
        level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1, 0.7F);
        player.displayClientMessage(Component.translatable("item.medievalrpg.blank_ink.used").withStyle(ChatFormatting.WHITE), true);
    }

    public static boolean nobody(Player player) {
        return NOBODY.getOrDefault(player.getUUID(), Long.MIN_VALUE) > player.level().getGameTime();
    }

    /** Whoever carries half of the old crown does not die the first time. */
    private static void holdBack(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !player.getInventory().contains(stack -> stack.is(CROWN.get()) && theirs(player, stack))) return;
        long now = player.server.overworld().getGameTime();
        if (kept(player).getLong(CROWN_READY) > now) return;
        event.setCanceled(true);
        kept(player).putLong(CROWN_READY, now + CROWN_REST);
        player.getCooldowns().addCooldown(CROWN.get(), CROWN_REST);
        player.setHealth(player.getMaxHealth() * 0.6F);
        player.clearFire();
        for (var effect : List.copyOf(player.getActiveEffects())) if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) player.removeEffect(effect.getEffect());
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 3));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 1));
        var level = player.serverLevel();
        for (var mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(6), mob -> mob.getTarget() == player)) mob.knockback(1.6, player.getX() - mob.getX(), player.getZ() - mob.getZ());
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1, player.getZ(), 80, 0.4, 0.8, 0.4, 0.5);
        level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1, 1.6F);
        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8F, 0.8F);
        player.displayClientMessage(Component.translatable("item.medievalrpg.half_crown.used").withStyle(ChatFormatting.GOLD), true);
    }

    private static void rest(Player player) {
        if (!(player instanceof ServerPlayer server)) return;
        long left = kept(player).getLong(CROWN_READY) - server.server.overworld().getGameTime();
        if (left > 0) player.getCooldowns().addCooldown(CROWN.get(), (int) Math.min(left, CROWN_REST));
    }

    public static void register(IEventBus bus, IEventBus game) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(figure(), Figure.attributes().build());
            event.put(blot(), Blot.attributes().build());
        });
        game.addListener(EventPriority.HIGHEST, StoryThings::holdBack);
        game.addListener((LivingChangeTargetEvent event) -> {
            if (event.getNewAboutToBeSetTarget() instanceof Player player && nobody(player)) event.setCanceled(true);
        });
        game.addListener((LivingIncomingDamageEvent event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer player && event.getEntity() != player && nobody(player)) {
                NOBODY.remove(player.getUUID());
                player.removeEffect(MobEffects.INVISIBILITY);
            }
        });
        game.addListener((ServerStoppedEvent event) -> NOBODY.clear());
        // Coming back to life does not make the crown ready, nor hides that it is not.
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) -> rest(event.getEntity()));
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> rest(event.getEntity()));
        game.addListener(EventPriority.LOWEST, Story::onKill);
        game.addListener(Story::onPlayerTick);
        game.addListener(Story::onLogin);
        game.addListener(Story::onLogout);
        game.addListener(Story::onStopped);
        Margin.register(game);
    }
}
