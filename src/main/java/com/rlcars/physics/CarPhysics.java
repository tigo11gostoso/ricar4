package com.rlcars.physics;

import java.util.ArrayList;
import java.util.List;

import static com.rlcars.physics.RL.*;

/**
 * Física de carro estilo Rocket League, a 120 Hz, sem dependências do Minecraft.
 *
 * Modelo (resumo):
 *  - Corpo rígido (posição, velocidade, quaternião, velocidade angular) com centro de massa = origem do carro.
 *  - 4 raios de roda detetam a superfície. Com >=3 rodas em contacto o carro está "no chão":
 *    alinha-se com a superfície, é colado a ela (sticky force) e conduz com as curvas do RL
 *    (curva de aceleração, travagem 3500, coast 525, curvatura de viragem, handbrake).
 *    Isto funciona em paredes e tetos, tal como no jogo.
 *  - No ar: gravidade 650 uu/s², boost 991.667 uu/s², controlo de pitch/yaw/roll com os torques e
 *    amortecimentos do RL, velocidade angular máxima 5.5 rad/s.
 *  - Salto (292 uu/s + 0.2 s de "hold"), double jump, dodge/flip direcional (impulso 500 uu/s, torque 0.65 s,
 *    amortecimento vertical, flip-cancel), janela de 1.25 s.
 *  - Colisão do corpo (hitbox do Octane aproximada por esferas) contra as caixas de colisão dos blocos,
 *    com impulsos, restituição e atrito. Assist opcional para subir paredes altas (transição chão->parede).
 */
public final class CarPhysics {
    public static final int SUBSTEPS = 6;              // 6 * 120 Hz = 1 tick do Minecraft (20 Hz)
    public static final double DT = 1.0 / 120.0;
    public static boolean WALL_ASSIST = true;
    /** Sobe sozinho degraus/lajes até {@link #STEP_MAX} blocos (o terreno do Minecraft é feito de degraus). */
    public static boolean STEP_ASSIST = true;
    public static final double STEP_MAX = 1.1;

    public static final int EV_JUMP = 1, EV_DOUBLE_JUMP = 2, EV_FLIP = 4, EV_LAND = 8, EV_HIT = 16, EV_WALL = 32, EV_STEP = 64, EV_RECOVER = 128, EV_RIGHT = 256;

    // ---------------- Estado ----------------
    public V3 pos = V3.ZERO;          // centro de massa (blocos)
    public V3 vel = V3.ZERO;          // blocos/s
    public V3 omega = V3.ZERO;        // rad/s, mundo
    public Q4 rot = Q4.IDENTITY;      // local -> mundo
    public double boost = 100;

    // Flags / info para HUD e efeitos
    public boolean boosting, onSurface, supersonic;
    public int events;                // EV_* acumulados durante o último tick()
    public double lastImpact;         // maior velocidade de impacto (blocos/s) no último tick

    // Estado interno de salto / flip
    private boolean jumped, flipUsed, holdingJump;
    private double holdTimer, sinceJump = 99, airTime = 99, flipTimer = 99, sinceSurface = 99;
    private double flipDf, flipDs;
    // Transição chão -> parede
    private double lastGroundY = Double.NaN;
    private PhysicsWorld curWorld;
    private boolean bodyContact;
    private double rightTimer;
    private int stuckTicks;
    private V3 lastSafePos;
    private Q4 lastSafeRot = Q4.IDENTITY;
    private double transT;
    private V3 transN = V3.UP, transP = V3.ZERO;

    private List<double[]> boxes = new ArrayList<>();

    // ---------------- Geometria ----------------
    private static final double SPH_R = HITBOX_HALF_H * 0.5;
    private static final double[][] SPH = buildSpheres();
    private static final double I_ROLL, I_PITCH, I_YAW;
    static {
        double L = 2 * HITBOX_HALF_L, W = 2 * HITBOX_HALF_W, H = 2 * HITBOX_HALF_H;   // massa unitária
        I_ROLL = (W * W + H * H) / 12;
        I_PITCH = (L * L + H * H) / 12;
        I_YAW = (L * L + W * W) / 12;
    }

