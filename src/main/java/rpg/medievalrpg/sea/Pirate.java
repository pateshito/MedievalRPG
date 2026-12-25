package rpg.medievalrpg.sea;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

public class Pirate extends Monster {
    public Pirate(EntityType<? extends Pirate> type, Level level) {
        super(type, level);
    }
}
