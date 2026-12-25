package rpg.medievalrpg.manual;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import rpg.medievalrpg.npc.NpcGuilds;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.robot.Gnomes;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The adventurer's manual: every character gets one, once, and it keeps the list of first steps. The steps give
 * nothing; they only show what there is to do.
 */
public final class Manual {
    /** Whether the player has been given the book, and the steps already done. */
    public record State(boolean given, Set<FirstStep> done) {
        public static final State EMPTY = new State(false, Set.of());
        public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.fieldOf("given").forGetter(State::given),
                FirstStep.CODEC.listOf().<Set<FirstStep>>xmap(Set::copyOf, List::copyOf).fieldOf("done").forGetter(State::done)
        ).apply(instance, State::new));

        public State {
            done = Set.copyOf(done);
        }

        /** How many of {@code steps} are done. */
        public int count(List<FirstStep> steps) {
            return (int) steps.stream().filter(done::contains).count();
        }
    }

    private Manual() {}

    public static void register(IEventBus bus) {
        bus.addListener((AnvilRepairEvent event) -> {
            // An anvil also gives names and enchantments.
            if (event.getEntity() instanceof ServerPlayer player && event.getOutput().getDamageValue() < event.getLeft().getDamageValue()) {
                done(player, FirstStep.REPAIR);
            }
        });
    }

    /** Gives the book to whoever has a character and never had one: new ones, and those from before there was a book. */
    public static void onLogin(ServerPlayer player) {
        var state = player.getData(ModAttachments.MANUAL);
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        if (state.given() || profile.character().isEmpty()) return;
        // What an old character has clearly done already is not asked of it again.
        var done = EnumSet.noneOf(FirstStep.class);
        done.addAll(state.done());
        if (profile.progression().filter(progression -> !progression.invested().isEmpty()).isPresent()) done.add(FirstStep.ATTRIBUTE);
        if (!player.getData(ModAttachments.SKILLS).unlocked().isEmpty()) done.add(FirstStep.SKILL);
        if (NpcGuilds.bestRank(player) >= 0) done.add(FirstStep.GUILD);
        player.setData(ModAttachments.MANUAL, new State(true, done));
        player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.manual()));
        player.sendSystemMessage(Component.translatable("manual.medievalrpg.received", Component.keybind("key.use")).withStyle(ChatFormatting.GOLD));
    }

    /** Ticks {@code step} the first time {@code player} does it. */
    public static void done(ServerPlayer player, FirstStep step) {
        var state = player.getData(ModAttachments.MANUAL);
        var steps = FirstStep.of(Gnomes.is(player));
        if (player instanceof FakePlayer || state.done().contains(step) || !steps.contains(step)) return;
        var done = EnumSet.of(step);
        done.addAll(state.done());
        var next = new State(state.given(), done);
        player.setData(ModAttachments.MANUAL, next);
        int count = next.count(steps);
        player.sendSystemMessage(Component.translatable("manual.medievalrpg.step_done", Component.translatable(step.translationKey()),
                count, steps.size()).withStyle(ChatFormatting.GOLD));
        if (count == steps.size()) player.sendSystemMessage(Component.translatable("manual.medievalrpg.all_done").withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
        rpg.medievalrpg.story.Story.lesson(player, step);
    }
}