    private static double[][] buildSpheres() {
        List<double[]> l = new ArrayList<>();
        double halfF = HITBOX_HALF_L - SPH_R, halfR = HITBOX_HALF_W - SPH_R, halfU = HITBOX_HALF_H - SPH_R;
        int nf = (int) Math.ceil(2 * halfF / (1.8 * SPH_R)) + 1, nr = (int) Math.ceil(2 * halfR / (1.8 * SPH_R)) + 1;
        for (int i = 0; i < nf; i++)
            for (int j = 0; j < nr; j++)
                for (int k = 0; k < 2; k++)
                    l.add(new double[]{
                        HITBOX_OFF_F - halfF + i * (2 * halfF / (nf - 1)),
                        -halfR + j * (2 * halfR / (nr - 1)),
                        HITBOX_OFF_U + (k == 0 ? -halfU : halfU)});
        return l.toArray(new double[0][]);
    }

    // ---------------- API ----------------
    public void reset(V3 position, Q4 rotation, V3 velocity) {
        pos = position; rot = rotation.normalize(); vel = velocity; omega = V3.ZERO;
        jumped = flipUsed = holdingJump = false;
        sinceJump = 99; airTime = 99; flipTimer = 99; sinceSurface = 99; transT = 0; lastGroundY = Double.NaN;
        rightTimer = 0; stuckTicks = 0; lastSafePos = position; lastSafeRot = rot;
    }

    public V3 forward() { return rot.rotate(V3.FWD); }
    public V3 upVec() { return rot.rotate(V3.UP); }
    public V3 rightVec() { return forward().cross(upVec()); }
    public double speed() { return vel.length(); }
    public double forwardSpeed() { return vel.dot(forward()); }
    public boolean canFlip() { return !flipUsed && (jumped ? sinceJump <= FLIP_WINDOW : airTime <= FLIP_WINDOW); }

    /**
     * Avança 1 tick do Minecraft. Usa pelo menos 6 sub-passos (120 Hz, como o RL) e mais quando o carro é
     * rápido, para nunca andar mais que {@link RL#MAX_STEP_DIST} por sub-passo (senão atravessava blocos finos).
     */
    public void tick(PhysicsWorld w, CarInput in) {
        events = 0; lastImpact = 0;
        if (!w.loaded(pos)) return;
        curWorld = w;
        boxes = new ArrayList<>();
        w.boxes(pos, 2.6 + vel.length() * 0.05 * 1.3, boxes);
        mergeBoxes(boxes);
        int n = Math.min(24, Math.max(SUBSTEPS, (int) Math.ceil(vel.length() * 0.05 / MAX_STEP_DIST)));
        double dt = 0.05 / n;
        for (int i = 0; i < n; i++) {
            step(w, in, i < in.jumpPresses(), dt);
            if (Double.isNaN(pos.x + pos.y + pos.z + vel.x + vel.y + vel.z + omega.x + omega.y + omega.z)) { recover(); break; }
        }
        supersonic = vel.length() >= SUPERSONIC;

        // Segurança: preso dentro de blocos ou abaixo do mundo -> volta à última posição segura.
        V3 up = upVec();
        boolean inside = insideBoxes(pos) || insideBoxes(pos.add(up.mul(0.3)));
        stuckTicks = inside ? stuckTicks + 1 : 0;
        if (stuckTicks >= 3 || pos.y < w.minY()) recover();
        else if (onSurface && !inside && up.y > 0.6 && (lastSafePos == null || pos.sub(lastSafePos).lengthSq() > 4)) {
            lastSafePos = pos; lastSafeRot = rot;
        }
    }

    private void recover() {
        V3 f = lastSafeRot.rotate(V3.FWD);
        Q4 yawOnly = Math.abs(f.x) + Math.abs(f.z) < 1e-6 ? Q4.IDENTITY : Q4.axisAngle(V3.UP, Math.atan2(f.x, f.z));
        pos = lastSafePos != null ? lastSafePos.add(new V3(0, 0.8, 0)) : pos.add(new V3(0, 3, 0));
        rot = yawOnly; vel = V3.ZERO; omega = V3.ZERO; stuckTicks = 0; transT = 0;
        events |= EV_RECOVER;
    }

