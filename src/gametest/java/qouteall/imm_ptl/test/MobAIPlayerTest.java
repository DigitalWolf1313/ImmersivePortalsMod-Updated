package qouteall.imm_ptl.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.mob_ai.CrossPortalMobAI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;

import java.util.HashSet;
import java.util.Set;

// TEMPORARY test of cross-portal mob AI around players.
public class MobAIPlayerTest {
    private static final int Y = 100;
    private static final int X = 1000;
    
    /** Moves the player, optionally telling the mobs that the player used the portal. */
    private static void movePlayer(ServerPlayer player, Portal used, ServerLevel to, Vec3 pos) {
        if (used != null) {
            CrossPortalMobAI.onPlayerGoingThroughPortal(player, used);
        }
        ServerTeleportationManager.of(to.getServer()).forceTeleportPlayer(player, to.dimension(), pos);
    }
    
    // A skeleton shoots the player through a portal, then the player appears on the skeleton's side.
    private void skeletonThenArrive(GameTestHelper helper, int z, boolean sameDimension, boolean walks) {
        ServerLevel level = helper.getLevel();
        ServerLevel other = sameDimension ? level : level.getServer().getLevel(Level.NETHER);
        // The other room is behind the skeleton, so its portal faces the skeleton too.
        int bx = sameDimension ? X - 30 : X;
        MobAITest.room(level, X, z, 14, 7);
        MobAITest.room(other, bx, z, 18, 7);
        
        Object[] o = new Object[3];
        Set<Integer> arrows = new HashSet<>();
        int[] tick = {0};
        int[] shots = {0, 0};
        int arrival = 60;
        helper.onEachTick(() -> {
            int t = ++tick[0];
            if (t == 10) {
                Vec3 near = new Vec3(X + 12, Y + 1.5, z + 3.5);
                Vec3 far = new Vec3(bx + 2, Y + 1.5, z + 3.5);
                MobAITest.portal(level, near, other, far, new Vec3(0, 0, 1));
                o[2] = MobAITest.portal(other, far, level, near, new Vec3(0, 0, -1));
                ServerPlayer player = MobAITest.survivalPlayer(other, bx + 6, z + 3.5);
                o[1] = player;
                Mob skeleton = MobAITest.spawn(level, EntityType.SKELETON, X + 3, z + 3.5);
                skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                skeleton.setTarget(player);
                o[0] = skeleton;
            }
            if (t <= 10) return;
            
            Mob skeleton = (Mob) o[0];
            ServerPlayer player = (ServerPlayer) o[1];
            // The arrows must not kill the player before the test ends.
            player.setHealth(player.getMaxHealth());
            
            if (t == arrival) {
                MobAITest.check(helper, shots[0] > 0, "skeleton never shot through the portal");
                // Arriving between the skeleton and the portal makes it back away from the portal,
                // because bow strafing does not look where it goes.
                Vec3 landing = walks ? new Vec3(X + 11, Y, z + 3.5) :
                    new Vec3(Math.min(skeleton.getX() + 3, X + 11), Y, skeleton.getZ());
                movePlayer(player, walks ? (Portal) o[2] : null, level, landing);
                return;
            }
            
            String state = " at t+" + (t - arrival) + ": " + MobAITest.describe(skeleton) +
                " yaw=" + (int) skeleton.getYHeadRot() + " player=" + MobAITest.describe(player) + " alive=" + player.isAlive();
            boolean arrived = t > arrival;
            AABB area = new AABB(X - 1, Y - 1, z - 1, X + 14, Y + 5, z + 7);
            for (AbstractArrow arrow : level.getEntitiesOfClass(AbstractArrow.class, area)) {
                if (!arrows.add(arrow.getId()) || arrow.getOwner() != skeleton) continue;
                if (!arrived) {
                    shots[0]++;
                }
                else if (t > arrival + 3) {
                    shots[1]++;
                    Vec3 aim = player.position().subtract(skeleton.position()).multiply(1, 0, 1).normalize();
                    Vec3 flight = arrow.getDeltaMovement().multiply(1, 0, 1).normalize();
                    MobAITest.check(helper, aim.dot(flight) > 0.85, "arrow flew " + flight + " wanted " + aim + state);
                }
            }
            if (!arrived) return;
            
            MobAITest.check(helper, skeleton.level() == level && !skeleton.isRemoved(), "skeleton left" + state);
            MobAITest.check(helper, skeleton.getTarget() == player, "skeleton lost the player" + state);
            if (t > arrival + 3) {
                Vec3 to = player.position().subtract(skeleton.position()).multiply(1, 0, 1).normalize();
                Vec3 look = Vec3.directionFromRotation(0, skeleton.getYHeadRot());
                MobAITest.check(helper, to.dot(look) > 0.7, "skeleton looks away from the player" + state);
            }
            if (t == arrival + 100) {
                MobAITest.check(helper, shots[1] > 0, "skeleton stopped shooting" + state);
                level.getServer().getPlayerList().remove(player);
                helper.succeed();
            }
        });
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonPlayerWalksThrough(GameTestHelper helper) {
        skeletonThenArrive(helper, 2100, false, true);
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonPlayerTeleports(GameTestHelper helper) {
        skeletonThenArrive(helper, 2200, false, false);
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonPlayerWalksThroughSameDimension(GameTestHelper helper) {
        skeletonThenArrive(helper, 2300, true, true);
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonPlayerTeleportsSameDimension(GameTestHelper helper) {
        skeletonThenArrive(helper, 2400, true, false);
    }
    
    // The skeleton loses sight of the player, who then appears on its side within bow range.
    private void skeletonDoesNotCharge(GameTestHelper helper, int z, boolean sameDimension, boolean walks) {
        ServerLevel level = helper.getLevel();
        ServerLevel own = sameDimension ? level : level.getServer().getLevel(Level.NETHER);
        int bx = sameDimension ? X - 40 : X;
        MobAITest.room(own, X, z, 30, 7);
        MobAITest.room(level, bx, z, 30, 7);
        Object[] o = new Object[3];
        int[] tick = {0};
        int arrival = 80;
        helper.onEachTick(() -> {
            int t = ++tick[0];
            if (t == 10) {
                Vec3 near = new Vec3(X + 24, Y + 1.5, z + 3.5);
                Vec3 far = new Vec3(bx + 2, Y + 1.5, z + 3.5);
                MobAITest.portal(own, near, level, far, new Vec3(0, 0, 1));
                o[2] = MobAITest.portal(level, far, own, near, new Vec3(0, 0, -1));
                ServerPlayer player = MobAITest.survivalPlayer(level, bx + 6, z + 3.5);
                o[1] = player;
                Mob skeleton = MobAITest.spawn(own, EntityType.SKELETON, X + 14, z + 3.5);
                skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                skeleton.setTarget(player);
                o[0] = skeleton;
            }
            if (t <= 10) return;
            
            Mob skeleton = (Mob) o[0];
            ServerPlayer player = (ServerPlayer) o[1];
            player.setHealth(player.getMaxHealth());
            // Behind the portal, the player cannot be seen through it.
            if (t == 55) {
                player.snapTo(bx + 0.5, Y, z + 3.5, 0, 0);
            }
            if (t == arrival) {
                // The player lands inside the room, on whichever side of the skeleton has space.
                double px = skeleton.getX() - 9 > X + 1 ? skeleton.getX() - 9 : skeleton.getX() + 9;
                movePlayer(player, walks ? (Portal) o[2] : null, own, new Vec3(px, Y, skeleton.getZ()));
            }
            if (t > arrival + 1 && t <= arrival + 30) {
                MobAITest.check(helper, skeleton.getNavigation().isDone(),
                    "skeleton charged at t+" + (t - arrival) + ": " + MobAITest.describe(skeleton) +
                        " player=" + MobAITest.describe(player));
            }
            if (t == arrival + 30) {
                MobAITest.check(helper, skeleton.getTarget() == player, "skeleton lost the player");
                level.getServer().getPlayerList().remove(player);
                helper.succeed();
            }
        });
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonNoChargeAfterWalking(GameTestHelper helper) {
        skeletonDoesNotCharge(helper, 2900, false, true);
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonNoChargeAfterTeleport(GameTestHelper helper) {
        skeletonDoesNotCharge(helper, 3000, false, false);
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonNoChargeAfterWalkingSameDimension(GameTestHelper helper) {
        skeletonDoesNotCharge(helper, 3100, true, true);
    }
    
    @GameTest(maxTicks = 300)
    public void skeletonNoChargeAfterTeleportSameDimension(GameTestHelper helper) {
        skeletonDoesNotCharge(helper, 3200, true, false);
    }
    
    // A mob watching the player keeps watching when the player arrives on its side, or leaves it.
    private void keepsLooking(GameTestHelper helper, int z, boolean sameDimension, boolean arrives) {
        ServerLevel level = helper.getLevel();
        ServerLevel own = sameDimension ? level : level.getServer().getLevel(Level.NETHER);
        int bx = sameDimension ? X - 40 : X;
        MobAITest.room(own, X, z, 16, 7);
        MobAITest.room(level, bx, z, 16, 7);
        Object[] o = new Object[4];
        int[] tick = {0};
        int[] stops = {0};
        Vec3 here = new Vec3(X + 8, Y, z + 1);
        Vec3 there = new Vec3(bx + 4, Y, z + 3.5);
        // Where the player on the other side appears to the mob.
        Vec3 apparent = new Vec3(X + 13, Y, z + 3.5);
        helper.onEachTick(() -> {
            int t = ++tick[0];
            if (t == 10) {
                Vec3 near = new Vec3(X + 11, Y + 1.5, z + 3.5);
                Vec3 far = new Vec3(bx + 2, Y + 1.5, z + 3.5);
                o[2] = MobAITest.portal(own, near, level, far, new Vec3(0, 0, 1));
                o[3] = MobAITest.portal(level, far, own, near, new Vec3(0, 0, -1));
                ServerPlayer player = arrives ?
                    MobAITest.survivalPlayer(level, there.x, there.z) :
                    MobAITest.survivalPlayer(own, here.x, here.z);
                o[1] = player;
                Mob cow = MobAITest.spawn(own, EntityType.COW, X + 8, z + 3.5);
                cow.removeAllGoals(goal -> true);
                // It always starts, and counts how often it stops.
                goalSelector(cow).addGoal(1, new LookAtPlayerGoal(cow, Player.class, 8, 1) {
                    @Override
                    public void stop() {
                        stops[0]++;
                        super.stop();
                    }
                });
                o[0] = cow;
            }
            if (t <= 10) return;
            
            Mob cow = (Mob) o[0];
            ServerPlayer player = (ServerPlayer) o[1];
            if (t == 30) {
                checkLooksAt(helper, cow, arrives ? apparent : here, "before moving");
                if (arrives) movePlayer(player, (Portal) o[3], own, here);
                else movePlayer(player, (Portal) o[2], level, there);
            }
            // The goal cannot run out of time before tick 50.
            if (t > 30 && t <= 46) {
                MobAITest.check(helper, stops[0] == 0, "goal stopped at t=" + t);
            }
            if (t == 46) {
                checkLooksAt(helper, cow, arrives ? here : apparent, "after moving");
                level.getServer().getPlayerList().remove(player);
                helper.succeed();
            }
        });
    }
    
    private static void checkLooksAt(GameTestHelper helper, Mob mob, Vec3 point, String when) {
        Vec3 to = point.subtract(mob.position()).multiply(1, 0, 1).normalize();
        Vec3 look = Vec3.directionFromRotation(0, mob.getYHeadRot());
        MobAITest.check(helper, to.dot(look) > 0.9, "not looking at the player " + when + ", yaw=" + mob.getYHeadRot());
    }
    
    private static GoalSelector goalSelector(Mob mob) {
        try {
            var field = Mob.class.getDeclaredField("goalSelector");
            field.setAccessible(true);
            return (GoalSelector) field.get(mob);
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
    
    @GameTest(maxTicks = 100)
    public void lookWhenPlayerArrives(GameTestHelper helper) {
        keepsLooking(helper, 3300, false, true);
    }
    
    @GameTest(maxTicks = 100)
    public void lookWhenPlayerLeaves(GameTestHelper helper) {
        keepsLooking(helper, 3400, false, false);
    }
    
    @GameTest(maxTicks = 100)
    public void lookWhenPlayerArrivesSameDimension(GameTestHelper helper) {
        keepsLooking(helper, 3500, true, true);
    }
    
    @GameTest(maxTicks = 100)
    public void lookWhenPlayerLeavesSameDimension(GameTestHelper helper) {
        keepsLooking(helper, 3600, true, false);
    }
    
    // A zombie crosses to the player and must keep its target and raised arms the whole way.
    private void zombieCrosses(GameTestHelper helper, int z, boolean sameDimension, boolean playerWalks) {
        ServerLevel level = helper.getLevel();
        ServerLevel other = sameDimension ? level : level.getServer().getLevel(Level.NETHER);
        int bx = sameDimension ? X + 40 : X;
        MobAITest.room(level, X, z, 20, 7);
        MobAITest.room(other, bx, z, 20, 7);
        
        Object[] o = new Object[4];
        int[] tick = {0};
        int[] bad = {0};
        boolean[] armed = {false};
        helper.onEachTick(() -> {
            int t = ++tick[0];
            if (t == 10) {
                o[2] = MobAITest.portal(
                    level, new Vec3(X + 14, Y + 1.5, z + 3.5),
                    other, new Vec3(bx + 2, Y + 1.5, z + 3.5), new Vec3(0, 0, 1)
                );
                ServerPlayer player = playerWalks ?
                    MobAITest.survivalPlayer(level, X + 12, z + 3.5) :
                    MobAITest.survivalPlayer(other, bx + 12, z + 3.5);
                o[1] = player;
                Mob zombie = MobAITest.spawn(level, EntityType.ZOMBIE, X + 2, z + 3.5);
                zombie.setTarget(player);
                o[0] = zombie.getUUID();
            }
            if (t <= 10) return;
            
            ServerPlayer player = (ServerPlayer) o[1];
            if (playerWalks && t == 30) {
                MobAITest.check(helper, armed[0], "zombie never raised its arms");
                movePlayer(player, (Portal) o[2], other, new Vec3(bx + 14, Y, z + 1.5));
                return;
            }
            
            Mob zombie = (Mob) MobAITest.find(helper, (java.util.UUID) o[0]);
            MobAITest.check(helper, zombie != null, "zombie is gone at t=" + t);
            boolean close = zombie.level() == player.level() && zombie.distanceTo(player) < 3;
            boolean crossed = zombie.level() == other && (!sameDimension || zombie.getX() > X + 30);
            armed[0] |= zombie.isAggressive();
            if (armed[0] && !close && (!zombie.isAggressive() || zombie.getTarget() != player)) {
                bad[0]++;
                System.out.println("[MOBAI] zombie z=" + z + " t=" + t + " aggressive=" + zombie.isAggressive() +
                    " crossed=" + crossed + " " + MobAITest.describe(zombie));
                if (o[3] == null) {
                    o[3] = "t=" + t + " crossed=" + crossed + " aggressive=" + zombie.isAggressive() +
                        " " + MobAITest.describe(zombie);
                }
            }
            if (close && crossed) {
                MobAITest.check(helper, bad[0] == 0, "arms or target dropped for " + bad[0] + " ticks, first " + o[3]);
                level.getServer().getPlayerList().remove(player);
                helper.succeed();
            }
        });
    }
    
    @GameTest(maxTicks = 500)
    public void zombieArmsAcrossDimension(GameTestHelper helper) {
        zombieCrosses(helper, 2500, false, false);
    }
    
    @GameTest(maxTicks = 500)
    public void zombieArmsSameDimension(GameTestHelper helper) {
        zombieCrosses(helper, 2600, true, false);
    }
    
    @GameTest(maxTicks = 500)
    public void zombieArmsFollowingAcrossDimension(GameTestHelper helper) {
        zombieCrosses(helper, 2700, false, true);
    }
    
    @GameTest(maxTicks = 500)
    public void zombieArmsFollowingSameDimension(GameTestHelper helper) {
        zombieCrosses(helper, 2800, true, true);
    }
}
