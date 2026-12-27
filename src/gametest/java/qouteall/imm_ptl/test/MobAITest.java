package qouteall.imm_ptl.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import io.netty.channel.embedded.EmbeddedChannel;
import com.mojang.authlib.GameProfile;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;

import java.util.UUID;

// TEMPORARY test of cross-portal mob AI.
public class MobAITest {
    private static final int Y = 100;
    private static final int FAR = 208;
    
    static void room(ServerLevel level, int x0, int z0, int length, int width) {
        for (int cx = (x0 - 16) >> 4; cx <= (x0 + length + 16) >> 4; cx++) {
            for (int cz = (z0 - 16) >> 4; cz <= (z0 + width + 16) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        for (int x = -1; x <= length; x++) {
            for (int z = -1; z <= width; z++) {
                for (int y = -1; y <= 5; y++) {
                    boolean shell = x == -1 || x == length || z == -1 || z == width || y == -1 || y == 5;
                    level.setBlock(new BlockPos(x0 + x, Y + y, z0 + z),
                        (shell ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                }
            }
        }
    }
    
    static Portal portal(
        ServerLevel level, Vec3 origin, ServerLevel destLevel, Vec3 dest, Vec3 axisW
    ) {
        Portal portal = Portal.ENTITY_TYPE.create(level, EntitySpawnReason.COMMAND);
        portal.setOriginPos(origin);
        portal.setDestinationDimension(destLevel.dimension());
        portal.setDestination(dest);
        portal.setOrientationAndSize(axisW, new Vec3(0, 1, 0), 3, 3);
        level.addFreshEntity(portal);
        return portal;
    }
    
    @SuppressWarnings("unchecked")
    static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, double x, double z) {
        T mob = type.create(level, EntitySpawnReason.COMMAND);
        mob.snapTo(x, Y, z, -90, 0);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        return mob;
    }
    
    static LivingEntity find(GameTestHelper helper, UUID id) {
        for (ServerLevel level : helper.getLevel().getServer().getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }
    
    static String describe(LivingEntity e) {
        if (e == null) return "gone";
        return e.getType().toShortString() + " " + e.level().dimension().identifier().getPath() +
            " " + String.format("(%.1f, %.1f, %.1f) hp=%.1f", e.getX(), e.getY(), e.getZ(), e.getHealth()) +
            (e instanceof Mob m ? " target=" + (m.getTarget() == null ? m.getTargetUnchecked() : m.getTarget()) : "");
    }
    
    private static void log(GameTestHelper helper, String name, Runnable setup, java.util.function.Supplier<String> state) {
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 20) setup.run();
            if (tick[0] > 20 && tick[0] % 40 == 0) System.out.println("[MOBAI] " + name + " t=" + tick[0] + " " + state.get());
        });
    }
    
    static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }
    