    // ---------------- Um sub-passo ----------------
    private void step(PhysicsWorld w, CarInput in, boolean jumpPressed, double dt) {
        V3 fwd = rot.rotate(V3.FWD), up = rot.rotate(V3.UP), right = fwd.cross(up);
        sinceJump += dt; flipTimer += dt; sinceSurface += dt; if (transT > 0) transT -= dt;

        // --- Deteção de superfície com os 4 raios de roda ---
        V3[] hit = new V3[4];
        int hits = 0;
        V3 down = up.neg();
        final double lift = 0.45;     // começa o raio acima do cubo para não "atravessar" em quedas rápidas
        for (int i = 0; i < 4; i++) {
            V3 hub = pos.add(fwd.mul(HUB_F[i])).add(right.mul(HUB_R[i])).add(up.mul(HUB_U[i]));
            V3 origin = hub.add(up.mul(lift));
            double t = rayBoxes(origin, down, lift + WHEEL_RADIUS[i] + SUSPENSION_TRAVEL);
            if (!Double.isNaN(t)) { hit[i] = origin.add(down.mul(t)); hits++; }
        }
        V3 planeN = null, planeP = null;
        boolean realTouch = false;
        if (hits >= 3) {
            V3 n;
            if (hits == 4) n = hit[0].sub(hit[3]).cross(hit[1].sub(hit[2]));
            else {
                V3[] p = new V3[3]; int c = 0;
                for (int i = 0; i < 4; i++) if (hit[i] != null) p[c++] = hit[i];
                n = p[1].sub(p[0]).cross(p[2].sub(p[0]));
            }
            if (n.lengthSq() > 1e-12) {
                n = n.normalizedOr(up);
                if (n.dot(up) < 0) n = n.neg();
                V3 avg = V3.ZERO; int c = 0;
                for (V3 h : hit) if (h != null) { avg = avg.add(h); c++; }
                planeN = n; planeP = avg.mul(1.0 / c); realTouch = true;
                double gy = Double.MAX_VALUE;
                for (V3 h : hit) if (h != null) gy = Math.min(gy, h.y);
                lastGroundY = gy;
            }
        }
        boolean fake = false;
        if (planeN == null && transT > 0) { planeN = transN; planeP = transP; fake = true; }
        boolean surface = planeN != null && sinceJump > 0.1;

        // --- Salto / double jump / flip ---
        if (jumpPressed) {
            if (surface) {
                vel = vel.add(up.mul(JUMP_IMPULSE));
                jumped = true; sinceJump = 0; holdingJump = true; holdTimer = 0; flipTimer = 99;
                surface = false; events |= EV_JUMP;
            } else if (canFlip()) {
                doFlip(in, fwd, up);
            } else if (bodyContact && up.y < 0.35) {
                rightCar(up, fwd);                        // salto de recuperação quando estás virado
            }
        }

        boolean boostingNow = in.boost() && boost > 0;
        boosting = boostingNow;
        if (boostingNow) boost = Math.max(0, boost - BOOST_USE_PER_SEC * dt);

        if (surface) {
            if (!onSurface) events |= EV_LAND;
            onSurface = true; sinceSurface = 0;
            if (w.boostPad(pos.sub(up.mul(0.6)))) boost = Math.min(100, boost + BOOST_PAD_REGEN * dt);
            onSurface(in, planeN, planeP, fake, boostingNow, dt);
        } else {
            onSurface = false;
            inAir(in, boostingNow, dt);
        }

        // --- Integração ---
        double sp = vel.length();
        if (sp > MAX_SPEED) vel = vel.mul(MAX_SPEED / sp);
        pos = pos.add(vel.mul(dt));
        double wl = omega.length();
        if (wl > 1e-9) rot = Q4.axisAngle(omega.mul(1.0 / wl), wl * dt).mul(rot).normalize();

        bodyContact = false;
        collide(dt);

        // Auto-recuperação: parado de lado/de cabeça para baixo -> endireita-se sozinho.
        V3 upNow = rot.rotate(V3.UP);
        if (rightTimer < 0) rightTimer += dt;
        else if (bodyContact && !surface && upNow.y < 0.35 && vel.length() < 2.5 && omega.length() < 1.0) {
            rightTimer += dt;
            if (rightTimer > 0.7) rightCar(upNow, rot.rotate(V3.FWD));
        } else rightTimer = 0;
    }

