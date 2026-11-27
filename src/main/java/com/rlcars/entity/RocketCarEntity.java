package com.rlcars.entity;

import com.rlcars.RLCarsMod;
import com.rlcars.net.CarStatePayload;
import com.rlcars.physics.*;
import com.rlcars.world.MinecraftWorld;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * O carro. Arquitetura (a mesma ideia dos veículos "client-authoritative"):
 *  - o CLIENTE do condutor simula a física a 120 Hz (6 sub-passos por tick) e envia o estado ao servidor;
 *  - o SERVIDOR aplica-o (com validações), sincroniza orientação/boost e os outros clientes interpolam;
 *  - sem condutor, o SERVIDOR simula o carro (cai, trava, rola) e adormece quando pára.
 */
public class RocketCarEntity extends Entity {
    private static final EntityDataAccessor<Quaternionf> DATA_ROT =
        SynchedEntityData.defineId(RocketCarEntity.class, EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Float> DATA_BOOST =
        SynchedEntityData.defineId(RocketCarEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> DATA_FLAGS =
        SynchedEntityData.defineId(RocketCarEntity.class, EntityDataSerializers.BYTE);

    // Ligações preenchidas pelo código de cliente (esta classe é comum a cliente e servidor).
    public static Supplier<CarInput> INPUT = () -> CarInput.NONE;
    public static Consumer<CarStatePayload> SENDER = p -> {};
    public static Runnable ON_LOCAL_MOUNT = () -> {};

    private static final Logger LOGGER = LoggerFactory.getLogger("rlcars");
    private boolean simError;
    public final CarPhysics sim = new CarPhysics();
    private boolean simActive, sleeping, wasLocalDriver;
    private int restTicks;
    public Q4 rot = Q4.IDENTITY, prevRot = Q4.IDENTITY;

    // Interpolação nos clientes que não conduzem
    private double lx, ly, lz;
    private int lerpSteps;

    public RocketCarEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;   // a física é toda nossa; evita que o servidor "corrija" o veículo
    }

    // ---------------- Dados ----------------
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ROT, new Quaternionf());
        builder.define(DATA_BOOST, 100f);
        builder.define(DATA_FLAGS, (byte) 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("qw")) {
            rot = new Q4(tag.getFloat("qx"), tag.getFloat("qy"), tag.getFloat("qz"), tag.getFloat("qw")).normalize();
            prevRot = rot;
            entityData.set(DATA_ROT, toJoml(rot));
        }
        if (tag.contains("boost")) entityData.set(DATA_BOOST, tag.getFloat("boost"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("qx", (float) rot.x); tag.putFloat("qy", (float) rot.y);
        tag.putFloat("qz", (float) rot.z); tag.putFloat("qw", (float) rot.w);
        tag.putFloat("boost", entityData.get(DATA_BOOST));
    }

    private static Quaternionf toJoml(Q4 q) { return new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w); }

    public void setOrientation(Q4 q) {
        rot = q.normalize(); prevRot = rot;
        entityData.set(DATA_ROT, toJoml(rot));
    }

    public Q4 getRenderRot(float partial) { return prevRot.slerp(rot, partial); }

    public double getBoostForHud() {
        return isLocalDriver() ? sim.boost : entityData.get(DATA_BOOST);
    }

    public boolean isLocalDriver() {
        return level().isClientSide && getControllingPassenger() instanceof Player p && p.isLocalPlayer();
    }

    // ---------------- Tick ----------------
    @Override
    public void tick() {
        super.tick();
        prevRot = rot;
        if (level().isClientSide) tickClient(); else tickServer();
    }

    private void pullFromSim() {
        setPos(sim.pos.x, sim.pos.y, sim.pos.z);
        rot = sim.rot;
        setDeltaMovement(sim.vel.x / 20.0, sim.vel.y / 20.0, sim.vel.z / 20.0);
    }

