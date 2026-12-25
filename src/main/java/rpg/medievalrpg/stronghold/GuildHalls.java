package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.GuildCatalog;
import rpg.medievalrpg.npc.NpcGuilds;
import rpg.medievalrpg.player.Milestones;

import java.util.List;
import java.util.Locale;

/**
 * The halls of the four guilds, scattered over the world, each with a dungeon under it ({@link HallPlans}). Each of its three
 * rooms gives a seal to everybody who wins it, and does so again after half an hour. With {@link #SEALS} of them the altar at the
 * bottom calls the founder of the guild ({@link LordKind#founder}), who leaves a key of the vault to all those who were there.
 */
public final class GuildHalls {
    /** The seals the altar takes to call the founder. */
    public static final int SEALS = 3;
    /** The good name that beating a founder gives in every guild of theirs one belongs to. */
    static final int GLORY = 30;
    static final String PLAN = "guild_";

    /** The guilds of {@link GuildCatalog}, by the name of their theme there. */
    public enum Guild implements StringRepresentable {
        ADVENTURERS(""), MERCHANTS(GuildCatalog.MERCHANTS), SMITHS(GuildCatalog.SMITHS), MAGES(GuildCatalog.MAGES);

        public final String theme;

        Guild(String theme) {
            this.theme = theme;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The key of the plan of its halls. */
        public String plan() {
            return PLAN + getSerializedName();
        }

        public static Guild of(String theme) {
            for (var guild : values()) if (guild.theme.equals(theme)) return guild;
            return ADVENTURERS;
        }
    }

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredItem<Item> SEAL = ITEMS.registerItem("guild_seal", Told::new, new Item.Properties().rarity(Rarity.UNCOMMON));
    private static final DeferredItem<Item> KEY = ITEMS.registerItem("founder_key", Told::new, new Item.Properties().rarity(Rarity.RARE).fireResistant());
    private static final DeferredBlock<FounderAltarBlock> ALTAR = BLOCKS.registerBlock("founder_altar", FounderAltarBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1, 3_600_000).lightLevel(state -> 9).noLootTable());
    private static final DeferredItem<net.minecraft.world.item.BlockItem> ALTAR_ITEM = ITEMS.registerSimpleBlockItem("founder_altar", ALTAR);

    /** An item that tells what it is for. */
    private static final class Told extends Item {
        Told(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        }
    }

    private GuildHalls() {}

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    public static List<Item> items() {
        return List.of(SEAL.get(), KEY.get(), ALTAR_ITEM.get());
    }

    public static Item seal() {
        return SEAL.get();
    }

    public static Item key() {
        return KEY.get();
    }

    static BlockState altar(Guild guild) {
        return !ALTAR.isBound() ? net.minecraft.world.level.block.Blocks.LODESTONE.defaultBlockState() : ALTAR.get().defaultBlockState().setValue(FounderAltarBlock.GUILD, guild);
    }

    /** Whose hall stands at {@code pos}, or null. */
    @Nullable
    public static Guild at(ServerLevel level, BlockPos pos) {
        if (!level.structureManager().hasAnyStructureAt(pos)) return null;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var start : level.structureManager().startsForStructure(new ChunkPos(pos), structure -> structures.wrapAsHolder(structure).is(StrongholdStructure.TAG))) {
            if (start.getBoundingBox().isInside(pos) && start.getStructure() instanceof StrongholdStructure hall && hall.kind() == StrongholdStructure.Kind.HALL) return hall.guild();
        }
        return null;
    }

    /** The board of a hall tells what lies below. Returns whether there is a hall here. */
    public static boolean explain(ServerPlayer player, BlockPos pos) {
        var guild = at(player.serverLevel(), pos);
        if (guild == null) return false;
        player.sendSystemMessage(Component.translatable("stronghold.medievalrpg." + guild.plan()).withStyle(ChatFormatting.GOLD));
        for (int line = 1; line <= 3; line++) player.sendSystemMessage(Component.translatable("guild_hall.medievalrpg.board." + line, SEALS, Strongholds.lord(LordKind.of(guild)).getDescription()));
        return true;
    }

    /** Tells {@code player} where the nearest hall of the guild of {@code theme} stands. */
    public static void direct(ServerPlayer player, String theme) {
        Foes.pointToHall(player, Guild.of(theme));
    }

    /** The founder comes if {@code player} brings the seals and nobody has called them yet. */
    static void call(ServerPlayer player, BlockPos pos, Guild guild) {
        var level = player.serverLevel();
        var kind = LordKind.of(guild);
        if (!level.getEntitiesOfClass(Lord.class, new AABB(pos).inflate(40), lord -> lord.isAlive() && lord.kind() == kind).isEmpty()) {
            tell(player, Component.translatable("guild_hall.medievalrpg.awake"));
            return;
        }
        int has = player.getInventory().countItem(SEAL.get());
        if (!player.hasInfiniteMaterials()) {
            if (has < SEALS) {
                tell(player, Component.translatable("guild_hall.medievalrpg.seals", SEALS, has));
                return;
            }
            player.getInventory().clearOrCountMatchingItems(stack -> stack.is(SEAL.get()), SEALS, player.inventoryMenu.getCraftSlots());
        }
        var founder = Strongholds.lord(kind).create(level);
        if (founder == null) return;
        founder.moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, player.getYRot() + 180, 0);
        founder.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.TRIGGERED, null);
        founder.nameAfter(level.getRandom());
        founder.station(pos.above(), 16);
        level.addFreshEntity(founder);
        level.sendParticles(ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 120, 1.2, 1.2, 1.2, 0.05);
        level.playSound(null, pos, SoundEvents.TRIAL_SPAWNER_OMINOUS_ACTIVATE, SoundSource.BLOCKS, 3, 0.6F);
        level.playSound(null, pos, rpg.medievalrpg.sound.ModSounds.BOSS_APPEAR.get(), SoundSource.HOSTILE, 3, 1);
    }

    private static void tell(ServerPlayer player, Component what) {
        player.displayClientMessage(what, true);
    }

    /** The founder has been beaten in front of {@code player}: a key of the vault, and fame in the guild. */
    static void beaten(ServerPlayer player, Guild guild) {
        var key = new ItemStack(KEY.get());
        if (!player.getInventory().add(key)) player.drop(key, false);
        player.sendSystemMessage(Component.translatable("guild_hall.medievalrpg.beaten").withStyle(ChatFormatting.GOLD));
        if (NpcGuilds.glory(player, guild.theme, GLORY)) player.sendSystemMessage(Component.translatable("guild_hall.medievalrpg.glory", GLORY).withStyle(ChatFormatting.GREEN));
        Milestones.grant(player, "beat_founder");
        rpg.medievalrpg.story.Story.beaten(player, guild);
    }
}
