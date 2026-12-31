package com.quadflame.autoplacepatch.packet

import com.quadflame.autoplacepatch.AutoPlacePatch
import com.quadflame.autoplacepatch.config.Permissions
import com.quadflame.autoplacepatch.config.Settings
import io.netty.channel.ChannelHandlerContext
import net.minecraft.server.v1_8_R3.*
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.command.SimpleCommandMap
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.plugin.EventExecutor
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.SimplePluginManager
import org.bukkit.scheduler.BukkitScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.MockedStatic
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`

/** Feeds real packets to the decoder, with a listener hooked by class name the way another plugin does it. */
class PacketDecoderTest {
    private val log = mutableListOf<String>()
    private val player = mock(Player::class.java)
    private val settings = mock(Settings::class.java)
    private val context = mock(ChannelHandlerContext::class.java)
    private lateinit var bukkit: MockedStatic<Bukkit>
    private lateinit var decoder: PacketDecoder

    companion object {
        @JvmStatic
        @BeforeClass
        fun bootstrap() = DispenserRegistry.c() // fills the block and item registries
    }

    @Before
    fun setUp() {
        val nmsWorld = mock(WorldServer::class.java)
        `when`(nmsWorld.getType(any())).thenAnswer {
            (if (it.getArgument<BlockPosition>(0).x == 0) Blocks.STONE else Blocks.AIR).blockData
        }
        val world = mock(CraftWorld::class.java)
        `when`(world.handle).thenReturn(nmsWorld)
        `when`(player.name).thenReturn("Steve")
        `when`(player.world).thenReturn(world)
        `when`(player.gameMode).thenReturn(GameMode.SURVIVAL)
        `when`(player.location).thenReturn(Location(world, 100.0, 64.0, 100.0))

        val server = mock(Server::class.java) // isPrimaryThread is false: we act as the Netty thread
        val manager = SimplePluginManager(server, SimpleCommandMap(server))
        val scheduler = mock(BukkitScheduler::class.java)
        `when`(scheduler.runTask(any(Plugin::class.java), any(Runnable::class.java))).thenAnswer {
            it.getArgument<Runnable>(1).run()
            null
        }
        bukkit = mockStatic(Bukkit::class.java)
        bukkit.`when`<Any> { Bukkit.getPluginManager() }.thenReturn(manager)
        bukkit.`when`<Any> { Bukkit.getScheduler() }.thenReturn(scheduler)
        bukkit.`when`<Any> { Bukkit.dispatchCommand(any(), anyString()) }.thenAnswer { log.add("command " + it.getArgument(1)) }

        val type = Class.forName("com.quadflame.autoplacepatch.event.AutoPlaceFlagEvent").asSubclass(Event::class.java)
        val getPlayer = type.getMethod("getPlayer")
        val other = mock(Plugin::class.java)
        `when`(other.isEnabled).thenReturn(true)
        manager.registerEvent(type, object : Listener {}, EventPriority.MONITOR, EventExecutor { _, event ->
            assertTrue(event.isAsynchronous)
            log.add("event " + (getPlayer.invoke(event) as Player).name)
        }, other)

        val plugin = mock(AutoPlacePatch::class.java)
        `when`(plugin.settings).thenReturn(settings)
        decoder = PacketDecoder(player, plugin)
    }

    @After
    fun tearDown() = bukkit.close()

    /** Clicks the east side of the stone at x = 0, so every z is a new block. */
    private fun place(z: Int) = decoder.channelRead(
        context, PacketPlayInBlockPlace(BlockPosition(0, 64, z), EnumDirection.EAST.a(), ItemStack(Blocks.WOOL), 0f, 0f, 0f)
    )

    private fun nextTick() = decoder.channelRead(context, PacketPlayInFlying())

    @Test
    fun `two blocks in one tick calls the event`() {
        place(0)
        assertEquals(emptyList<String>(), log)
        place(1)
        assertEquals(listOf("event Steve"), log)
    }

    @Test
    fun `event comes before the punishment`() {
        `when`(settings.shouldPunish()).thenReturn(true)
        `when`(settings.getPunishmentCommand(player)).thenReturn("ban Steve")
        place(0)
        place(1)
        assertEquals(listOf("event Steve", "command ban Steve"), log)
    }

    @Test
    fun `one block per tick is not flagged`() {
        repeat(5) {
            place(it)
            nextTick()
        }
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun `players with the bypass permission are not flagged`() {
        `when`(player.hasPermission(Permissions.BYPASS)).thenReturn(true)
        place(0)
        place(1)
        assertEquals(emptyList<String>(), log)
    }
}
