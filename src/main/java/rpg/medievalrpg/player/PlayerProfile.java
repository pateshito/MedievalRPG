package rpg.medievalrpg.player;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtOps;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.ProgressionState;

import java.util.Optional;
import java.util.OptionalLong;

public final class PlayerProfile {
    public static final int SCHEMA_VERSION = 1;
    private static final String VERSION_KEY = "schema_version";
    private static final String FIRST_LOGIN_KEY = "first_login_epoch_millis";

    public static final IAttachmentSerializer<Tag, PlayerProfile> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public PlayerProfile read(IAttachmentHolder holder, Tag tag, HolderLookup.Provider provider) {
            return new PlayerProfile(tag.copy());
        }

        @Override
        public Tag write(PlayerProfile profile, HolderLookup.Provider provider) {
            return profile.data.copy();
        }
    };

    private static final String CHARACTER_KEY = "character";
    private static final String PROGRESSION_KEY = "progression";
    private final Tag data;
    private final Optional<ProgressionState> progression;

    private PlayerProfile(Tag data) {
        this.data = data;
        if (firstLoginEpochMillis().isEmpty()) {
            this.progression = Optional.empty();
        } else {
            var value = ((CompoundTag) data).get(PROGRESSION_KEY);
            this.progression = value == null ? Optional.of(ProgressionState.INITIAL)
                    : ProgressionState.CODEC.parse(NbtOps.INSTANCE, value).result();
        }
    }

    public static PlayerProfile create(long firstLoginEpochMillis) {
        CompoundTag data = new CompoundTag();
        data.putInt(VERSION_KEY, SCHEMA_VERSION);
        data.putLong(FIRST_LOGIN_KEY, firstLoginEpochMillis);
        return new PlayerProfile(data);
    }

    public Optional<ProgressionState> progression() {
        return progression;
    }

    public PlayerProfile withProgression(ProgressionState state) {
        if (progression.isEmpty()) {
            throw new IllegalStateException("Cannot update an invalid player profile");
        }
        var updated = ((CompoundTag) data).copy();
        updated.put(PROGRESSION_KEY, ProgressionState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow());
        return new PlayerProfile(updated);
    }

    public Optional<CharacterIdentity> character() {
        if (firstLoginEpochMillis().isEmpty()) {
            return Optional.empty();
        }
        var value = ((CompoundTag) data).get(CHARACTER_KEY);
        return value == null ? Optional.empty() : CharacterIdentity.CODEC.parse(NbtOps.INSTANCE, value).result();
    }

    public boolean canCreateCharacter() {
        return firstLoginEpochMillis().isPresent() && !((CompoundTag) data).contains(CHARACTER_KEY);
    }

    public Optional<PlayerProfile> createCharacter(CharacterIdentity identity) {
        if (!canCreateCharacter()) {
            return Optional.empty();
        }
        return CharacterIdentity.CODEC.encodeStart(NbtOps.INSTANCE, identity).result().map(encoded -> {
            var updated = ((CompoundTag) data).copy();
            updated.put(CHARACTER_KEY, encoded);
            return new PlayerProfile(updated);
        });
    }

    /** The same player with a character that has changed in something but is still the same. */
    public PlayerProfile withCharacter(CharacterIdentity identity) {
        if (character().isEmpty()) throw new IllegalStateException("There is no character to change");
        var updated = ((CompoundTag) data).copy();
        updated.put(CHARACTER_KEY, CharacterIdentity.CODEC.encodeStart(NbtOps.INSTANCE, identity).getOrThrow());
        return new PlayerProfile(updated);
    }

    public OptionalLong firstLoginEpochMillis() {
        if (data instanceof CompoundTag tag && tag.contains(VERSION_KEY, Tag.TAG_INT)
                && tag.getInt(VERSION_KEY) == SCHEMA_VERSION && tag.contains(FIRST_LOGIN_KEY, Tag.TAG_LONG)) {
            long timestamp = tag.getLong(FIRST_LOGIN_KEY);
            if (timestamp > 0) {
                return OptionalLong.of(timestamp);
            }
        }
        return OptionalLong.empty();
    }
}
