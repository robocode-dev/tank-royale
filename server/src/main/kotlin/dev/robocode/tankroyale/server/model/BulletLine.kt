package dev.robocode.tankroyale.server.model

/** Convenient class to wrap a bullet to cache the step it has just made, from its previous to its current position. */
data class BulletLine(
    /** The bullet of the bullet line */
    val bullet: Bullet // bullet needs to be a copy/snapshot!
) {
    /** Start position of the bullet line */
    private val start: Point by lazy { bullet.previousPosition() }

    /** End position of the bullet line */
    val end: Point by lazy { bullet.position() }

    /** The current bullet line */
    val line by lazy { Line(start, end) }
}
