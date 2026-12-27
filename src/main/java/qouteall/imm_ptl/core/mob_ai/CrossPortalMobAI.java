package qouteall.imm_ptl.core.mob_ai;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.ducks.IEMob_PortalAI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Lets mobs see, chase and attack targets on the other side of portals.
 *
 * <p>While the AI of a mob runs, its cross-portal target is projected to where it appears through the portal,
 * so vanilla goals and behaviors work on it without knowing about portals.
 * Walking toward the projected position is redirected into the portal.
 * Projectiles need no help, because they fly through the portal by themselves.
 */
public final class CrossPortalMobAI {
    /** How long a mob keeps chasing a target that it cannot see. */
    private static final int MEMORY_TICKS = 200;
    
    private static final int INTENT_TICKS = 40;
    private static final int SHORTCUT_CHECK_INTERVAL = 20;
    private static final int PORTAL_CACHE_TICKS = 10;
    private static final int ARRIVAL_TICKS = 20;
    private static final int MAX_SIGHT_CHECKS = 8;
    
    /** The projections of all mobs whose AI is running. Only the server thread uses this. */
    private static final List<PortalProjection> APPLIED = new ArrayList<>();
    
    private static boolean bypassRedirect = false;
    
    // AI step
    
    public static void runAiStep(Mob mob, Operation<Void> original) {
        if (!IPGlobal.enableCrossPortalMobAI || !(mob.level() instanceof ServerLevel)) {
            original.call();
            return;
        }
        
        MobPortalState state = getState(mob);
        state.inAiStep = true;
        try {
            beginAiStep(mob, state);
            original.call();
        }
        finally {
            for (int i = state.projections.size() - 1; i >= 0; i--) {
                release(state, state.projections.get(i));
            }
            state.inAiStep = false;
            state.scannedTarget = null;
            state.scannedPortal = null;
        }
    }
    
    private static void beginAiStep(Mob mob, MobPortalState state) {
        if (mob instanceof Guardian || mob instanceof Shulker) {
            // Their beam and homing bullets cannot cross portals.
            return;
        }
        
        LivingEntity target = getRawTarget(mob);
        if (target == null) {
            state.forget();
            scanForBrainMob(mob, state);
            target = getRawTarget(mob);
        }
        
        if (target != null && target.isAlive()) {
            engage(mob, state, target);
        }
    }
    
    /** Decides whether the mob reaches its target through a portal, and projects the target if so. */
    private static void engage(Mob mob, MobPortalState state, LivingEntity target) {
        long now = mob.level().getGameTime();
        if (!target.getUUID().equals(state.targetId)) {
            state.forget();
            state.targetId = target.getUUID();
            state.lastSeen = now;
        }
        
        boolean otherDimension = target.level() != mob.level();
        Portal previousLink = state.link;
        Portal link = previousLink;
        if (link == null && state.scannedTarget == target) {
            link = state.scannedPortal;
            state.lastSeen = now;
            state.nextShortcutCheck = now + SHORTCUT_CHECK_INTERVAL;
        }
        if (link != null &&
            !(PortalRoute.isUsable(mob, link) && link.getDestDim() == target.level().dimension())
        ) {
            link = null;
        }
        
        if (link != null && !otherDimension && !isStillShorter(mob, state, link, target, now)) {
            link = null;
        }
        
        if (link == null) {
            if (otherDimension) {
                link = findRoute(mob, state, target, false);
            }
            else if (now >= state.nextShortcutCheck) {
                state.nextShortcutCheck = now + SHORTCUT_CHECK_INTERVAL;
                link = findShortcut(mob, state, target);
                if (link != null) {
                    state.lastSeen = now;
                }
            }
        }
        
        state.link = link;
        if (previousLink != null && link == null && !otherDimension) {
            state.targetArrivedUntil = now + ARRIVAL_TICKS;
        }
        if (link == null) {
            if (otherDimension) {
                giveUp(mob, state, target);
            }
            return;
        }
        
        boolean canSee = PortalRoute.canSee(mob, link, target);
        if (canSee) {
            state.lastSeen = now;
        }
        else if (now - state.lastSeen > MEMORY_TICKS) {
            state.link = null;
            if (otherDimension) {
                giveUp(mob, state, target);
            }
            return;
        }
        
        project(state, target, link, canSee);
    }
    
