package dev.dianasim;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * An arrow of the Terminator. It only hits mythological mobs, and flies through everyone else. What it does is worked
 * out from the stats the shooter had when it left the bow, and whether it crits is decided then too.
 */
final class SimArrow extends Arrow {
    static final double BLAST_RADIUS = 2.5;
    private static final int FUSE_TICKS = 40;
    private static final int STUCK_TICKS = 100;
    private static final float POWER = 3;

    private final ServerPlayer shooter;
    private final boolean explosive;
    private final Stats stats;
    private final Loadout loadout;
    private final boolean crit;
    /** For tests: what every hit of it does, before splitting. */
    private Double fixed;
    private int age;

    SimArrow(ServerPlayer shooter, boolean explosive, Stats stats, Loadout loadout, boolean crit) {
        super(shooter.level(), shooter, new ItemStack(Items.ARROW), null);
        this.shooter = shooter;
        this.explosive = explosive;
        this.stats = stats;
        this.loadout = loadout;
        this.crit = crit;
        pickup = AbstractArrow.Pickup.DISALLOWED;
        setCritArrow(true);
    }

    /** An arrow that does exactly this, for tests. */
    static SimArrow fixed(ServerPlayer shooter, SimPlayer sim, boolean explosive, double damage) {
        SimArrow arrow = new SimArrow(shooter, explosive, sim.stats(), sim.loadout(), false);
        arrow.fixed = damage;
        return arrow;
    }

    /** Shoots it in the shooter's look, turned to the side by some degrees. */
    void shootToSide(float degrees, float inaccuracy) {
        shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot() + degrees, 0, POWER, inaccuracy);
        shooter.level().addFreshEntity(this);
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        if (isRemoved()) return;
        if (explosive && age >= FUSE_TICKS) explode(position());
        else if (age >= STUCK_TICKS) discard();
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        SimMob mob = SimMob.of(entity);
        return mob != null && !mob.isDead();
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (explosive) {
            explode(hit.getLocation());
            return;
        }
        SimMob mob = SimMob.of(hit.getEntity());
        if (mob != null) hurt(mob, 1);
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        if (explosive) explode(hit.getLocation());
        else super.onHitBlock(hit);
    }

    /** Splits the arrow's damage between the mobs around. */
    void explode(Vec3 at) {
        ServerLevel level = shooter.level();
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5f, 1.5f);
        List<SimMob> near = SimMob.all().stream()
            .filter(mob -> !mob.isDead() && mob.entity().level() == level
                && mob.entity().getBoundingBox().distanceToSqr(at) <= BLAST_RADIUS * BLAST_RADIUS)
            .toList();
        for (SimMob mob : near) hurt(mob, near.size());
        discard();
    }

    /** Every arrow counts, however soon it comes after the last. */
    private void hurt(SimMob mob, int ways) {
        Hit hit = fixed != null ? new Hit(fixed, false, Hit.Kind.ARROW, 0, 0) : Damage.arrow(stats, loadout, mob.kind(), crit);
        Combat.hurt(mob.entity(), shooter.level().damageSources().arrow(this, shooter), ways > 1 ? hit.split(ways) : hit);
        SimPlayer sim = SimPlayer.of(shooter);
        if (sim != null) sim.arrowLanded();
    }
}