    // zombie -> golem in another place of the same dimension
    @GameTest(maxTicks = 500)
    public void sameDimension(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int x = 1000, z = 1000;
        LivingEntity[] mobs = new LivingEntity[2];
        room(level, x, z, 14, 7);
        room(level, x + FAR - 8, z, 18, 7);
        log(helper, "sameDimension", () -> {
            portal(level, new Vec3(x + 10, Y + 1.5, z + 3.5), level, new Vec3(x + FAR - 6, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            Mob golem = spawn(level, EntityType.IRON_GOLEM, x + FAR, z + 3.5);
            golem.setNoAi(true);
            mobs[1] = golem;
            mobs[0] = spawn(level, EntityType.ZOMBIE, x + 3, z + 3.5);
        }, () -> describe(find(helper, mobs[0].getUUID())) + " | " + describe(mobs[1]));
        helper.succeedWhen(() -> {
            check(helper, mobs[1] != null && mobs[1].getHealth() < mobs[1].getMaxHealth(), "golem not hurt");
            check(helper, find(helper, mobs[0].getUUID()).getX() > x + 100, "zombie did not cross");
        });
    }
    
    // zombie in the overworld -> villager in the nether
    @GameTest(maxTicks = 500)
    public void crossDimension(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 1100;
        LivingEntity[] mobs = new LivingEntity[2];
        room(level, x, z, 14, 7);
        room(nether, x, z, 18, 7);
        log(helper, "crossDimension", () -> {
            portal(level, new Vec3(x + 10, Y + 1.5, z + 3.5), nether, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            Mob villager = spawn(nether, EntityType.VILLAGER, x + 8, z + 3.5);
            villager.setNoAi(true);
            mobs[1] = villager;
            mobs[0] = spawn(level, EntityType.ZOMBIE, x + 3, z + 3.5);
        }, () -> describe(find(helper, mobs[0].getUUID())) + " | " + describe(find(helper, mobs[1].getUUID())));
        helper.succeedWhen(() -> {
            check(helper, mobs[1] != null, "not set up");
            LivingEntity villager = find(helper, mobs[1].getUUID());
            check(helper, villager == null || villager.getHealth() < villager.getMaxHealth(), "villager not hurt");
        });
    }
    
    // skeleton shoots a golem through the portal
    @GameTest(maxTicks = 500)
    public void skeletonShoots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 1200;
        LivingEntity[] mobs = new LivingEntity[2];
        room(level, x, z, 14, 7);
        room(nether, x, z, 18, 7);
        log(helper, "skeletonShoots", () -> {
            portal(level, new Vec3(x + 8, Y + 1.5, z + 3.5), nether, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            Mob golem = spawn(nether, EntityType.IRON_GOLEM, x + 8, z + 3.5);
            golem.setNoAi(true);
            mobs[1] = golem;
            Mob skeleton = spawn(level, EntityType.SKELETON, x + 2, z + 3.5);
            skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            mobs[0] = skeleton;
        }, () -> describe(find(helper, mobs[0].getUUID())) + " | " + describe(find(helper, mobs[1].getUUID())));
        helper.succeedWhen(() -> {
            check(helper, mobs[1] != null && find(helper, mobs[1].getUUID()).getHealth() < mobs[1].getMaxHealth(), "golem not hit");
            check(helper, mobs[0].level() == level && !mobs[0].isRemoved(), "skeleton crossed instead of shooting");
        });
    }
    
    // wolf -> skeleton in the nether
    @GameTest(maxTicks = 500)
    public void wolfHuntsSkeleton(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 1300;
        LivingEntity[] mobs = new LivingEntity[2];
        room(level, x, z, 14, 7);
        room(nether, x, z, 18, 7);
        log(helper, "wolf", () -> {
            portal(level, new Vec3(x + 8, Y + 1.5, z + 3.5), nether, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            Mob skeleton = spawn(nether, EntityType.SKELETON, x + 8, z + 3.5);
            skeleton.setNoAi(true);
            mobs[1] = skeleton;
            mobs[0] = spawn(level, EntityType.WOLF, x + 2, z + 3.5);
        }, () -> describe(find(helper, mobs[0].getUUID())) + " | " + describe(find(helper, mobs[1].getUUID())));
        helper.succeedWhen(() -> {
            check(helper, mobs[1] != null, "not set up");
            LivingEntity skeleton = find(helper, mobs[1].getUUID());
            check(helper, skeleton == null || skeleton.getHealth() < skeleton.getMaxHealth(), "skeleton not hurt");
        });
    }
    
    // the golem is visible directly, but the portal is much shorter
    @GameTest(maxTicks = 500)
    public void shortcut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int x = 1000, z = 1400;
        LivingEntity[] mobs = new LivingEntity[2];
        boolean[] used = {false};
        room(level, x, z, 40, 9);
        log(helper, "shortcut", () -> {
            portal(level, new Vec3(x + 8, Y + 1.5, z + 7), level, new Vec3(x + 30, Y + 1.5, z + 1), new Vec3(-1, 0, 0));
            Mob golem = spawn(level, EntityType.IRON_GOLEM, x + 32, z + 3);
            golem.setNoAi(true);
            mobs[1] = golem;
            mobs[0] = spawn(level, EntityType.ZOMBIE, x + 2, z + 3);
        }, () -> describe(mobs[0]) + " | " + describe(mobs[1]));
        double[] lastX = {Double.NaN};
        helper.onEachTick(() -> {
            if (mobs[0] != null) {
                if (mobs[0].getX() - lastX[0] > 10) used[0] = true;
                lastX[0] = mobs[0].getX();
            }
        });
        helper.succeedWhen(() -> {
            check(helper, mobs[1] != null && mobs[1].getHealth() < mobs[1].getMaxHealth(), "golem not hurt");
            check(helper, used[0], "zombie walked instead of using the portal");
        });
    }
    
    static ServerPlayer survivalPlayer(ServerLevel level, double x, double z) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "mobai-player"), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public GameType gameMode() {
                return GameType.SURVIVAL;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(x, Y, z, 0, 0);
        return player;
    }
    
    // a chaser follows the player that walks through a portal
    @GameTest(maxTicks = 500)
    public void followPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 1500;
        Object[] objects = new Object[3];
        room(level, x, z, 20, 7);
        room(nether, x, z, 30, 7);
        for (int wz = 0; wz <= 4; wz++) {
            for (int wy = 0; wy <= 4; wy++) {
                nether.setBlock(new BlockPos(x + 6, Y + wy, z + wz), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        int[] tick = {0};
        log(helper, "followPlayer", () -> {
            objects[2] = portal(level, new Vec3(x + 14, Y + 1.5, z + 3.5), nether, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            ServerPlayer player = survivalPlayer(level, x + 12, z + 3.5);
            objects[1] = player;
            Mob zombie = spawn(level, EntityType.ZOMBIE, x + 2, z + 3.5);
            zombie.setTarget(player);
            objects[0] = zombie;
        }, () -> describe(find(helper, ((Mob) objects[0]).getUUID())) + " | " + describe((ServerPlayer) objects[1]));
        helper.onEachTick(() -> {
            if (++tick[0] == 50) {
                ServerPlayer player = (ServerPlayer) objects[1];
                qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI.onPlayerGoingThroughPortal(player, (Portal) objects[2]);
                ServerTeleportationManager.of(level.getServer()).forceTeleportPlayer(player, Level.NETHER, new Vec3(x + 12, Y + 1.62, z + 1.5));
            }
        });
        helper.succeedWhen(() -> {
            check(helper, tick[0] > 55, "waiting");
            ServerPlayer player = (ServerPlayer) objects[1];
            LivingEntity zombie = find(helper, ((Mob) objects[0]).getUUID());
            check(helper, player.level() == nether, "player did not move");
            check(helper, zombie != null && zombie.level() == nether && zombie.getX() > x + 8, "zombie did not follow past the wall");
            check(helper, ((Mob) zombie).getTarget() == player, "zombie lost the player");
            level.getServer().getPlayerList().remove(player);
        });
    }
    
    // a creeper must walk through before swelling
    @GameTest(maxTicks = 500)
    public void creeper(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 1600;
        Object[] objects = new Object[2];
        room(level, x, z, 14, 7);
        room(nether, x, z, 18, 7);
        log(helper, "creeper", () -> {
            portal(level, new Vec3(x + 8, Y + 1.5, z + 3.5), nether, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            objects[1] = survivalPlayer(nether, x + 6, z + 3.5);
            objects[0] = spawn(level, EntityType.CREEPER, x + 3, z + 3.5);
        }, () -> describe(find(helper, ((Mob) objects[0]).getUUID())) + " | " + describe((ServerPlayer) objects[1]));
        helper.onEachTick(() -> {
            if (objects[0] instanceof net.minecraft.world.entity.monster.Creeper c && !c.isRemoved() && c.level() == level && c.getSwellDir() > 0) {
                helper.fail("creeper swelled before crossing");
            }
        });
        helper.succeedWhen(() -> {
            check(helper, objects[0] != null, "not set up");
            LivingEntity creeper = find(helper, ((Mob) objects[0]).getUUID());
            check(helper, creeper != null && creeper.level() == nether &&
                ((net.minecraft.world.entity.monster.Creeper) creeper).getSwellDir() > 0, "creeper not swelling in the nether");
            level.getServer().getPlayerList().remove((ServerPlayer) objects[1]);
        });
    }
    
    // a brain mob crosses to reach a player
    @GameTest(maxTicks = 500)
    public void piglinBrute(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 1700;
        Object[] objects = new Object[2];
        room(level, x, z, 18, 7);
        room(nether, x, z, 14, 7);
        log(helper, "brute", () -> {
            portal(nether, new Vec3(x + 8, Y + 1.5, z + 3.5), level, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            objects[1] = survivalPlayer(level, x + 7, z + 3.5);
            objects[0] = spawn(nether, EntityType.PIGLIN_BRUTE, x + 3, z + 3.5);
            ((net.minecraft.world.entity.monster.piglin.PiglinBrute) objects[0]).setImmuneToZombification(true);
        }, () -> describe(find(helper, ((Mob) objects[0]).getUUID())) + " | " + describe((ServerPlayer) objects[1]));
        helper.succeedWhen(() -> {
            check(helper, objects[0] != null, "not set up");
            LivingEntity brute = find(helper, ((Mob) objects[0]).getUUID());
            check(helper, brute != null && brute.level() == level, "brute did not cross");
            level.getServer().getPlayerList().remove((ServerPlayer) objects[1]);
        });
    }

    private static void frame(ServerLevel level, int x, int z) {
        for (int fz = 1; fz <= 4; fz++) {
            for (int fy = 0; fy <= 4; fy++) {
                boolean edge = fz == 1 || fz == 4 || fy == 0 || fy == 4;
                if (edge) level.setBlock(new BlockPos(x, Y + fy, z + fz), Blocks.OBSIDIAN.defaultBlockState(), 2);
            }
        }
    }
    
    private void framedChase(GameTestHelper helper, int z, EntityType<? extends Mob> type) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000;
        LivingEntity[] mobs = new LivingEntity[2];
        room(level, x, z, 16, 7);
        room(nether, x, z, 18, 7);
        frame(level, x + 10, z);
        frame(nether, x + 2, z);
        log(helper, "framed " + type.toShortString(), () -> {
            Portal p = portal(level, new Vec3(x + 10.5, Y + 2.5, z + 3), nether, new Vec3(x + 2.5, Y + 2.5, z + 3), new Vec3(0, 0, 1));
            p.setOrientationAndSize(new Vec3(0, 0, 1), new Vec3(0, 1, 0), 2, 3);
            Mob golem = spawn(nether, EntityType.IRON_GOLEM, x + 9, z + 3);
            golem.setNoAi(true);
            mobs[1] = golem;
            mobs[0] = spawn(level, type, x + 3, z + 1.5);
        }, () -> describe(find(helper, mobs[0].getUUID())) + " | " + describe(find(helper, mobs[1].getUUID())));
        helper.succeedWhen(() -> {
            check(helper, mobs[1] != null, "not set up");
            check(helper, find(helper, mobs[1].getUUID()).getHealth() < mobs[1].getMaxHealth(), "golem not hurt");
        });
    }
    
    @GameTest(maxTicks = 500)
    public void framedZombie(GameTestHelper helper) {
        framedChase(helper, 1800, EntityType.ZOMBIE);
    }
    
    @GameTest(maxTicks = 500)
    public void framedSpider(GameTestHelper helper) {
        framedChase(helper, 1900, EntityType.SPIDER);
    }
    
    // a wolf retaliates against an attacker on the other side
    @GameTest(maxTicks = 500)
    public void retaliate(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        int x = 1000, z = 2000;
        LivingEntity[] mobs = new LivingEntity[2];
        room(level, x, z, 14, 7);
        room(nether, x, z, 18, 7);
        int[] tick = {0};
        log(helper, "retaliate", () -> {
            portal(level, new Vec3(x + 8, Y + 1.5, z + 3.5), nether, new Vec3(x + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1));
            Mob cow = spawn(nether, EntityType.COW, x + 8, z + 3.5);
            cow.setNoAi(true);
            mobs[1] = cow;
            mobs[0] = spawn(level, EntityType.WOLF, x + 2, z + 3.5);
        }, () -> describe(find(helper, mobs[0].getUUID())) + " | " + describe(find(helper, mobs[1].getUUID())));
        helper.onEachTick(() -> {
            if (++tick[0] == 40) {
                mobs[0].hurtServer(level, level.damageSources().mobAttack(mobs[1]), 1);
            }
        });
        helper.succeedWhen(() -> {
            check(helper, tick[0] > 45, "waiting");
            LivingEntity cow = find(helper, mobs[1].getUUID());
            check(helper, cow == null || cow.getHealth() < cow.getMaxHealth(), "cow not hurt");
        });
    }
}