    private static void giveUp(Mob mob, MobPortalState state, LivingEntity target) {
        state.forget();
        mob.setTarget(null);
        Brain<?> brain = mob.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        }
        if (brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)) {
            brain.eraseMemory(MemoryModuleType.ANGRY_AT);
        }
        if (mob.getLastHurtByMob() == target) {
            mob.setLastHurtByMob(null);
        }
    }
    
    /** Picks up targets that goals assign in the middle of the AI step, such as the attacker of the mob. */
    public static void onTargetSet(Mob mob) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        if (state == null || !state.inAiStep) {
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || findProjection(state, target) != null) {
            return;
        }
        if (target != state.scannedTarget && target.level() == mob.level()) {
            return;
        }
        engage(mob, state, target);
    }
    
    // route finding
    
    private static @Nullable Portal findRoute(
        Mob mob, MobPortalState state, LivingEntity target, boolean requireSight
    ) {
        Portal best = null;
        double bestLength = followRange(mob) * 1.5;
        for (Portal portal : nearbyPortals(mob, state)) {
            if (portal.getDestDim() != target.level().dimension() || !PortalRoute.isUsable(mob, portal)) {
                continue;
            }
            double length = PortalRoute.length(mob, portal, target.position());
            if (length < bestLength && (!requireSight || PortalRoute.canSee(mob, portal, target))) {
                best = portal;
                bestLength = length;
            }
        }
        return best;
    }
    
    /** A portal to a target in the same dimension, if the mob sees the target there and it is faster. */
    private static @Nullable Portal findShortcut(Mob mob, MobPortalState state, LivingEntity target) {
        double direct = mob.distanceTo(target);
        if (direct < 8) {
            return null;
        }
        Portal portal = findRoute(mob, state, target, true);
        if (portal == null || PortalRoute.length(mob, portal, target.position()) > direct * 0.75) {
            return null;
        }
        
        double directWalk = walkLength(mob, target.blockPosition());
        Vec3 exit = portal.transformPoint(PortalRoute.entryPoint(portal, mob, false));
        double throughPortal = walkLength(mob, PortalRoute.approachBlock(portal, mob)) +
            exit.distanceTo(target.position()) / portal.getScale();
        return throughPortal + 2 < directWalk ? portal : null;
    }
    
    /**
     * A target that arrives on this side has to lose the link immediately,
     * because projecting it would move it far away, where goals give it up.
     */
    private static boolean isStillShorter(
        Mob mob, MobPortalState state, Portal portal, LivingEntity target, long now
    ) {
        double direct = mob.distanceTo(target);
        double length = PortalRoute.length(mob, portal, target.position());
        if (now < state.followUntil) {
            return !(length >= direct && mob.hasLineOfSight(target));
        }
        return length < direct * 0.9;
    }
    
    /** @return the length of the path to the position, or infinity if the mob cannot walk there. */
    private static double walkLength(Mob mob, BlockPos pos) {
        bypassRedirect = true;
        Path path;
        try {
            path = mob.getNavigation().createPath(pos, 1);
        }
        finally {
            bypassRedirect = false;
        }
        if (path == null || !path.canReach()) {
            return Double.POSITIVE_INFINITY;
        }
        double length = 0;
        Vec3 last = mob.position();
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Vec3 node = Vec3.atBottomCenterOf(path.getNodePos(i));
            length += last.distanceTo(node);
            last = node;
        }
        return length;
    }
    
    private static double followRange(Mob mob) {
        double range = mob.getAttributes().hasAttribute(Attributes.FOLLOW_RANGE) ?
            mob.getAttributeValue(Attributes.FOLLOW_RANGE) : 16;
        return Math.max(16, range);
    }
    
    private static List<Portal> nearbyPortals(Mob mob, MobPortalState state) {
        long now = mob.level().getGameTime();
        if (state.nearbyPortals == null || now >= state.nearbyPortalsExpiry) {
            double range = followRange(mob);
            List<Portal> portals = new ArrayList<>(McHelper.findEntitiesRough(
                Portal.class, mob.level(), mob.position(), (int) Math.ceil(range / 16) + 1, p -> true
            ));
            portals.addAll(GlobalPortalStorage.getGlobalPortals(mob.level()));
            portals.removeIf(p -> p.getDistanceToNearestPointInPortal(mob.position()) > range);
            state.nearbyPortals = portals;
            state.nearbyPortalsExpiry = now + PORTAL_CACHE_TICKS;
        }
        return state.nearbyPortals;
    }
    
    // target detection
    
    /** An entity seen through a portal. The distance is measured on the mob's side. */
    public record Sighting(Portal portal, LivingEntity entity, double distance) {}
    
    /**
     * Looks through nearby portals for a target that is closer than the one found on this side.
     *
     * @return the closer target behind a portal.
     * Returns {@code current} when there is none.
     */
    public static @Nullable LivingEntity findTarget(
        Mob mob, Class<? extends LivingEntity> type, TargetingConditions conditions,
        double range, @Nullable LivingEntity current
    ) {
        if (mob instanceof Guardian || mob instanceof Shulker) {
            return current;
        }
        Sighting sighting = findSighting(mob, type, conditions, range, current);
        if (sighting == null) {
            return current;
        }
        MobPortalState state = getState(mob);
        state.scannedTarget = sighting.entity;
        state.scannedPortal = sighting.portal;
        return sighting.entity;
    }
    
    /**
     * @return the closest entity behind a portal that is closer than {@code current}.
     * Returns null when there is none.
     */
    public static @Nullable Sighting findSighting(
        Mob mob, Class<? extends LivingEntity> type, TargetingConditions conditions,
        double range, @Nullable Entity current
    ) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        if (state == null || !state.inAiStep) {
            return null;
        }
        
        double limit = current == null ? range : Math.min(range, mob.distanceTo(current));
        List<Sighting> candidates = new ArrayList<>();
        for (Portal portal : nearbyPortals(mob, state)) {
            if (!PortalRoute.isUsable(mob, portal)) {
                continue;
            }
            Level destination = portal.getDestinationWorld();
            double destinationRange = range * portal.getScale();
            Vec3 center = portal.transformPoint(mob.getEyePosition());
            
            List<LivingEntity> found = new ArrayList<>();
            if (Player.class.isAssignableFrom(type)) {
                for (Player player : destination.players()) {
                    if (type.isInstance(player) && player.position().closerThan(center, destinationRange)) {
                        found.add(player);
                    }
                }
            }
            else {
                found.addAll(destination.getEntitiesOfClass(
                    type, new AABB(center, center).inflate(destinationRange)
                ));
            }
            
            for (LivingEntity entity : found) {
                if (entity == mob || !entity.isAlive() || findProjection(state, entity) != null) {
                    continue;
                }
                double distance = mob.position().distanceTo(portal.inverseTransformPoint(entity.position()));
                // In the same dimension the portal has to be clearly shorter than walking straight.
                if (distance < limit &&
                    (destination != mob.level() || distance < mob.distanceTo(entity) * 0.75)
                ) {
                    candidates.add(new Sighting(portal, entity, distance));
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(Sighting::distance));
        
        for (Sighting candidate : candidates.subList(0, Math.min(MAX_SIGHT_CHECKS, candidates.size()))) {
            if (!PortalRoute.canSee(mob, candidate.portal, candidate.entity)) {
                continue;
            }
            PortalProjection projection = project(state, candidate.entity, candidate.portal, true);
            boolean accepted;
            try {
                accepted = conditions.test(mob, candidate.entity);
            }
            finally {
                release(state, projection);
            }
            if (accepted) {
                return candidate;
            }
        }
        return null;
    }
    
    /** Whether the entity still appears in the opening of the portal. Blocks are not checked. */
    public static boolean appearsInPortal(Mob mob, Portal portal, Entity entity) {
        if (portal.isRemoved() || portal.level() != mob.level() ||
            entity.level() != portal.getDestinationWorld()
        ) {
            return false;
        }
        Vec3 from = mob.getEyePosition();
        Vec3 middle = entity.position().add(0, entity.getBbHeight() / 2, 0);
        return portal.rayTrace(from, portal.inverseTransformPoint(entity.getEyePosition())) != null ||
            portal.rayTrace(from, portal.inverseTransformPoint(middle)) != null;
    }
    
    /** Mobs with brains have no target goals, so their hostility is listed here. */
    private static void scanForBrainMob(Mob mob, MobPortalState state) {
        if ((mob.level().getGameTime() + mob.getId()) % SHORTCUT_CHECK_INTERVAL != 0) {
            return;
        }
        Brain<?> brain = mob.getBrain();
        if (!brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            return;
        }
        
        if (mob instanceof AbstractPiglin && brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)) {
            UUID angryAt = brain.getMemory(MemoryModuleType.ANGRY_AT).orElse(null);
            Entity entity = angryAt == null ? null : findEntityInAnyDimension(mob, angryAt);
            if (entity instanceof LivingEntity living && living.level() != mob.level() &&
                findRoute(mob, state, living, false) != null
            ) {
                brain.setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET, living, 600);
                return;
            }
        }
        
        Class<? extends LivingEntity> type = Player.class;
        Predicate<LivingEntity> selector = null;
        if (mob instanceof Piglin piglin) {
            if (!piglin.isAdult()) {
                return;
            }
            selector = target -> !PiglinAi.isWearingGold(target);
        }
        else if (mob instanceof Hoglin hoglin) {
            if (!hoglin.isAdult()) {
                return;
            }
        }
        else if (mob instanceof Zoglin) {
            type = LivingEntity.class;
            selector = target -> !(target instanceof Zoglin) && !(target instanceof Creeper);
        }
        else if (!(mob instanceof PiglinBrute) && !(mob instanceof Breeze)) {
            return;
        }
        
        double range = followRange(mob);
        LivingEntity found = findTarget(
            mob, type, TargetingConditions.forCombat().range(range).selector(selector), range, null
        );
        if (found != null) {
            setBrainTarget(mob, found);
        }
    }
    
    private static @Nullable Entity findEntityInAnyDimension(Mob mob, UUID uuid) {
        for (ServerLevel level : mob.level().getServer().getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }
    
    private static void setBrainTarget(Mob mob, LivingEntity target) {
        Brain<?> brain = mob.getBrain();
        if (!brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            return;
        }
        brain.setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET, target, 600);
        // Piglins forget any attack target that they are not angry at and cannot sense.
        if (mob instanceof AbstractPiglin) {
            brain.setMemoryWithExpiry(MemoryModuleType.ANGRY_AT, target.getUUID(), 600);
        }
    }
    
    // hooks for the vanilla AI
    
    /**
     * @return whether the mob sees a projected target.
     * Returns null when the target is not projected.
     */
    public static @Nullable Boolean sightOverride(Mob mob, Entity target) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        if (state == null) {
            return null;
        }
        PortalProjection projection = findProjection(state, target);
        return projection == null ? null : projection.canSee;
    }
    
    public static boolean isAcrossPortal(Mob mob, @Nullable Entity target) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        return target != null && state != null && findProjection(state, target) != null;
    }
    
    public static boolean isPursuing(Mob mob, Entity target) {
        PortalProjection route = routeProjection(mob);
        return route != null && route.entity == target &&
            mob.level().getGameTime() - getState(mob).lastSeen <= MEMORY_TICKS;
    }
    
    public static @Nullable LivingEntity projectedByUuid(LivingEntity body, UUID uuid) {
        if (body instanceof Mob mob) {
            MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
            if (state != null) {
                for (PortalProjection projection : state.projections) {
                    if (projection.applied && projection.entity.getUUID().equals(uuid) &&
                        projection.entity instanceof LivingEntity living
                    ) {
                        return living;
                    }
                }
            }
        }
        return null;
    }
    
    /** Replaces path targets near a projected target with the entrance of the portal. */
    public static Set<BlockPos> redirectPathTargets(Mob navigator, Set<BlockPos> targets) {
        if (bypassRedirect || APPLIED.isEmpty()) {
            return targets;
        }
        Mob driver = driverOf(navigator);
        if (driver == null) {
            return targets;
        }
        PortalProjection route = routeProjection(driver);
        Vec3 apparent = route.entity.position();
        if (targets.stream().noneMatch(pos -> Vec3.atBottomCenterOf(pos).distanceToSqr(apparent) < 16)) {
            return targets;
        }
        getState(driver).crossingUntil = driver.level().getGameTime() + INTENT_TICKS;
        return Set.of(PortalRoute.approachBlock(route.portal, navigator));
    }
    
    /** Some mobs move straight at their target without a path, which this redirects. */
    public static Vec3 redirectMove(Mob body, Vec3 wanted) {
        if (bypassRedirect || APPLIED.isEmpty()) {
            return wanted;
        }
        Mob driver = driverOf(body);
        if (driver == null) {
            return wanted;
        }
        PortalProjection route = routeProjection(driver);
        if (wanted.distanceToSqr(route.entity.position()) > 9 ||
            PortalRoute.isInFront(route.portal, wanted)
        ) {
            return wanted;
        }
        getState(driver).crossingUntil = driver.level().getGameTime() + INTENT_TICKS;
        return PortalRoute.goesThroughOpening(route.portal, body, wanted) ?
            wanted : PortalRoute.entryPoint(route.portal, body, false);
    }
    
    /** The path ends in front of the portal, so the last step through it is steered directly. */
    public static void pushThroughPortal(Mob mob) {
        PortalProjection route = routeProjection(mob);
        if (route == null || mob.level().getGameTime() > getState(mob).crossingUntil ||
            !mob.getNavigation().isDone()
        ) {
            return;
        }
        if (route.canSee && attacksFromRange(mob) && mob.distanceTo(route.entity) < 14) {
            return;
        }
        Mob body = mob.getControlledVehicle() instanceof Mob vehicle ? vehicle : mob;
        Vec3 entry = PortalRoute.entryPoint(route.portal, body, false);
        if (body.position().distanceToSqr(entry) > 9) {
            return;
        }
        Vec3 beyond = entry.subtract(route.portal.getNormal());
        bypassRedirect = true;
        try {
            mob.getMoveControl().setWantedPosition(beyond.x, beyond.y, beyond.z, 1.0);
        }
        finally {
            bypassRedirect = false;
        }
    }
    
    private static boolean attacksFromRange(Mob mob) {
        return mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem ||
            mob.getMainHandItem().getItem() instanceof TridentItem ||
            mob instanceof Blaze || mob instanceof Ghast || mob instanceof Witch ||
            mob instanceof SnowGolem || mob instanceof Llama;
    }
    
    /**
     * Damage is applied at the real position of the victim,
     * so hurt effects, sounds, drops and death happen in the right world.
     */
    public static boolean hurtAtRealPosition(
        LivingEntity victim, DamageSource source, float damage, Operation<Boolean> original
    ) {
        // The client side is checked first, because only the server thread may read the projections.
        PortalProjection projection =
            victim.level().isClientSide() || APPLIED.isEmpty() ? null : findApplied(victim);
        if (projection == null) {
            return original.call(source, damage);
        }
        
        projection.revert();
        // An attacker that reaches through the portal is projected to the victim's side,
        // so knockback, shields and thorns get consistent positions.
        PortalProjection attacker = null;
        if (projection.toPortalSide && source.getEntity() instanceof Mob mob &&
            mob.level() == projection.portal.level() && findApplied(mob) == null
        ) {
            attacker = new PortalProjection(mob, projection.portal, false);
            attacker.apply();
            APPLIED.add(attacker);
        }
        try {
            return original.call(source, damage);
        }
        finally {
            if (attacker != null) {
                attacker.revert();
                APPLIED.remove(attacker);
            }
            if (!victim.isRemoved() && victim.isAlive()) {
                projection.apply();
            }
        }
    }
    
    // teleportation
    
    public record Combat(LivingEntity target, boolean aggressive) {}
    
    public static @Nullable Combat getCombatBeforeTeleport(Entity entity) {
        if (!IPGlobal.enableCrossPortalMobAI || !(entity instanceof Mob mob)) {
            return null;
        }
        LivingEntity target = getRawTarget(mob);
        return target == null ? null : new Combat(target, mob.isAggressive());
    }
    
    /** Changing dimension recreates the mob, which would lose its target and lower its arms. */
    public static void restoreCombatAfterTeleport(Entity entity, @Nullable Combat combat) {
        if (!(entity instanceof Mob mob) || combat == null || !combat.target.isAlive()) {
            return;
        }
        MobPortalState state = getState(mob);
        state.forget();
        long until = mob.level().getGameTime() + ARRIVAL_TICKS;
        state.airPathUntil = until;
        mob.setTarget(combat.target);
        setBrainTarget(mob, combat.target);
        if (combat.aggressive) {
            mob.setAggressive(true);
            state.armsRaisedUntil = until;
        }
    }
    
    /** Whether the target that the mob fought through a portal just came to this side. */
    public static boolean targetJustArrived(Mob mob) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        return state != null && mob.level().getGameTime() < state.targetArrivedUntil;
    }
    
    /** Whether the mob arrived through a portal while attacking. */
    public static boolean arrivedAggressive(Mob mob) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        return state != null && mob.level().getGameTime() < state.armsRaisedUntil;
    }
    
    /**
     * A mob that jumps through a portal arrives in the air, where vanilla cannot create a path.
     * The melee goal would then wait a second before it tries again.
     */
    public static boolean canPathInAir(Mob mob) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        return state != null && mob.level().getGameTime() < state.airPathUntil;
    }
    
    /** Mobs that chase a player keep following when the player goes through a portal. */
    public static void onPlayerGoingThroughPortal(ServerPlayer player, Portal portal) {
        if (!IPGlobal.enableCrossPortalMobAI) {
            return;
        }
        List<Mob> chasers = McHelper.findEntitiesRough(
            Mob.class, player.level(), player.position(), 3, mob -> getRawTarget(mob) == player
        );
        for (Mob chaser : chasers) {
            if (!PortalRoute.isUsable(chaser, portal)) {
                continue;
            }
            MobPortalState state = getState(chaser);
            long now = chaser.level().getGameTime();
            state.forget();
            state.targetId = player.getUUID();
            state.link = portal;
            state.lastSeen = now;
            state.followUntil = now + MEMORY_TICKS;
            state.nextShortcutCheck = now + SHORTCUT_CHECK_INTERVAL;
        }
    }
    
    // internals
    
    private static @Nullable LivingEntity getRawTarget(Mob mob) {
        Brain<?> brain = mob.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            return brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
        }
        return mob.getTarget();
    }
    
    private static MobPortalState getState(Mob mob) {
        IEMob_PortalAI duck = (IEMob_PortalAI) mob;
        MobPortalState state = duck.ip_getPortalState();
        if (state == null) {
            state = new MobPortalState();
            duck.ip_setPortalState(state);
        }
        return state;
    }
    
    private static PortalProjection project(
        MobPortalState state, LivingEntity target, Portal portal, boolean canSee
    ) {
        PortalProjection projection = new PortalProjection(target, portal, true);
        projection.canSee = canSee;
        projection.apply();
        state.projections.add(projection);
        APPLIED.add(projection);
        return projection;
    }
    
    private static void release(MobPortalState state, PortalProjection projection) {
        projection.revert();
        state.projections.remove(projection);
        APPLIED.remove(projection);
    }
    
    private static @Nullable PortalProjection findProjection(MobPortalState state, Entity entity) {
        for (PortalProjection projection : state.projections) {
            if (projection.entity == entity && projection.applied) {
                return projection;
            }
        }
        return null;
    }
    
    private static @Nullable PortalProjection findApplied(Entity entity) {
        for (PortalProjection projection : APPLIED) {
            if (projection.entity == entity && projection.applied) {
                return projection;
            }
        }
        return null;
    }
    
    /** The projection of the target that the mob currently travels to. */
    private static @Nullable PortalProjection routeProjection(Mob mob) {
        MobPortalState state = ((IEMob_PortalAI) mob).ip_getPortalState();
        if (state == null || state.link == null) {
            return null;
        }
        for (PortalProjection projection : state.projections) {
            if (projection.applied && projection.portal == state.link &&
                projection.entity.getUUID().equals(state.targetId)
            ) {
                return projection;
            }
        }
        return null;
    }
    
    /** A rider steers the navigation of its vehicle, so the route may belong to the passenger. */
    private static @Nullable Mob driverOf(Mob body) {
        if (routeProjection(body) != null) {
            return body;
        }
        if (body.getFirstPassenger() instanceof Mob rider && routeProjection(rider) != null) {
            return rider;
        }
        return null;
    }
}