    private void rightCar(V3 up, V3 fwd) {
        V3 axis = up.cross(V3.UP);
        axis = axis.length() < 0.2 ? fwd : axis.normalizedOr(fwd);
        omega = axis.mul(4.5);
        vel = vel.add(new V3(0, 4.0, 0));
        rightTimer = -0.6; events |= EV_RIGHT;
    }

    // ---------------- No chão (ou parede/teto) ----------------
    private void onSurface(CarInput in, V3 n, V3 planeP, boolean fake, boolean boostingNow, double dt) {
        airTime = 0; jumped = false; flipUsed = false; flipTimer = 99; holdingJump = false;
        V3 up = rot.rotate(V3.UP);

        // Alinha o carro com a superfície
        V3 axis = up.cross(n);
        double s = axis.length(), c = Math.max(-1, Math.min(1, up.dot(n)));
        V3 alignOmega = V3.ZERO;
        if (s > 1e-9) {
            double a = Math.atan2(s, c) * (1 - Math.exp(-ALIGN_RATE * dt));
            V3 ax = axis.mul(1.0 / s);
            rot = Q4.axisAngle(ax, a).mul(rot).normalize();
            alignOmega = ax.mul(a / dt);
        }
        V3 fwd = rot.rotate(V3.FWD);
        V3 f = fwd.sub(n.mul(fwd.dot(n))).normalizedOr(fwd);
        V3 r = f.cross(n);

        // Gravidade + sticky force + "mola" de suspensão (só empurra)
        double d = pos.sub(planeP).dot(n);
        double vn = vel.dot(n);
        double w2 = SPRING_W * SPRING_W;
        double dTarget = REST_HEIGHT + (Math.max(0, GRAVITY * n.y) + STICKY) / w2;   // suporta só o que a gravidade empurra contra a superfície
        double aSpring = Math.max(0, w2 * (dTarget - d) - 2 * SPRING_ZETA * SPRING_W * vn);
        if (fake) {   // transição para a parede: puxa o carro para a superfície
            pos = pos.add(n.mul((REST_HEIGHT - d) * (1 - Math.exp(-20 * dt))));
            aSpring = 0;
            double v2 = vel.dot(n);
            if (v2 < 0) vel = vel.sub(n.mul(v2));
        }
        vel = vel.add(new V3(0, -GRAVITY, 0).mul(dt)).add(n.mul((aSpring - STICKY) * dt));
        if (!fake) {
            // Fim de curso da suspensão: nunca deixa o carro descer abaixo de dMin e absorve o impacto
            // das rodas sem ressalto (aterragens a alta velocidade não fazem o carro "saltar").
            double dMin = REST_HEIGHT - 12 * U;
            if (d < dMin) pos = pos.add(n.mul(dMin - d));
            double allowed = -Math.max(0, d - dMin) / dt;
            double v2 = vel.dot(n);
            if (v2 < allowed) vel = vel.sub(n.mul(v2 - allowed));
        }

        // Condução no plano da superfície
        double vf = vel.dot(f), vr = vel.dot(r), vnn = vel.dot(n);
        double thr = boostingNow ? 1.0 : in.throttle();
        double nvf = vf;
        if (Math.abs(thr) > 1e-9) {
            boolean opposing = vf * thr < 0 && Math.abs(vf) > 1e-3;
            double a = opposing ? BRAKE : throttleAccelUU(vf / U) * U;
            nvf = vf + Math.signum(thr) * Math.abs(thr) * a * dt;
            if (opposing && nvf * vf < 0) nvf = 0;
        } else {
            nvf = vf - Math.signum(vf) * Math.min(COAST * dt, Math.abs(vf));
        }
        if (boostingNow) nvf += BOOST_ACCEL * dt;

        boolean hb = in.airRoll();
        double maxLat = hb ? HANDBRAKE_LAT_DECEL * dt : Double.MAX_VALUE;
        double nvr = vr - Math.signum(vr) * Math.min(Math.abs(vr), maxLat);

        double kappa = curvatureUU(nvf / U) * (hb ? HANDBRAKE_CURV_MULT : 1.0);
        double yawLeft = -in.steer() * kappa * (nvf / U);

        vel = f.mul(nvf).add(r.mul(nvr)).add(n.mul(vnn));
        omega = n.mul(yawLeft).add(alignOmega);
    }

