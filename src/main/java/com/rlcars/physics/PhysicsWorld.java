package com.rlcars.physics;

import java.util.List;

/** Interface mínima do mundo, para a física ser testável sem Minecraft. */
public interface PhysicsWorld {
    /** Acrescenta a {@code out} todas as caixas de colisão (AABB absolutas {minX,minY,minZ,maxX,maxY,maxZ}) perto de {@code center}. */
    void boxes(V3 center, double radius, List<double[]> out);

    /** Falso se o chunk ainda não está carregado (a física pára nesse caso). */
    boolean loaded(V3 p);

    /** Altura mínima segura: abaixo disto o carro é recuperado (evita cair para fora do mundo). */
    default double minY() { return -1e9; }

    /** Verdadeiro se há um bloco sólido neste ponto (usado para validar paredes altas e largas). */
    default boolean solid(V3 p) { return false; }

    /** Verdadeiro se este ponto está em cima de um "boost pad". */
    default boolean boostPad(V3 p) { return false; }
}
