package rpg.medievalrpg.sea;

import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public final class Pirates {
    private Pirates() {}

    static final class Crew {
        float wheel(Ship ship) { return 0; }
        void hurt(Ship ship, @Nullable Entity by) {}
        void founders(Ship ship) {}
        boolean beaten() { return false; }
    }
}