    // ---------------- No ar ----------------
    private void inAir(CarInput in, boolean boostingNow, double dt) {
        airTime += dt;
        V3 fwd = rot.rotate(V3.FWD), up = rot.rotate(V3.UP), right = fwd.cross(up);

        vel = vel.add(new V3(0, -GRAVITY * dt, 0));
        if (boostingNow) vel = vel.add(fwd.mul(BOOST_ACCEL * dt));

        if (holdingJump) {
            holdTimer += dt;
            if (!in.jumpHeld() || holdTimer >= JUMP_HOLD_TIME || flipUsed) holdingJump = false;
            else vel = vel.add(up.mul(JUMP_HOLD_ACCEL * dt));
        }
        if (flipUsed && flipTimer > DODGE_Z_DAMP_START && flipTimer < DODGE_Z_DAMP_END) {
            double k = Math.pow(1 - DODGE_Z_DAMP, dt / (DODGE_Z_DAMP_END - DODGE_Z_DAMP_START));
            vel = new V3(vel.x, vel.y * k, vel.z);
        }

        // Inputs de rotação
        double pitchUp = -in.throttle();               // W = nariz para baixo, S = nariz para cima
        double yawL = -in.steer();                     // A = yaw esquerda
        double rollR = 0;
        if (in.airRoll()) { rollR = in.steer(); yawL = 0; }
        if (in.rollRight()) rollR += 1;
        if (in.rollLeft()) rollR -= 1;
        rollR = Math.max(-1, Math.min(1, rollR));

        double wp = omega.dot(right), wy = omega.dot(up), wr = omega.dot(fwd);
        // Assistência: se saíste do chão sem saltar (colina, degrau, borda), o carro nivela-se sozinho e
        // W/S/roll não o fazem capotar. Depois de saltares tens o controlo total do Rocket League.
        boolean assisted = AIR_ASSIST && !jumped && !flipUsed && !in.airRoll() && !in.rollLeft() && !in.rollRight();
        if (assisted) {
            V3 ax = up.cross(V3.UP);
            double ang = Math.atan2(ax.length(), up.dot(V3.UP));
            V3 axn = ax.length() < 1e-6 ? fwd : ax.normalizedOr(fwd);
            V3 target = axn.mul(Math.min(ang * AIR_LEVEL_RATE, MAX_OMEGA));
            double k = 1 - Math.exp(-12 * dt);
            wp += (target.dot(right) - wp) * k;
            wr += (target.dot(fwd) - wr) * k;
            pitchUp = 0; rollR = 0;
        }
        boolean flipping = flipUsed && flipTimer < FLIP_TORQUE_TIME && (flipDf != 0 || flipDs != 0);
        if (flipping && flipDf != 0 && pitchUp * (-flipDf) < -0.5) {   // flip-cancel: pitch oposto
            flipTimer = 99; flipping = false;
        }
        if (flipping) {
            double mag = Math.hypot(flipDf, flipDs);
            double tp = -flipDf / mag * MAX_OMEGA, tr = flipDs / mag * MAX_OMEGA;
            double k = 1 - Math.exp(-FLIP_ACCEL * dt);
            wp += (tp - wp) * k;
            wr += (tr - wr) * k;
        } else if (!assisted) {
            wp += (T_PITCH * pitchUp + D_PITCH * wp * (1 - Math.abs(pitchUp))) * dt;
            wr += (T_ROLL * rollR + D_ROLL * wr * (1 - Math.abs(rollR))) * dt;
        }
        wy += (T_YAW * yawL + D_YAW * wy * (1 - Math.abs(yawL))) * dt;

        omega = right.mul(wp).add(up.mul(wy)).add(fwd.mul(wr));
        double ol = omega.length();
        if (ol > MAX_OMEGA) omega = omega.mul(MAX_OMEGA / ol);
    }

