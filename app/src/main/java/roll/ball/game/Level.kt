package roll.ball.game

/** Wymiary i stałe testowego poziomu 1 (jednostki = metry). Używane przez fizykę i render. */
object Level1 {
    const val ID = 1
    const val HALF_W = 3f      // pół szerokości platformy (X)
    const val HALF_L = 7f      // pół długości platformy (Z)
    const val HALF_T = 0.25f   // pół grubości platformy (Y); górna powierzchnia na y = 0
    const val BALL_R = 0.3f
    const val START_X = 0f
    const val START_Y = 0.6f
    const val START_Z = 5f
    const val FINISH_Z = -5f   // meta: z < FINISH_Z
    const val FALL_Y = -4f     // poniżej = spadł, restart poziomu
}