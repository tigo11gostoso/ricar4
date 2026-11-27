import com.rlcars.physics.*;
import java.util.*;

public class PhysicsTest {
    /** Mundo de teste: chão com topo em y=0 e, opcionalmente, uma parede em z>=wallZ. */
    public static class W implements PhysicsWorld {
        double wallZ = Double.NaN;
        double stepZ = Double.NaN, stepH = 0;
        int wallThick = 2, wallH = 40; double dropZ = Double.NaN, dropDepth = 0;
        public void boxes(V3 c, double r, List<double[]> out) {
            // chão feito de blocos 1x1 (testa o merge)
            int x0 = (int) Math.floor(c.x - r), x1 = (int) Math.ceil(c.x + r);
            int z0 = (int) Math.floor(c.z - r), z1 = (int) Math.ceil(c.z + r);
            for (int x = x0; x < x1; x++) for (int z = z0; z < z1; z++) {
                double top = (!Double.isNaN(dropZ) && z >= dropZ) ? -dropDepth : 0;
                out.add(new double[]{x, top - 1, z, x + 1, top, z + 1});
            }
            if (!Double.isNaN(stepZ)) {
                for (int x = x0; x < x1; x++) for (int z = Math.max(z0, (int) stepZ); z < z1; z++)
                    out.add(new double[]{x, 0, z, x + 1, stepH, z + 1});
            }
            if (!Double.isNaN(wallZ)) {
                int y1 = (int) Math.ceil(c.y + r);
                for (int x = x0; x < x1; x++) for (int y = 0; y < Math.max(y1, 1) && y < wallH; y++)
                    for (int z = (int) wallZ; z < (int) wallZ + wallThick; z++)
                        if (Math.abs(z - c.z) < r + 1) out.add(new double[]{x, y, z, x + 1, y + 1, z + 1});
            }
        }
        public boolean loaded(V3 p) { return true; }
    }

    static final double U = RL.U;
    static CarPhysics fresh(W w, double y, double speedFwd) {
        CarPhysics c = new CarPhysics();
        c.reset(new V3(0, y, 0), Q4.IDENTITY, new V3(0, 0, speedFwd));
        return c;
    }
    static CarInput in(double thr, double steer, boolean jumpHeld, int presses, boolean boost, boolean air) {
        return new CarInput(thr, steer, jumpHeld, presses, boost, air, false, false);
    }
    static void check(String name, boolean ok, String detail) {
        System.out.printf("[%s] %s  %s%n", ok ? " OK " : "FAIL", name, detail);
        if (!ok) failures++;
    }
    static int failures = 0;