    // ---------------- Flip / double jump ----------------
    private void doFlip(CarInput in, V3 fwd, V3 up) {
        flipUsed = true; holdingJump = false;
        double df = in.throttle(), ds = in.airRoll() ? 0 : in.steer();
        double mag = Math.hypot(df, ds);
        if (mag < DODGE_DEADZONE) {                       // double jump: impulso para cima do carro
            vel = vel.add(up.mul(JUMP_IMPULSE));
            flipDf = flipDs = 0; flipTimer = 99; events |= EV_DOUBLE_JUMP;
            return;
        }
        df /= mag; ds /= mag;
        V3 ff = new V3(fwd.x, 0, fwd.z).normalizedOr(new V3(up.x, 0, up.z).normalizedOr(V3.FWD));
        V3 rf = ff.cross(V3.UP);
        double vf = vel.dot(ff);
        double frac = Math.max(-1, Math.min(1, vf / MAX_SPEED));
        double scaleF = (df * vf >= 0) ? 1 + 0.9 * Math.abs(frac) : 1.0;
        vel = vel.add(ff.mul(df * DODGE_IMPULSE * scaleF)).add(rf.mul(ds * DODGE_IMPULSE));
        flipDf = df; flipDs = ds; flipTimer = 0; events |= EV_FLIP;
    }

    // ---------------- Colisões do corpo ----------------
    private record Contact(V3 p, V3 n, double depth, double[] box, V3 c) {}

    private V3 invI(V3 v, V3 fwd, V3 up, V3 right) {
        double m = COLLISION_INERTIA;
        return fwd.mul(v.dot(fwd) / (I_ROLL * m)).add(up.mul(v.dot(up) / (I_YAW * m))).add(right.mul(v.dot(right) / (I_PITCH * m)));
    }

