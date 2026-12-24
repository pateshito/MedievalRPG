package rpg.medievalrpg.robot;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProfileSnapshot;

/** The rider presses or lets go of the button of an arm, looks through the eyes of the robot, or chooses a specialty. Everything else travels with the entity or its panel. */
public final class RobotPackets {
    private RobotPackets() {}

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToServer(Eyes.TYPE, Eyes.CODEC, (packet, context) -> {
            if (context.player().getVehicle() instanceof SteamRobot robot && robot.getControllingPassenger() == context.player()) robot.lookThrough(packet.robot());
        }).playToServer(Arm.TYPE, Arm.CODEC, (packet, context) -> {
            if (context.player().getVehicle() instanceof SteamRobot robot && robot.getControllingPassenger() == context.player()) {
                robot.hold(packet.left() ? RobotSlot.LEFT_ARM : RobotSlot.RIGHT_ARM, packet.held());
            }
        }).playToServer(Choose.TYPE, Choose.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer gnome) Specialty.choose(gnome, packet.specialty());
        });
    }

    /** An engineer takes {@code specialty}. */
    public record Choose(Specialty specialty) implements CustomPacketPayload {
        static final Type<Choose> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "choose_specialty"));
        static final StreamCodec<ByteBuf, Choose> CODEC = ByteBufCodecs.fromCodec(Specialty.CODEC).map(Choose::new, Choose::specialty);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    /** Whether to look from the eyes of the robot instead of those of the rider. */
    public record Eyes(boolean robot) implements CustomPacketPayload {
        static final Type<Eyes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "robot_eyes"));
        static final StreamCodec<ByteBuf, Eyes> CODEC = ByteBufCodecs.BOOL.map(Eyes::new, Eyes::robot);

        @Override
        public Type<Eyes> type() {
            return TYPE;
        }
    }

    public record Arm(boolean left, boolean held) implements CustomPacketPayload {
        static final Type<Arm> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "robot_arm"));
        static final StreamCodec<ByteBuf, Arm> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Arm::left,
                ByteBufCodecs.BOOL, Arm::held, Arm::new);

        @Override
        public Type<Arm> type() {
            return TYPE;
        }
    }
}