    private void tickClient() {
        boolean local = isLocalDriver();
        boolean boosting;
        if (local) {
            if (!wasLocalDriver) ON_LOCAL_MOUNT.run();
            if (!simActive) {
                Vec3 dm = getDeltaMovement();
                sim.reset(new V3(getX(), getY(), getZ()), rot, new V3(dm.x * 20, dm.y * 20, dm.z * 20));
                sim.boost = entityData.get(DATA_BOOST);
                simActive = true;
            }
            try {
                if (!simError) sim.tick(new MinecraftWorld(level()), INPUT.get());
            } catch (Throwable t) {
                simError = true; LOGGER.error("Erro na física do carro (client)", t);
            }
            pullFromSim();
            followCamera((Player) getControllingPassenger());
            sounds(sim.events);
            SENDER.accept(new CarStatePayload(getId(), sim.pos.x, sim.pos.y, sim.pos.z,
                (float) sim.vel.x, (float) sim.vel.y, (float) sim.vel.z,
                (float) sim.rot.x, (float) sim.rot.y, (float) sim.rot.z, (float) sim.rot.w,
                (float) sim.boost, (byte) (sim.boosting ? 1 : 0)));
            boosting = sim.boosting;
        } else {
            simActive = false;
            Quaternionf q = entityData.get(DATA_ROT);
            rot = new Q4(q.x, q.y, q.z, q.w);
            if (lerpSteps > 0) {
                setPos(getX() + (lx - getX()) / lerpSteps, getY() + (ly - getY()) / lerpSteps, getZ() + (lz - getZ()) / lerpSteps);
                lerpSteps--;
            }
            boosting = (entityData.get(DATA_FLAGS) & 1) != 0;
        }
        wasLocalDriver = local;
        if (boosting) boostParticles();
    }

    private void tickServer() {
        if (getControllingPassenger() != null) { sleeping = false; simActive = false; return; }
        if (sleeping) return;
        if (!simActive) {
            Vec3 dm = getDeltaMovement();
            sim.reset(new V3(getX(), getY(), getZ()), rot, new V3(dm.x * 20, dm.y * 20, dm.z * 20));
            sim.boost = entityData.get(DATA_BOOST);
            simActive = true;
        }
        try {
            if (!simError) sim.tick(new MinecraftWorld(level()), CarInput.NONE);
        } catch (Throwable t) {
            simError = true; LOGGER.error("Erro na física do carro (server)", t);
        }
        pullFromSim();
        entityData.set(DATA_ROT, toJoml(rot));
        entityData.set(DATA_BOOST, (float) sim.boost);
        entityData.set(DATA_FLAGS, (byte) 0);
        if (sim.speed() < 0.05 && sim.omega.length() < 0.05 && sim.onSurface) {
            if (++restTicks > 40) sleeping = true;
        } else restTicks = 0;
    }

    /** Aplica o estado enviado pelo condutor (chamado no servidor). */
    public void applyClientState(CarStatePayload p) {
        double[] v = {p.x(), p.y(), p.z(), p.vx(), p.vy(), p.vz(), p.qx(), p.qy(), p.qz(), p.qw(), p.boost()};
        for (double d : v) if (Double.isNaN(d) || Double.isInfinite(d)) return;
        Vec3 np = new Vec3(p.x(), p.y(), p.z());
        if (np.distanceToSqr(position()) > 40 * 40) return;       // anti-teleport (46 blocos/s = 2.3/tick)
        setPos(np);
        rot = new Q4(p.qx(), p.qy(), p.qz(), p.qw()).normalize();
        setDeltaMovement(p.vx() / 20.0, p.vy() / 20.0, p.vz() / 20.0);
        entityData.set(DATA_ROT, toJoml(rot));
        entityData.set(DATA_BOOST, Mth.clamp(p.boost(), 0f, 100f));
        entityData.set(DATA_FLAGS, p.flags());
        sleeping = false;
    }

    // ---------------- Câmara, efeitos ----------------
    /** Faz a câmara de 3.ª pessoa seguir a direção do carro (também em paredes/tetos). */
    private void followCamera(Player p) {
        V3 f = rot.rotate(V3.FWD), u = rot.rotate(V3.UP);
        double hx = f.x, hz = f.z;
        if (hx * hx + hz * hz < 0.12) { hx = -u.x; hz = -u.z; }   // a subir parede: olha para a parede
        if (hx * hx + hz * hz < 1e-6) return;
        float target = (float) Math.toDegrees(Math.atan2(-hx, hz));
        p.setYRot(Mth.rotLerp(0.4f, p.getYRot(), target));
        p.setXRot(12f);
    }