    private void collide(double dt) {
        for (int iter = 0; iter < 3; iter++) {
            V3 fwd = rot.rotate(V3.FWD), up = rot.rotate(V3.UP), right = fwd.cross(up);
            List<Contact> cs = new ArrayList<>();
            for (double[] s : SPH) {
                V3 c = pos.add(fwd.mul(s[0])).add(right.mul(s[1])).add(up.mul(s[2]));
                for (double[] b : boxes) {
                    if (c.x < b[0] - SPH_R || c.x > b[3] + SPH_R || c.y < b[1] - SPH_R || c.y > b[4] + SPH_R
                        || c.z < b[2] - SPH_R || c.z > b[5] + SPH_R) continue;
                    Contact k = sphereVsBox(c, b);
                    if (k != null) cs.add(k);
                }
            }
            if (cs.isEmpty()) return;
            bodyContact = true;

            // Step assist: um obstáculo baixo à frente não é parede, é um degrau -> sobe por cima dele.
            if (STEP_ASSIST && sinceSurface < 0.2 && !Double.isNaN(lastGroundY) && up.y > 0.75) {
                double rise = 0, topY = -1e9;
                List<Contact> kept = new ArrayList<>();
                for (Contact k : cs) {
                    double h = k.box[4] - lastGroundY;
                    boolean horizontal = k.n.y < 0.9 && k.n.y > -0.6;      // inclui as arestas do degrau (normal diagonal)
                    double hs = Math.hypot(vel.x, vel.z);
                    boolean facing = k.n.x * vel.x + k.n.z * vel.z < -0.35 * hs - 1e-9;   // contra o movimento
                    if (horizontal && facing && h > 0.02 && h <= STEP_MAX) {
                        double dx = Math.max(0, Math.max(k.box[0] - k.c.x, k.c.x - k.box[3]));
                        double dz = Math.max(0, Math.max(k.box[2] - k.c.z, k.c.z - k.box[5]));
                        double need = k.box[4] + Math.sqrt(Math.max(0, SPH_R * SPH_R - dx * dx - dz * dz)) - k.c.y;
                        rise = Math.max(rise, need);
                        topY = Math.max(topY, k.box[4]);
                    } else kept.add(k);
                }
                if (rise > 0) {
                    pos = pos.add(new V3(0, Math.min(rise, 0.3) + 0.005, 0));
                    if (vel.y < 0) vel = new V3(vel.x, 0, vel.z);
                    events |= EV_STEP;
                    // Durante a subida as rodas ficam fora do alcance dos raios: mantém o modo "no chão"
                    // apoiado no topo do degrau até os raios reais retomarem.
                    transT = Math.max(transT, Math.min(0.2, Math.max(0.06, 0.6 / Math.max(vel.length(), 1)))); transN = V3.UP; transP = new V3(pos.x, topY, pos.z);
                    if (kept.isEmpty()) continue;
                }
                cs = kept;
                if (cs.isEmpty()) return;
            }

            V3 total = V3.ZERO;
            for (Contact k : cs) {
                double d = k.depth - total.dot(k.n);
                if (d > 1e-6) total = total.add(k.n.mul(d));
            }
            double tl = total.length();
            if (tl > 0.6) total = total.mul(0.6 / tl);
            pos = pos.add(total);

            for (Contact k : cs) {
                V3 rel = k.p.sub(pos);
                V3 vc = vel.add(omega.cross(rel));
                double vn = vc.dot(k.n);
                if (vn >= 0) continue;

                // Assist: transição chão -> parede alta, LARGA e quase frontal (não colinas nem árvores)
                if (WALL_ASSIST && transT <= 0 && sinceSurface < 0.15 && -vn > 4.0
                    && Math.abs(k.n.dot(up)) < 0.35 && k.n.dot(fwd) < -0.85 && wallIsTallAndWide(k, up, right)) {
                    V3 vt = vel.sub(k.n.mul(vel.dot(k.n)));
                    vel = vt.add(up.mul(Math.min(-vn, 20.0)));          // converte (com limite) em subida
                    transT = 0.08; transN = k.n; transP = k.p; events |= EV_WALL;
                    continue;
                }

                double e = -vn > 3.0 ? RESTITUTION : 0;
                V3 rn = rel.cross(k.n);
                double kN = 1 + k.n.dot(invI(rn, fwd, up, right).cross(rel));
                double j = -(1 + e) * vn / kN;
                vel = vel.add(k.n.mul(j));
                omega = omega.add(invI(rel.cross(k.n.mul(j)), fwd, up, right));
                lastImpact = Math.max(lastImpact, -vn);
                if (-vn > 3.0) events |= EV_HIT;

                V3 vc2 = vel.add(omega.cross(rel));
                V3 vt = vc2.sub(k.n.mul(vc2.dot(k.n)));
                double vtl = vt.length();
                if (vtl > 1e-6) {
                    V3 t = vt.mul(1.0 / vtl);
                    double kT = 1 + t.dot(invI(rel.cross(t), fwd, up, right).cross(rel));
                    double jt = Math.min(vtl / kT, FRICTION * j);
                    vel = vel.sub(t.mul(jt));
                    omega = omega.sub(invI(rel.cross(t.mul(jt)), fwd, up, right));
                }
            }
            double ol = omega.length();
            if (ol > COLLISION_MAX_OMEGA) omega = omega.mul(COLLISION_MAX_OMEGA / ol);
        }
    }

    private static Contact sphereVsBox(V3 c, double[] b) {
        double px = Math.max(b[0], Math.min(c.x, b[3]));
        double py = Math.max(b[1], Math.min(c.y, b[4]));
        double pz = Math.max(b[2], Math.min(c.z, b[5]));
        double dx = c.x - px, dy = c.y - py, dz = c.z - pz;
        double d2 = dx * dx + dy * dy + dz * dz;
        if (d2 > SPH_R * SPH_R) return null;
        if (d2 > 1e-12) {
            double d = Math.sqrt(d2);
            return new Contact(new V3(px, py, pz), new V3(dx / d, dy / d, dz / d), SPH_R - d, b, c);
        }
        // centro dentro da caixa: sai pela face mais próxima
        double[] dist = {c.x - b[0], b[3] - c.x, c.y - b[1], b[4] - c.y, c.z - b[2], b[5] - c.z};
        int best = 0;
        for (int i = 1; i < 6; i++) if (dist[i] < dist[best]) best = i;
        V3[] nn = {new V3(-1, 0, 0), new V3(1, 0, 0), new V3(0, -1, 0), new V3(0, 1, 0), new V3(0, 0, -1), new V3(0, 0, 1)};
        V3 n = nn[best];
        return new Contact(c.add(n.mul(-dist[best])), n, SPH_R + dist[best], b, c);
    }

