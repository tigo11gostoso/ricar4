package com.rlcars.physics;

/**
 * Input de um tick. Convenções:
 *  throttle: +1 = W (acelerar / nariz para baixo no ar), -1 = S (travar/marcha-atrás / nariz para cima)
 *  steer:    +1 = D (direita), -1 = A (esquerda)
 *  airRoll:  botão "air roll / powerslide" (no chão = handbrake, no ar A/D passam a fazer roll)
 *  jumpPresses: nº de vezes que o salto foi premido durante este tick (para não perder double-taps)
 */
public record CarInput(double throttle, double steer, boolean jumpHeld, int jumpPresses,
                       boolean boost, boolean airRoll, boolean rollLeft, boolean rollRight) {
    public static final CarInput NONE = new CarInput(0, 0, false, 0, false, false, false, false);
}