    public static void main(String[] args) {
        W w = new W();

        // 1) Repouso: estabilidade e altura do centro de massa (17 uu = 0.34 blocos)
        CarPhysics c = fresh(w, 0.34, 0);
        for (int i = 0; i < 60; i++) c.tick(w, CarInput.NONE);
        check("repouso", Math.abs(c.pos.y - 0.34) < 0.01 && c.speed() < 0.05 && c.onSurface,
            String.format("y=%.4f (esperado 0.34) v=%.4f surface=%b", c.pos.y, c.speed(), c.onSurface));

        // 2) Aceleração só com throttle: tempo para 1400 uu/s
        c = fresh(w, 0.34, 0);
        double t = 0; double t1400 = -1;
        for (int i = 0; i < 400 && t1400 < 0; i++) { c.tick(w, in(1, 0, false, 0, false, false)); t += 0.05; if (c.speed() / U >= 1400) t1400 = t; }
        System.out.printf("      throttle: atinge ~1400 uu/s em %.2f s (teoria analítica 2.2-2.3 s)%n", t1400);
        check("throttle curve", t1400 > 2.0 && t1400 < 2.6, "t=" + t1400);
        for (int i = 0; i < 100; i++) c.tick(w, in(1, 0, false, 0, false, false));
        check("throttle limite", c.speed() / U < 1420 && c.speed() / U > 1380, String.format("v=%.0f uu/s", c.speed() / U));

        // 3) Boost no chão: tempo até 2300 uu/s e consumo
        c = fresh(w, 0.34, 0); t = 0; double tMax = -1;
        for (int i = 0; i < 100 && tMax < 0; i++) { c.tick(w, in(0, 0, false, 0, true, false)); t += 0.05; if (c.speed() / U >= 2299) tMax = t; }
        System.out.printf("      boost: 0 -> 2300 uu/s em %.2f s, boost restante %.1f%n", tMax, c.boost);
        check("boost", tMax > 1.4 && tMax < 2.4 && c.boost < 100, "");

        // 4) Travagem e coast
        c = fresh(w, 0.34, 1400 * U);
        double b0 = c.speed(); for (int i = 0; i < 4; i++) c.tick(w, in(-1, 0, false, 0, false, false));
        System.out.printf("      travagem: 1400 -> %.0f uu/s em 0.2 s (esperado ~700)%n", c.speed() / U);
        check("brake", Math.abs(c.speed() / U - 700) < 60, "");
        c = fresh(w, 0.34, 1400 * U);
        for (int i = 0; i < 20; i++) c.tick(w, CarInput.NONE);
        System.out.printf("      coast: 1400 -> %.0f uu/s em 1 s (esperado ~875)%n", c.speed() / U);
        check("coast", Math.abs(c.speed() / U - 875) < 40, "");

        // 5) Viragem: yaw rate = curvatura * velocidade
        c = fresh(w, 0.34, 1000 * U);
        for (int i = 0; i < 4; i++) c.tick(w, in(0, 1, false, 0, false, false));
        double yawRate = Math.abs(c.omega.y);
        System.out.printf("      viragem a ~1000 uu/s: %.2f rad/s (esperado ~2.2-2.35)%n", yawRate);
        check("steer", yawRate > 1.9 && yawRate < 2.5, "");
        // direita = sentido horário visto de cima => omega.y < 0
        check("steer sentido", c.omega.y < 0, "omega.y=" + c.omega.y);

        // 6) Salto com hold vs tap
        double peakHold = jumpPeak(w, true), peakTap = jumpPeak(w, false);
        System.out.printf("      salto (hold): pico %.0f uu | salto (tap): pico %.0f uu%n", peakHold / U, peakTap / U);
        check("jump hold>tap", peakHold > peakTap * 1.5 && peakHold / U > 180 && peakHold / U < 300, "");

        // 7) Double jump
        c = fresh(w, 0.34, 0); CarInput held = in(0, 0, true, 0, false, false);
        c.tick(w, in(0, 0, true, 1, false, false)); double maxY = 0;
        for (int i = 0; i < 4; i++) c.tick(w, new CarInput(0, 0, false, 0, false, false, false, false));
        c.tick(w, in(0, 0, false, 1, false, false));
        for (int i = 0; i < 40; i++) { c.tick(w, CarInput.NONE); maxY = Math.max(maxY, c.pos.y); }
        System.out.printf("      double jump: pico %.0f uu%n", (maxY - 0.34) / U);
        check("double jump", (maxY - 0.34) / U > 220, "");

        // 8) Front flip em repouso: impulso e rotação
        c = fresh(w, 0.34, 0);
        c.tick(w, in(0, 0, true, 1, false, false));
        for (int i = 0; i < 3; i++) c.tick(w, in(0, 0, false, 0, false, false));
        V3 f0 = c.forward();
        c.tick(w, in(1, 0, false, 1, false, false));          // W + salto => front flip
        double maxW = 0; double hv = Math.hypot(c.vel.x, c.vel.z) / U;
        for (int i = 0; i < 4; i++) { c.tick(w, in(1, 0, false, 0, false, false)); maxW = Math.max(maxW, c.omega.length()); }
        System.out.printf("      front flip: velocidade horizontal logo após o dodge %.0f uu/s | omega max %.2f rad/s | nariz y=%.2f%n",
            hv, maxW, c.forward().y);
        check("front flip", hv > 480 && hv < 540 && maxW > 5.3 && c.vel.z > 0 && c.forward().y < 0, "");

        // 9) Flip lateral para a direita: roll no sentido certo e impulso lateral
        c = fresh(w, 0.34, 0);
        c.tick(w, in(0, 0, true, 1, false, false));
        for (int i = 0; i < 3; i++) c.tick(w, in(0, 0, false, 0, false, false));
        c.tick(w, in(0, 1, false, 1, false, false));
        for (int i = 0; i < 4; i++) c.tick(w, in(0, 1, false, 0, false, false));
        double rollDir = c.omega.dot(c.forward());
        System.out.printf("      side flip dir: vx=%.0f uu/s (direita = -X) | roll rate %.2f%n", c.vel.x / U, rollDir);
        check("side flip", c.vel.x < -300 * U && rollDir > 3, "");

        // 10) Controlo no ar
        c = jumpedAndAirborne(w);
        for (int i = 0; i < 4; i++) c.tick(w, in(-1, 0, false, 0, false, false));   // S = nariz para cima
        check("pitch up (S)", c.forward().y > 0.3 && c.omega.length() > 5.0, String.format("fwd.y=%.2f omega=%.2f", c.forward().y, c.omega.length()));
        c = jumpedAndAirborne(w);
        for (int i = 0; i < 2; i++) c.tick(w, new CarInput(0, 0, false, 0, false, false, true, false)); // roll esq
        check("air roll left", c.omega.dot(c.forward()) < -3, "wr=" + c.omega.dot(c.forward()));
        // parar a rotação ao largar o stick (amortecimento)
        for (int i = 0; i < 6; i++) c.tick(w, CarInput.NONE);
        check("amortecimento no ar", c.omega.length() < 0.5, "omega=" + c.omega.length());

        // 11) Boost no ar
        c = fresh(w, 500, 0); c.vel = V3.ZERO;
        for (int i = 0; i < 10; i++) c.tick(w, in(0, 0, false, 0, true, false));
        System.out.printf("      boost no ar 0.5s: |v| = %.0f uu/s (boost %.1f)%n", c.speed() / U, c.boost);
        check("air boost", c.speed() / U > 300, "");

        // 12) Queda e aterragem: sem bounce infinito nem atravessar o chão
        c = fresh(w, 15, 0);
        double minY = 99;
        for (int i = 0; i < 80; i++) { c.tick(w, CarInput.NONE); minY = Math.min(minY, c.pos.y); }
        check("aterragem", c.onSurface && Math.abs(c.pos.y - 0.34) < 0.02 && minY > 0.1 && c.speed() < 0.2,
            String.format("y=%.3f minY=%.3f v=%.3f", c.pos.y, minY, c.speed()));
        // queda rápida (46 b/s)
        c = fresh(w, 60, 0); c.vel = new V3(0, -46, 0); minY = 99;
        for (int i = 0; i < 80; i++) { c.tick(w, CarInput.NONE); minY = Math.min(minY, c.pos.y); }
        check("aterragem rápida", minY > 0.0 && c.pos.y > 0.2, String.format("y=%.3f minY=%.3f", c.pos.y, minY));

        // 13) Aterrar de lado/teto: nunca atravessa
        c = fresh(w, 10, 0); c.rot = Q4.axisAngle(V3.FWD, Math.PI * 0.95); minY = 99;
        for (int i = 0; i < 100; i++) { c.tick(w, CarInput.NONE); minY = Math.min(minY, c.pos.y); }
        check("aterrar no teto", minY > 0.1, String.format("y=%.3f minY=%.3f v=%.3f", c.pos.y, minY, c.speed()));

        // 14) Parede alta: assist de transição
        W wall = new W(); wall.wallZ = 40;
        c = fresh(wall, 0.34, 30); double maxH = 0; boolean wallEv = false;
        for (int i = 0; i < 100; i++) { c.tick(wall, in(1, 0, false, 0, false, false)); maxH = Math.max(maxH, c.pos.y); if ((c.events & CarPhysics.EV_WALL) != 0) wallEv = true; }
        System.out.printf("      parede: evento=%b altura máx=%.1f blocos, up final=%s%n", wallEv, maxH, c.upVec());
        check("parede (assist)", wallEv && maxH > 3, "");

        // 15) Passar de rodas para a parede devagar: bate e pára (sem trigger)
        c = fresh(wall, 0.34, 3); c.pos = new V3(0, 0.34, 36);
        for (int i = 0; i < 100; i++) c.tick(wall, CarInput.NONE);
        check("parede a baixa velocidade", c.pos.y < 1.0 && c.pos.z < 40.1, String.format("pos=%s", c.pos));

        // 16) Degraus: o terreno do Minecraft é feito deles
        for (double h : new double[]{0.5, 1.0}) {
            W st = new W(); st.stepZ = 20; st.stepH = h;
            c = fresh(st, 0.34, 28);
            for (int i = 0; i < 60; i++) c.tick(st, in(1, 0, false, 0, false, false));
            check("degrau de " + h, c.pos.z > 40 && Math.abs(c.pos.y - (h + 0.34)) < 0.05 && c.onSurface,
                String.format("pos=%s surf=%b", c.pos, c.onSurface));
        }
        { W st = new W(); st.stepZ = 20; st.stepH = 1.0;
          c = fresh(st, 0.34, 4); c.pos = new V3(0, 0.34, 17);
          for (int i = 0; i < 80; i++) c.tick(st, in(1, 0, false, 0, false, false));
          check("degrau a baixa velocidade", c.pos.z > 22 && Math.abs(c.pos.y - 1.34) < 0.05, String.format("pos=%s", c.pos)); }
        { W st = new W(); st.stepZ = 20; st.stepH = 1.5;
          c = fresh(st, 0.34, 10); c.pos = new V3(0, 0.34, 10);
          for (int i = 0; i < 80; i++) c.tick(st, in(1, 0, false, 0, false, false));
          check("degrau de 1.5 é parede (não sobe)", c.pos.z < 20.2 && c.pos.y < 1.0, String.format("pos=%s", c.pos)); }
        { // rampa de escadas (degraus de 0.5 de 2 em 2 blocos) a alta velocidade
          W st = new W() { public void boxes(V3 cc, double r, java.util.List<double[]> out) {
              super.boxes(cc, r, out);
              for (int k = 1; k <= 6; k++) for (int x = (int) Math.floor(cc.x - r); x < Math.ceil(cc.x + r); x++)
                  for (int z = 20 + 2 * (k - 1); z < 20 + 2 * k; z++) out.add(new double[]{x, 0, z, x + 1, 0.5 * k, z + 1}); } };
          c = fresh(st, 0.34, 28);
          for (int i = 0; i < 25; i++) c.tick(st, in(1, 0, false, 0, false, false));
          check("rampa de escadas", c.pos.z > 32 && c.pos.y > 2.0, String.format("pos=%s", c.pos)); }

        // 17) Boost contra paredes finas a velocidade máxima: nunca atravessa
        { W th = new W(); th.wallZ = 60; th.wallThick = 1;
          c = fresh(th, 0.34, 0); double maxZ = 0;
          for (int i = 0; i < 160; i++) { c.tick(th, in(1, 0, false, 0, true, false)); c.boost = 100; maxZ = Math.max(maxZ, c.pos.z); }
          check("boost vs parede fina", maxZ < 60.3 && c.pos.y > -1, String.format("maxZ=%.2f pos=%s", maxZ, c.pos)); }
        // 18) Boost contra um bloco isolado (1x1) e contra um degrau alto
        { W th = new W(); th.wallZ = 60; th.wallThick = 1; th.wallH = 1;
          c = fresh(th, 0.34, 0); double maxZ = 0;
          for (int i = 0; i < 160; i++) { c.tick(th, in(1, 0, false, 0, true, false)); c.boost = 100; maxZ = Math.max(maxZ, c.pos.z); }
          check("boost vs bloco baixo (sobe)", maxZ > 70 && c.pos.y > -1, String.format("maxZ=%.2f pos=%s", maxZ, c.pos)); }
        // 19) Boost em colina de escadas com crista: sem ir para o céu, aterra direito
        { W th = new W() { public void boxes(V3 cc, double r, java.util.List<double[]> out) {
              super.boxes(cc, r, out);
              for (int k = 1; k <= 8; k++) for (int x = (int) Math.floor(cc.x - r); x < Math.ceil(cc.x + r); x++)
                  for (int z = 30 + 2 * (k - 1); z < 30 + 2 * k; z++) out.add(new double[]{x, 0, z, x + 1, 0.5 * k, z + 1}); } };
          c = fresh(th, 0.34, 0); double hillMax = 0;
          for (int i = 0; i < 200; i++) { c.tick(th, in(1, 0, false, 0, true, false)); c.boost = 100; hillMax = Math.max(hillMax, c.pos.y); }
          check("colina com boost (sem ir ao céu)", hillMax < 14, String.format("maxY=%.1f pos=%s up.y=%.2f", hillMax, c.pos, c.upVec().y)); }
        // 20) Sair de uma borda de 6 blocos com W + boost premidos: aterra direito (assistência no ar)
        { W th = new W(); th.dropZ = 40; th.dropDepth = 6;
          c = fresh(th, 0.34, 0); int upright = 0;
          for (int i = 0; i < 240; i++) c.tick(th, in(1, 0, false, 0, i < 40, false));
          check("borda com W premido aterra direito", c.upVec().y > 0.8 && c.pos.y < -5, String.format("pos=%s up.y=%.2f", c.pos, c.upVec().y)); }
        // 21) De cabeça para baixo no chão: endireita-se sozinho
        { c = fresh(w, 0.8, 0); c.rot = Q4.axisAngle(V3.FWD, Math.PI);
          for (int i = 0; i < 80; i++) c.tick(w, CarInput.NONE);
          check("auto-recuperação (roof)", c.upVec().y > 0.8, String.format("up.y=%.2f pos=%s", c.upVec().y, c.pos)); }
        // 22) Salto de recuperação quando virado
        { c = fresh(w, 0.8, 0); c.rot = Q4.axisAngle(V3.FWD, Math.PI);
          for (int i = 0; i < 20; i++) c.tick(w, CarInput.NONE);
          for (int i = 0; i < 60; i++) c.tick(w, i == 0 ? in(0, 0, true, 1, false, false) : CarInput.NONE);
          check("salto de recuperação", c.upVec().y > 0.8, String.format("up.y=%.2f", c.upVec().y)); }
        // 23) Colocado dentro de blocos / abaixo do mundo: é recuperado
        { W th = new W() { public double minY() { return -20; } };
          c = fresh(th, 0.34, 0); for (int i = 0; i < 20; i++) c.tick(th, CarInput.NONE);
          c.pos = new V3(0, -0.4, 0); // dentro do chão
          for (int i = 0; i < 30; i++) c.tick(th, CarInput.NONE);
          check("recuperação (dentro de blocos)", c.pos.y > 0.2, String.format("pos=%s", c.pos)); }

        System.out.println(failures == 0 ? "\nTODOS OS TESTES PASSARAM" : "\nFALHAS: " + failures);
    }

    /** Carro no ar que já saltou (tem controlo total do RL). */
    static CarPhysics jumpedAndAirborne(W w) {
        CarPhysics c = fresh(w, 0.34, 0);
        c.tick(w, in(0, 0, true, 1, false, false));
        for (int i = 0; i < 5; i++) c.tick(w, in(0, 0, false, 0, false, false));
        c.omega = V3.ZERO; c.vel = new V3(0, 6, 0);
        return c;
    }

    static double jumpPeak(W w, boolean hold) {
        CarPhysics c = fresh(w, 0.34, 0); double maxY = 0;
        c.tick(w, in(0, 0, true, 1, false, false));
        for (int i = 0; i < 60; i++) { c.tick(w, in(0, 0, hold && i < 6, 0, false, false)); maxY = Math.max(maxY, c.pos.y); }
        return maxY - 0.34;
    }
}
