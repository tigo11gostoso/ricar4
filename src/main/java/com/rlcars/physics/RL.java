package com.rlcars.physics;

/**
 * Constantes de física do Rocket League (valores medidos pela comunidade: RLBot wiki, RLUtilities, etc.).
 * Todos os valores originais estão em "unreal units" (uu). Aqui convertemos para blocos com {@link #U}.
 * Se quiseres carros maiores/mais pequenos no mundo, muda só U (o carro, as velocidades e as distâncias escalam juntos).
 */
public final class RL {
    private RL() {}

    /** 1 uu em blocos. 0.02 => Octane = 2.36 x 1.68 x 0.72 blocos; velocidade máxima = 46 blocos/s. */
    public static final double U = 0.02;

    // ---------- Mundo ----------
    public static final double GRAVITY = 650 * U;                // 13 blocos/s²
    public static final double MAX_SPEED = 2300 * U;
    public static final double SUPERSONIC = 2200 * U;
    public static final double MAX_OMEGA = 5.5;                  // rad/s (velocidade angular máxima)

    // ---------- Boost ----------
    public static final double BOOST_ACCEL = 991.667 * U;
    public static final double BOOST_USE_PER_SEC = 100.0 / 3.0;  // 33.3/s => 3 s para esvaziar
    public static final double BOOST_PAD_REGEN = 25.0;           // por segundo em cima de um boost pad

    // ---------- Chão ----------
    public static final double BRAKE = 3500 * U;
    public static final double COAST = 525 * U;
    public static final double STICKY = 325 * U;                 // força que "cola" o carro à superfície
    public static final double HANDBRAKE_LAT_DECEL = 650 * U;    // quanto o handbrake deixa derrapar
    public static final double HANDBRAKE_CURV_MULT = 1.8;

    /** Aceleração do acelerador (uu/s²) em função da velocidade para a frente (uu/s). */
    public static double throttleAccelUU(double speedUU) {
        double s = Math.abs(speedUU);
        if (s <= 1400) return 1600 + (160 - 1600) * (s / 1400.0);
        if (s < 1410) return 160 * (1 - (s - 1400) / 10.0);
        return 0;
    }

    private static final double[] CURV_SPEED = {0, 500, 1000, 1500, 1750, 2300};
    private static final double[] CURV_VALUE = {0.00690, 0.00398, 0.00235, 0.001375, 0.00110, 0.00088};

    /** Curvatura de viragem (1/uu) em função da velocidade (uu/s). yawRate = curvatura * velocidade. */
    public static double curvatureUU(double speedUU) {
        double s = Math.abs(speedUU);
        if (s >= CURV_SPEED[CURV_SPEED.length - 1]) return CURV_VALUE[CURV_VALUE.length - 1];
        for (int i = 1; i < CURV_SPEED.length; i++) {
            if (s <= CURV_SPEED[i]) {
                double t = (s - CURV_SPEED[i - 1]) / (CURV_SPEED[i] - CURV_SPEED[i - 1]);
                return CURV_VALUE[i - 1] + (CURV_VALUE[i] - CURV_VALUE[i - 1]) * t;
            }
        }
        return CURV_VALUE[CURV_VALUE.length - 1];
    }

    // ---------- Salto ----------
    public static final double JUMP_IMPULSE = 292 * U;
    public static final double JUMP_HOLD_ACCEL = 1458.3333 * U;
    public static final double JUMP_HOLD_TIME = 0.2;
    public static final double FLIP_WINDOW = 1.25;               // tempo para usar o 2.º salto / flip

    // ---------- Dodge / flip ----------
    public static final double DODGE_IMPULSE = 500 * U;
    public static final double DODGE_DEADZONE = 0.5;
    public static final double FLIP_TORQUE_TIME = 0.65;
    public static final double FLIP_ACCEL = 30;                  // rapidez com que atinge a velocidade angular do flip
    public static final double DODGE_Z_DAMP = 0.35;
    public static final double DODGE_Z_DAMP_START = 0.15;
    public static final double DODGE_Z_DAMP_END = 0.21;

    // ---------- Controlo no ar (rad/s² por unidade de input e amortecimento) ----------
    public static final double T_PITCH = 130, T_YAW = 95, T_ROLL = 400;
    public static final double D_PITCH = -30, D_YAW = -20, D_ROLL = -50;

    // ---------- Geometria (Octane) ----------
    public static final double HITBOX_HALF_L = 59.0037 * U, HITBOX_HALF_W = 42.0997 * U, HITBOX_HALF_H = 18.0795 * U;
    public static final double HITBOX_OFF_F = 13.8757 * U, HITBOX_OFF_U = 20.755 * U;
    public static final double REST_HEIGHT = 17.0 * U;          // altura do centro de massa em repouso
    public static final double[] HUB_F = {51.25 * U, 51.25 * U, -33.75 * U, -33.75 * U};   // FL, FR, RL, RR
    public static final double[] HUB_R = {-25.9 * U, 25.9 * U, -29.5 * U, 29.5 * U};
    public static final double[] HUB_U = {-4.5 * U, -4.5 * U, -2.0 * U, -2.0 * U};
    public static final double[] WHEEL_RADIUS = {12.5 * U, 12.5 * U, 15.0 * U, 15.0 * U};
    public static final double SUSPENSION_TRAVEL = 12 * U;

    // ---------- Suspensão / alinhamento (aproximação estável da suspensão do Bullet) ----------
    public static final double SPRING_W = 12.0;
    public static final double SPRING_ZETA = 1.0;
    public static final double ALIGN_RATE = 20.0;

    // ---------- Estabilidade (ajustes para o Minecraft) ----------
    public static final double MAX_STEP_DIST = 0.12;      // máx. blocos por sub-passo (< raio das esferas => sem túneis)
    public static final double COLLISION_INERTIA = 3.0;   // colisões rodam menos o carro do que no RL
    public static final double COLLISION_MAX_OMEGA = 4.0; // rad/s máx. induzidos por uma colisão
    public static final boolean AIR_ASSIST = true;         // sem ter saltado, o carro nivela-se no ar
    public static final double AIR_LEVEL_RATE = 6.0;

    // ---------- Colisões ----------
    public static final double RESTITUTION = 0.3;
    public static final double FRICTION = 0.6;
}
