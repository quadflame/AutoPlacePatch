package com.quadflame.autoplacepatch.event

import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Called every time a player is flagged for auto-place, before alerts and punishments.
 *
 * Asynchronous: it is called from the player's Netty thread, so listeners must not touch the
 * world or block. Other plugins may hook it by class name, so keep the name, package and getter stable.
 * (1.8's async PlayerEvent constructor is package-private, hence a plain Event.)
 *
 * @property player The flagged player
 * @since 1.0.3
 */
class AutoPlaceFlagEvent(private val player: Player) : Event(true) {

    fun getPlayer(): Player = player

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}