    private void boostParticles() {
        V3 f = rot.rotate(V3.FWD), u = rot.rotate(V3.UP);
        for (int i = 0; i < 3; i++) {
            double t = i / 3.0;
            double bx = Mth.lerp(t, xo, getX()), by = Mth.lerp(t, yo, getY()), bz = Mth.lerp(t, zo, getZ());
            double px = bx - f.x * 1.2 + u.x * 0.05, py = by - f.y * 1.2 + u.y * 0.05, pz = bz - f.z * 1.2 + u.z * 0.05;
            level().addParticle(ParticleTypes.FLAME, px, py, pz,
                -f.x * 0.2 + (random.nextDouble() - 0.5) * 0.06, -f.y * 0.2 + (random.nextDouble() - 0.5) * 0.06,
                -f.z * 0.2 + (random.nextDouble() - 0.5) * 0.06);
        }
        if (random.nextInt(2) == 0)
            level().addParticle(ParticleTypes.SMOKE, getX() - f.x * 1.3, getY() - f.y * 1.3, getZ() - f.z * 1.3, 0, 0.02, 0);
    }

    private void sounds(int ev) {
        if (ev == 0) return;
        if ((ev & (CarPhysics.EV_JUMP | CarPhysics.EV_DOUBLE_JUMP)) != 0)
            level().playLocalSound(getX(), getY(), getZ(), SoundEvents.PISTON_EXTEND, SoundSource.NEUTRAL, 0.5f, 1.6f, false);
        if ((ev & CarPhysics.EV_FLIP) != 0)
            level().playLocalSound(getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.NEUTRAL, 0.6f, 1.3f, false);
        if ((ev & CarPhysics.EV_RECOVER) != 0)
            level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.6f, 1.2f, false);
        if ((ev & CarPhysics.EV_RIGHT) != 0)
            level().playLocalSound(getX(), getY(), getZ(), SoundEvents.PISTON_CONTRACT, SoundSource.NEUTRAL, 0.6f, 1.2f, false);
        if ((ev & CarPhysics.EV_HIT) != 0)
            level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL,
                (float) Mth.clamp(sim.lastImpact / 30.0, 0.1, 0.8), 1.4f, false);
    }

    // ---------------- Passageiro / interação ----------------
    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (!level().isClientSide) return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        return InteractionResult.SUCCESS;
    }

    /** O banco gira com o carro (virado de pernas para o ar, o condutor vai dentro da cabine). */
    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        V3 s = rot.rotate(new V3(0, 0.25, -0.1));
        move.accept(passenger, getX() + s.x, getY() + s.y - 0.6, getZ() + s.z);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        sleeping = false; simActive = false;
    }

    /** Interpolação suave nos clientes que veem o carro (sem este override a posição saltava a 20 Hz). */
    // (sem @Override de propósito: se a assinatura mudar noutra versão, o jogo continua a compilar)
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (isLocalDriver()) return;
        lx = x; ly = y; lz = z; lerpSteps = Math.max(steps, 2);
    }

    /** O condutor não sai do carro ao entrar em água (por defeito o Minecraft ejeta-o). */
    // (sem @Override de propósito: a visibilidade/assinatura varia entre versões)
    public boolean shouldDismountInWater(Entity rider) { return false; }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return true;
        if (source.getEntity() instanceof Player p && !hasPassenger(p)) {
            if (!p.getAbilities().instabuild) spawnAtLocation(RLCarsMod.CAR_ITEM);
            discard();
        }
        return true;
    }

    // A caixa do Minecraft é só para apontar/clicar; a colisão real é feita pela nossa física.
    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public float getPickRadius() { return 0.9f; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isNoGravity() { return true; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2.5); }
    @Override public ItemStack getPickResult() { return new ItemStack(RLCarsMod.CAR_ITEM); }
}