    private boolean solidAt(V3 p) { return insideBoxes(p) || (curWorld != null && curWorld.solid(p)); }

    /** A parede tem de subir pelo menos 3 blocos e ter largura (1.5 blocos para cada lado). */
    private boolean wallIsTallAndWide(Contact k, V3 up, V3 right) {
        V3 base = k.p.sub(k.n.mul(0.05));
        for (double h : new double[]{1.0, 2.0, 3.0})
            for (double side : new double[]{-1.5, 0, 1.5})
                if (!solidAt(base.add(up.mul(h)).add(right.mul(side)))) return false;
        return true;
    }

    private boolean insideBoxes(V3 p) {
        for (double[] b : boxes)
            if (p.x >= b[0] && p.x <= b[3] && p.y >= b[1] && p.y <= b[4] && p.z >= b[2] && p.z <= b[5]) return true;
        return false;
    }

    /**
     * Distância ao longo do raio até à primeira caixa; NaN se falhar.
     * Se a origem estiver DENTRO de uma caixa (ex.: o carro acabou de subir um degrau), devolve um valor
     * negativo: a superfície da caixa está "atrás" da origem, na direção oposta ao raio.
     */
    private double rayBoxes(V3 o, V3 d, double maxT) {
        double best = Double.NaN;
        for (double[] b : boxes) {
            double t;
            if (o.x >= b[0] && o.x <= b[3] && o.y >= b[1] && o.y <= b[4] && o.z >= b[2] && o.z <= b[5]) {
                double exit = Double.MAX_VALUE;                       // sai da caixa andando em -d
                for (int a = 0; a < 3; a++) {
                    double e = -d.get(a);
                    if (Math.abs(e) < 1e-12) continue;
                    exit = Math.min(exit, (e > 0 ? b[a + 3] - o.get(a) : b[a] - o.get(a)) / e);
                }
                if (exit == Double.MAX_VALUE) continue;
                t = -exit;
            } else {
                double tmin = 0, tmax = maxT;
                boolean ok = true;
                for (int a = 0; a < 3 && ok; a++) {
                    double od = o.get(a), dd = d.get(a), lo = b[a], hi = b[a + 3];
                    if (Math.abs(dd) < 1e-12) { if (od < lo || od > hi) ok = false; }
                    else {
                        double t1 = (lo - od) / dd, t2 = (hi - od) / dd;
                        if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
                        tmin = Math.max(tmin, t1); tmax = Math.min(tmax, t2);
                        if (tmin > tmax) ok = false;
                    }
                }
                if (!ok) continue;
                t = tmin;
            }
            if (Double.isNaN(best) || t < best) best = t;
        }
        return best;
    }

    /** Junta caixas adjacentes com a mesma secção (evita "arestas fantasma" entre blocos de um chão plano). */
    static void mergeBoxes(List<double[]> b) {
        final double EPS = 1e-6;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < b.size(); i++) {
                for (int j = i + 1; j < b.size(); j++) {
                    double[] a = b.get(i), c = b.get(j);
                    for (int ax = 0; ax < 3; ax++) {
                        int o1 = (ax + 1) % 3, o2 = (ax + 2) % 3;
                        if (Math.abs(a[o1] - c[o1]) < EPS && Math.abs(a[o1 + 3] - c[o1 + 3]) < EPS
                            && Math.abs(a[o2] - c[o2]) < EPS && Math.abs(a[o2 + 3] - c[o2 + 3]) < EPS
                            && a[ax] <= c[ax + 3] + EPS && c[ax] <= a[ax + 3] + EPS) {
                            a[ax] = Math.min(a[ax], c[ax]);
                            a[ax + 3] = Math.max(a[ax + 3], c[ax + 3]);
                            b.remove(j); j--; changed = true;
                            break;
                        }
                    }
                }
            }
        }
    }
}
